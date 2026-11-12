package app.channelsplus.pairing

import android.util.Log
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.atomic.AtomicBoolean
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

internal class LocalPairingServer(
    bindAddress: InetAddress? = null,
    private val credentialSaver: (tmdb: String?, mdblist: String?, sports: String?) -> Boolean,
    private val onSaved: (() -> Unit)? = null,
    private val onExpired: (() -> Unit)? = null,
    // The Sports Streams field is only on the page in builds with the Sports row.
    private val askForSports: Boolean = false,
) {
    companion object {
        private const val TAG = "ChannelsPlus"
        private const val MAX_HEADER_BYTES = 8192
        private const val MAX_BODY_BYTES = 16384
        private const val SOCKET_READ_TIMEOUT_MS = 5000
        private const val REQUEST_TIME_LIMIT_MS = 15_000L
        private const val SERVER_LIFETIME_MS = 5 * 60 * 1000L // 5 minutes
        // Per device, so another device on the network can't end pairing for the viewer's phone.
        private const val MAX_BAD_ATTEMPTS = 5
        private const val MAX_TRACKED_BAD_SOURCES = 256
        private val VPN_INTERFACE = Regex("^(tun|tap|ppp|ipsec|wg|utun).*")
        private const val SPORTS_FIELD = """<label for="sports">Sports Streams Premium Key (optional)</label>
    <input type="password" id="sports" placeholder="UUID or link containing UUID" autocomplete="off">"""

        fun isVpnInterface(name: String): Boolean = VPN_INTERFACE.matches(name)

        fun getLanAddress(): InetAddress? {
            return runCatching {
                val interfaces = NetworkInterface.getNetworkInterfaces() ?: return null
                var fallback: InetAddress? = null
                for (iface in interfaces) {
                    // A phone on the same Wi-Fi can't reach the TV's VPN address.
                    if (!iface.isUp || iface.isLoopback || isVpnInterface(iface.name)) continue
                    for (addr in iface.inetAddresses) {
                        if (addr is Inet4Address && !addr.isLoopbackAddress) {
                            if (addr.isSiteLocalAddress) return addr
                            if (fallback == null) fallback = addr
                        }
                    }
                }
                fallback
            }.getOrNull()
        }

        fun hexToBytes(hex: String): ByteArray {
            val clean = hex.trim()
            val len = clean.length
            require(len % 2 == 0) { "Hex string must have even length" }
            val data = ByteArray(len / 2)
            for (i in 0 until len step 2) {
                data[i / 2] = ((Character.digit(clean[i], 16) shl 4) + Character.digit(clean[i + 1], 16)).toByte()
            }
            return data
        }

        fun bytesToHex(bytes: ByteArray): String {
            val sb = java.lang.StringBuilder(bytes.size * 2)
            for (b in bytes) {
                sb.append(String.format("%02x", b.toInt() and 0xFF))
            }
            return sb.toString()
        }

        fun decryptAesGcm(iv: ByteArray, ciphertext: ByteArray, tag: ByteArray, key: ByteArray): ByteArray {
            val combined = ciphertext + tag
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
            return cipher.doFinal(combined)
        }

        private fun logWarn(message: String) {
            runCatching { Log.w(TAG, message) }
        }
    }

    private val random = SecureRandom()
    private val tokenBytes = ByteArray(16).apply { random.nextBytes(this) }
    private val keyBytes = ByteArray(32).apply { random.nextBytes(this) } // 256-bit AES key

    val token: String = bytesToHex(tokenBytes)
    val keyHex: String = bytesToHex(keyBytes)

    private val serverSocket = ServerSocket()
    val port: Int

    val pairingUrl: String
    val address: String

    private val isRunning = AtomicBoolean(false)
    // Only the server thread reads and writes these.
    private val badAttempts = HashMap<String, Int>()
    private var workerThread: Thread? = null

    init {
        val bind = bindAddress ?: getLanAddress() ?: throw IOException("No LAN address")
        serverSocket.reuseAddress = true
        serverSocket.bind(InetSocketAddress(bind, 0))
        serverSocket.soTimeout = 1000 // 1s timeout to check expiration and stop condition
        port = serverSocket.localPort
        address = "http://${bind.hostAddress}:$port"
        pairingUrl = "http://${bind.hostAddress}:$port/?token=$token#key=$keyHex"
    }

    @Synchronized
    fun start() {
        if (isRunning.getAndSet(true)) return

        workerThread = Thread({
            val deadline = System.currentTimeMillis() + SERVER_LIFETIME_MS
            while (isRunning.get() && System.currentTimeMillis() < deadline) {
                try {
                    val client = serverSocket.accept()
                    try {
                        handleClient(client)
                    } catch (e: IOException) {
                        // A phone dropping one connection must not end pairing.
                        logWarn("Pairing client error: ${e.javaClass.simpleName}")
                    }
                } catch (_: SocketTimeoutException) {
                    // Check conditions on timeout
                } catch (e: Exception) {
                    if (isRunning.get()) {
                        logWarn("Pairing server accept error: ${e.javaClass.simpleName}")
                    }
                    break
                }
            }
            // Still running here means the time limit or the lockout ended it, so the QR code is dead.
            val expired = isRunning.get()
            stop()
            if (expired) onExpired?.invoke()
        }, "LocalPairingServer").apply {
            isDaemon = true
            start()
        }
    }

    @Synchronized
    fun stop() {
        val wasRunning = isRunning.getAndSet(false)
        runCatching {
            if (!serverSocket.isClosed) {
                serverSocket.close()
            }
        }
        if (wasRunning) workerThread?.interrupt()
        workerThread = null
    }

    private fun handleClient(socket: Socket) {
        val remoteIp = socket.inetAddress
        if (remoteIp != null && !remoteIp.isLoopbackAddress && !remoteIp.isSiteLocalAddress && !remoteIp.isLinkLocalAddress) {
            socket.close()
            return
        }
        val source = remoteIp?.hostAddress.orEmpty()
        socket.use { s ->
            s.soTimeout = SOCKET_READ_TIMEOUT_MS
            val input = s.getInputStream()
            val output = s.getOutputStream()

            val requestDeadline = System.currentTimeMillis() + REQUEST_TIME_LIMIT_MS
            val headerBytes = readUntilHeaderEnd(input, requestDeadline)
            if (headerBytes == null) {
                sendResponse(output, 400, "Bad Request", "text/plain", "Invalid HTTP request headers\n")
                return
            }

            val headerText = String(headerBytes, Charsets.US_ASCII)
            val lines = headerText.lines()
            if (lines.isEmpty()) {
                sendResponse(output, 400, "Bad Request", "text/plain", "Empty request\n")
                return
            }

            val requestLine = lines[0].trim().split(" ")
            if (requestLine.size < 3) {
                sendResponse(output, 400, "Bad Request", "text/plain", "Malformed request line\n")
                return
            }

            val method = requestLine[0].uppercase()
            val fullPath = requestLine[1]
            val path = fullPath.substringBefore("?")
            val query = if (fullPath.contains("?")) fullPath.substringAfter("?") else ""

            // Browsers ask for this on their own, without the token, so it can't count as a bad attempt.
            if (path == "/favicon.ico") {
                sendResponse(output, 404, "Not Found", "text/plain", "Not Found\n")
                return
            }

            val queryParams = parseQuery(query)
            val providedToken = queryParams["token"]

            if (!isValidToken(providedToken)) {
                if ((badAttempts[source] ?: 0) >= MAX_BAD_ATTEMPTS) {
                    return
                }
                // Bound attacker-controlled source tracking. Unknown sources beyond this cap still
                // cannot stop pairing, and the 128-bit token remains infeasible to guess.
                if (source in badAttempts || badAttempts.size < MAX_TRACKED_BAD_SOURCES) {
                    badAttempts[source] = (badAttempts[source] ?: 0) + 1
                }
                sendResponse(output, 403, "Forbidden", "text/plain", "Invalid or missing pairing token\n")
                return
            }

            when {
                method == "GET" && (path == "/" || path == "/index.html") -> {
                    val html = buildHtmlPage()
                    sendResponse(output, 200, "OK", "text/html; charset=utf-8", html)
                }
                method == "POST" && path == "/save" -> {
                    var contentLength = 0
                    for (line in lines) {
                        if (line.startsWith("Content-Length:", ignoreCase = true)) {
                            contentLength = line.substringAfter(":").trim().toIntOrNull() ?: 0
                            break
                        }
                    }

                    if (contentLength <= 0 || contentLength > MAX_BODY_BYTES) {
                        sendResponse(output, 400, "Bad Request", "text/plain", "Invalid body size\n")
                        return
                    }

                    val bodyBytes = ByteArray(contentLength)
                    var read = 0
                    while (read < contentLength && System.currentTimeMillis() < requestDeadline) {
                        val count = input.read(bodyBytes, read, contentLength - read)
                        if (count < 0) break
                        read += count
                    }

                    if (read != contentLength) {
                        sendResponse(output, 400, "Bad Request", "text/plain", "Incomplete body read\n")
                        return
                    }

                    val bodyString = String(bodyBytes, Charsets.UTF_8)
                    val success = processSave(bodyString)
                    if (success) {
                        sendResponse(output, 200, "OK", "application/json", "{\"status\":\"saved\"}\n")
                        onSaved?.invoke()
                        stop()
                    } else {
                        sendResponse(output, 400, "Bad Request", "text/plain", "Encrypted payload rejected\n")
                    }
                }
                else -> {
                    sendResponse(output, 404, "Not Found", "text/plain", "Not Found\n")
                }
            }
        }
    }

    private fun isValidToken(candidate: String?): Boolean {
        if (candidate.isNullOrEmpty()) return false
        return MessageDigest.isEqual(
            token.toByteArray(Charsets.UTF_8),
            candidate.toByteArray(Charsets.UTF_8)
        )
    }

    private fun parseQuery(query: String): Map<String, String> {
        if (query.isEmpty()) return emptyMap()
        val map = mutableMapOf<String, String>()
        for (part in query.split("&")) {
            val idx = part.indexOf("=")
            if (idx > 0) {
                val key = part.substring(0, idx)
                val value = part.substring(idx + 1)
                map[key] = value
            }
        }
        return map
    }

    private fun readUntilHeaderEnd(input: InputStream, deadline: Long): ByteArray? {
        val buffer = ByteArrayOutputStream()
        var matched = 0
        while (buffer.size() < MAX_HEADER_BYTES && System.currentTimeMillis() < deadline) {
            val b = input.read()
            if (b < 0) return null
            buffer.write(b)
            if (b == '\r'.code && (matched == 0 || matched == 2)) {
                matched++
            } else if (b == '\n'.code && (matched == 1 || matched == 3)) {
                matched++
                if (matched == 4) return buffer.toByteArray()
            } else {
                matched = if (b == '\r'.code) 1 else 0
            }
        }
        return null
    }

    private fun sendResponse(output: OutputStream, statusCode: Int, statusText: String, contentType: String, body: String) {
        val bodyBytes = body.toByteArray(Charsets.UTF_8)
        val header = "HTTP/1.1 $statusCode $statusText\r\n" +
                "Content-Type: $contentType\r\n" +
                "Content-Length: ${bodyBytes.size}\r\n" +
                "Connection: close\r\n\r\n"
        output.write(header.toByteArray(Charsets.US_ASCII))
        output.write(bodyBytes)
        output.flush()
    }

    private fun processSave(body: String): Boolean {
        return try {
            val json = JSONObject(body)
            // Reject any unencrypted body with raw fields
            if (json.has("tmdb") || json.has("mdblist") || json.has("sports")) {
                return false
            }
            if (!json.has("iv") || !json.has("ciphertext") || !json.has("tag")) {
                return false
            }

            val iv = hexToBytes(json.getString("iv"))
            val ct = hexToBytes(json.getString("ciphertext"))
            val tag = hexToBytes(json.getString("tag"))

            val decryptedBytes = decryptAesGcm(iv, ct, tag, keyBytes)
            val decryptedJson = JSONObject(String(decryptedBytes, Charsets.UTF_8))

            val tmdb = decryptedJson.optString("tmdb", "").trim().takeIf { it.isNotEmpty() }
            val mdblist = decryptedJson.optString("mdblist", "").trim().takeIf { it.isNotEmpty() }
            val sports = decryptedJson.optString("sports", "").trim().takeIf { it.isNotEmpty() }

            credentialSaver(tmdb, mdblist, sports)
        } catch (e: Exception) {
            logWarn("Failed to decrypt and store credentials: ${e.javaClass.simpleName}")
            false
        }
    }

    private fun buildHtmlPage(): String {
        return """<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1.0">
<title>Channels+ for Stremio Setup</title>
<style>
* { box-sizing: border-box; margin: 0; padding: 0; }
body {
  font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;
  background: #121214;
  color: #e2e8f0;
  display: flex;
  justify-content: center;
  align-items: center;
  min-height: 100vh;
  padding: 16px;
}
.card {
  background: #1e1e24;
  border-radius: 12px;
  padding: 24px;
  max-width: 440px;
  width: 100%;
  box-shadow: 0 4px 16px rgba(0,0,0,0.4);
}
h1 { font-size: 20px; font-weight: 600; color: #fff; margin-bottom: 8px; }
.notice {
  font-size: 13px;
  color: #94a3b8;
  line-height: 1.4;
  margin-bottom: 20px;
}
label { display: block; font-size: 13px; font-weight: 500; margin-bottom: 6px; color: #cbd5e1; }
input {
  width: 100%;
  padding: 12px;
  border-radius: 8px;
  border: 1px solid #334155;
  background: #0f172a;
  color: #fff;
  font-size: 14px;
  margin-bottom: 16px;
  outline: none;
}
input:focus { border-color: #6366f1; }
.btn {
  width: 100%;
  padding: 12px;
  background: #6366f1;
  color: #fff;
  border: none;
  border-radius: 8px;
  font-size: 15px;
  font-weight: 600;
  cursor: pointer;
}
.btn:active { background: #4f46e5; }
.btn:disabled { background: #475569; cursor: not-allowed; }
#status {
  margin-top: 16px;
  padding: 12px;
  border-radius: 8px;
  font-size: 14px;
  display: none;
  text-align: center;
}
.status-success { background: #064e3b; color: #6ee7b7; }
.status-error { background: #7f1d1d; color: #fca5a5; }
</style>
</head>
<body>
<div class="card">
  <h1>Set Up From Phone</h1>
  <p class="notice">Keys are encrypted on your phone before being sent over Wi-Fi to your TV. Blank fields leave existing keys unchanged.</p>
  <p class="notice">This setup page loads over plain HTTP. An active attacker changing traffic on the same Wi-Fi could alter it.</p>
  <form id="pairing-form">
    <label for="tmdb">TMDB API Key or Read Access Token</label>
    <input type="password" id="tmdb" placeholder="Leave blank to keep existing" autocomplete="off">
    <label for="mdblist">MDBList API Key (optional)</label>
    <input type="password" id="mdblist" placeholder="Leave blank to keep existing" autocomplete="off">
    ${if (askForSports) SPORTS_FIELD else ""}
    <button type="submit" id="save-btn" class="btn">Save to TV</button>
  </form>
  <div id="status"></div>
</div>
<script>
const SBOX = new Uint8Array([
  0x63,0x7c,0x77,0x7b,0xf2,0x6b,0x6f,0xc5,0x30,0x01,0x67,0x2b,0xfe,0xd7,0xab,0x76,
  0xca,0x82,0xc9,0x7d,0xfa,0x59,0x47,0xf0,0xad,0xd4,0xa2,0xaf,0x9c,0xa4,0x72,0xc0,
  0xb7,0xfd,0x93,0x26,0x36,0x3f,0xf7,0xcc,0x34,0xa5,0xe5,0xf1,0x71,0xd8,0x31,0x15,
  0x04,0xc7,0x23,0xc3,0x18,0x96,0x05,0x9a,0x07,0x12,0x80,0xe2,0xeb,0x27,0xb2,0x75,
  0x09,0x83,0x2c,0x1a,0x1b,0x6e,0x5a,0xa0,0x52,0x3b,0xd6,0xb3,0x29,0xe3,0x2f,0x84,
  0x53,0xd1,0x00,0xed,0x20,0xfc,0xb1,0x5b,0x6a,0xcb,0xbe,0x39,0x4a,0x4c,0x58,0xcf,
  0xd0,0xef,0xaa,0xfb,0x43,0x4d,0x33,0x85,0x45,0xf9,0x02,0x7f,0x50,0x3c,0x9f,0xa8,
  0x51,0xa3,0x40,0x8f,0x92,0x9d,0x38,0xf5,0xbc,0xb6,0xda,0x21,0x10,0xff,0xf3,0xd2,
  0xcd,0x0c,0x13,0xec,0x5f,0x97,0x44,0x17,0xc4,0xa7,0x7e,0x3d,0x64,0x5d,0x19,0x73,
  0x60,0x81,0x4f,0xdc,0x22,0x2a,0x90,0x88,0x46,0xee,0xb8,0x14,0xde,0x5e,0x0b,0xdb,
  0xe0,0x32,0x3a,0x0a,0x49,0x06,0x24,0x5c,0xc2,0xd3,0xac,0x62,0x91,0x95,0xe4,0x79,
  0xe7,0xc8,0x37,0x6d,0x8d,0xd5,0x4e,0xa9,0x6c,0x56,0xf4,0xea,0x65,0x7a,0xae,0x08,
  0xba,0x78,0x25,0x2e,0x1c,0xa6,0xb4,0xc6,0xe8,0xdd,0x74,0x1f,0x4b,0xbd,0x8b,0x8a,
  0x70,0x3e,0xb5,0x66,0x48,0x03,0xf6,0x0e,0x61,0x35,0x57,0xb9,0x86,0xc1,0x1d,0x9e,
  0xe1,0xf8,0x98,0x11,0x69,0xd9,0x8e,0x94,0x9b,0x1e,0x87,0xe9,0xce,0x55,0x28,0xdf,
  0x8c,0xa1,0x89,0x0d,0xbf,0xe6,0x42,0x68,0x41,0x99,0x2d,0x0f,0xb0,0x54,0xbb,0x16
]);
const RCON = [0x01,0x02,0x04,0x08,0x10,0x20,0x40,0x80,0x1b,0x36];

function rotWord(w) { return ((w << 8) | (w >>> 24)) >>> 0; }
function subWord(w) {
  return ((SBOX[(w >>> 24) & 0xff] << 24) |
          (SBOX[(w >>> 16) & 0xff] << 16) |
          (SBOX[(w >>> 8) & 0xff] << 8) |
          SBOX[w & 0xff]) >>> 0;
}
function keyExpansion(keyBytes) {
  const Nk = keyBytes.length / 4;
  const Nr = Nk + 6;
  const w = new Uint32Array(4 * (Nr + 1));
  for (let i = 0; i < Nk; i++) {
    w[i] = ((keyBytes[4*i] << 24) | (keyBytes[4*i+1] << 16) | (keyBytes[4*i+2] << 8) | keyBytes[4*i+3]) >>> 0;
  }
  for (let i = Nk; i < 4 * (Nr + 1); i++) {
    let temp = w[i - 1];
    if (i % Nk === 0) {
      temp = (subWord(rotWord(temp)) ^ (RCON[(i / Nk) - 1] << 24)) >>> 0;
    } else if (Nk > 6 && (i % Nk === 4)) {
      temp = subWord(temp);
    }
    w[i] = (w[i - Nk] ^ temp) >>> 0;
  }
  return { w, Nr };
}
function gmul(a, b) {
  let p = 0;
  for (let i = 0; i < 8; i++) {
    if (b & 1) p ^= a;
    const hi = a & 0x80;
    a = (a << 1) & 0xff;
    if (hi) a ^= 0x1b;
    b >>>= 1;
  }
  return p;
}
function cipherBlock(input, sched) {
  const { w, Nr } = sched;
  let s = new Uint8Array(16);
  for (let i = 0; i < 16; i++) s[i] = input[i];
  function addRoundKey(r) {
    for (let c = 0; c < 4; c++) {
      const rw = w[r * 4 + c];
      s[c * 4] ^= (rw >>> 24) & 0xff;
      s[c * 4 + 1] ^= (rw >>> 16) & 0xff;
      s[c * 4 + 2] ^= (rw >>> 8) & 0xff;
      s[c * 4 + 3] ^= rw & 0xff;
    }
  }
  addRoundKey(0);
  for (let r = 1; r < Nr; r++) {
    for (let i = 0; i < 16; i++) s[i] = SBOX[s[i]];
    let t = s[1]; s[1] = s[5]; s[5] = s[9]; s[9] = s[13]; s[13] = t;
    t = s[2]; s[2] = s[10]; s[10] = t; t = s[6]; s[6] = s[14]; s[14] = t;
    t = s[15]; s[15] = s[11]; s[11] = s[7]; s[7] = s[3]; s[3] = t;
    for (let c = 0; c < 4; c++) {
      const idx = c * 4;
      const a0 = s[idx], a1 = s[idx+1], a2 = s[idx+2], a3 = s[idx+3];
      s[idx] = gmul(a0, 2) ^ gmul(a1, 3) ^ a2 ^ a3;
      s[idx+1] = a0 ^ gmul(a1, 2) ^ gmul(a2, 3) ^ a3;
      s[idx+2] = a0 ^ a1 ^ gmul(a2, 2) ^ gmul(a3, 3);
      s[idx+3] = gmul(a0, 3) ^ a1 ^ a2 ^ gmul(a3, 2);
    }
    addRoundKey(r);
  }
  for (let i = 0; i < 16; i++) s[i] = SBOX[s[i]];
  let t = s[1]; s[1] = s[5]; s[5] = s[9]; s[9] = s[13]; s[13] = t;
  t = s[2]; s[2] = s[10]; s[10] = t; t = s[6]; s[6] = s[14]; s[14] = t;
  t = s[15]; s[15] = s[11]; s[11] = s[7]; s[7] = s[3]; s[3] = t;
  addRoundKey(Nr);
  return s;
}
function ghashMul(x, y) {
  let z = new Uint32Array(4);
  let v = new Uint32Array(4);
  for (let i = 0; i < 4; i++) {
    v[i] = ((y[i*4] << 24) | (y[i*4+1] << 16) | (y[i*4+2] << 8) | y[i*4+3]) >>> 0;
  }
  for (let i = 0; i < 128; i++) {
    const byteIdx = Math.floor(i / 8);
    const bitIdx = 7 - (i % 8);
    if ((x[byteIdx] >>> bitIdx) & 1) {
      z[0] ^= v[0]; z[1] ^= v[1]; z[2] ^= v[2]; z[3] ^= v[3];
    }
    const lsb = v[3] & 1;
    v[3] = ((v[3] >>> 1) | (v[2] << 31)) >>> 0;
    v[2] = ((v[2] >>> 1) | (v[1] << 31)) >>> 0;
    v[1] = ((v[1] >>> 1) | (v[0] << 31)) >>> 0;
    v[0] = (v[0] >>> 1) >>> 0;
    if (lsb) v[0] ^= 0xe1000000;
  }
  const out = new Uint8Array(16);
  for (let i = 0; i < 4; i++) {
    out[i*4] = (z[i] >>> 24) & 0xff;
    out[i*4+1] = (z[i] >>> 16) & 0xff;
    out[i*4+2] = (z[i] >>> 8) & 0xff;
    out[i*4+3] = z[i] & 0xff;
  }
  return out;
}
function aesGcmEncrypt(keyBytes, ivBytes, ptBytes) {
  const sched = keyExpansion(keyBytes);
  const H = cipherBlock(new Uint8Array(16), sched);
  const J0 = new Uint8Array(16);
  J0.set(ivBytes, 0);
  J0[15] = 1;
  let counter = new Uint8Array(16);
  counter.set(J0);
  function incCounter() {
    for (let i = 15; i >= 12; i--) {
      counter[i] = (counter[i] + 1) & 0xff;
      if (counter[i] !== 0) break;
    }
  }
  const ct = new Uint8Array(ptBytes.length);
  for (let i = 0; i < ptBytes.length; i += 16) {
    incCounter();
    const ks = cipherBlock(counter, sched);
    const blen = Math.min(16, ptBytes.length - i);
    for (let b = 0; b < blen; b++) ct[i + b] = ptBytes[i + b] ^ ks[b];
  }
  let S = new Uint8Array(16);
  for (let i = 0; i < ct.length; i += 16) {
    const block = new Uint8Array(16);
    const blen = Math.min(16, ct.length - i);
    block.set(ct.subarray(i, i + blen));
    for (let b = 0; b < 16; b++) S[b] ^= block[b];
    S = ghashMul(S, H);
  }
  const lenBlock = new Uint8Array(16);
  const ctBits = ct.length * 8;
  lenBlock[12] = (ctBits >>> 24) & 0xff;
  lenBlock[13] = (ctBits >>> 16) & 0xff;
  lenBlock[14] = (ctBits >>> 8) & 0xff;
  lenBlock[15] = ctBits & 0xff;
  for (let b = 0; b < 16; b++) S[b] ^= lenBlock[b];
  S = ghashMul(S, H);
  const J0Enc = cipherBlock(J0, sched);
  const tag = new Uint8Array(16);
  for (let b = 0; b < 16; b++) tag[b] = S[b] ^ J0Enc[b];
  return { ct, tag };
}
function toHex(bytes) {
  return Array.from(bytes).map(b => b.toString(16).padStart(2, '0')).join('');
}
function fromHex(hex) {
  const bytes = new Uint8Array(hex.length / 2);
  for (let i = 0; i < hex.length; i += 2) {
    bytes[i / 2] = parseInt(hex.substring(i, i + 2), 16);
  }
  return bytes;
}

const statusEl = document.getElementById('status');
const saveBtn = document.getElementById('save-btn');
const form = document.getElementById('pairing-form');

const keyValue = new URLSearchParams(window.location.hash.slice(1)).get('key');
const tokenValue = new URLSearchParams(window.location.search).get('token');
const keyMatch = keyValue && /^[0-9a-fA-F]{64}$/.test(keyValue) ? [keyValue, keyValue] : null;
const tokenMatch = tokenValue && /^[0-9a-fA-F]{32}$/.test(tokenValue) ? [tokenValue, tokenValue] : null;

if (!keyMatch || !tokenMatch) {
  statusEl.className = 'status-error';
  statusEl.textContent = 'Invalid setup link. Please scan the QR code on your TV again.';
  statusEl.style.display = 'block';
  saveBtn.disabled = true;
}

form.addEventListener('submit', async (e) => {
  e.preventDefault();
  if (!keyMatch || !tokenMatch) return;

  saveBtn.disabled = true;
  statusEl.className = '';
  statusEl.style.display = 'none';

  try {
    const keyBytes = fromHex(keyMatch[1]);
    const tmdb = document.getElementById('tmdb').value.trim();
    const mdblist = document.getElementById('mdblist').value.trim();
    const sportsInput = document.getElementById('sports');
    const sports = sportsInput ? sportsInput.value.trim() : '';

    const payload = JSON.stringify({ tmdb, mdblist, sports });
    const encoder = new TextEncoder();
    const ptBytes = encoder.encode(payload);

    const ivBytes = new Uint8Array(12);
    if (!window.crypto || !window.crypto.getRandomValues) throw new Error('Secure random numbers are unavailable');
    window.crypto.getRandomValues(ivBytes);

    const { ct, tag } = aesGcmEncrypt(keyBytes, ivBytes, ptBytes);

    const body = JSON.stringify({
      iv: toHex(ivBytes),
      ciphertext: toHex(ct),
      tag: toHex(tag)
    });

    const response = await fetch('/save?token=' + encodeURIComponent(tokenMatch[1]), {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: body
    });

    if (response.ok) {
      statusEl.className = 'status-success';
      statusEl.textContent = 'Keys saved successfully to your TV. You can close this page.';
      statusEl.style.display = 'block';
    } else {
      const errText = await response.text();
      statusEl.className = 'status-error';
      statusEl.textContent = 'Failed to save keys: ' + (errText || response.statusText);
      statusEl.style.display = 'block';
      saveBtn.disabled = false;
    }
  } catch (err) {
    statusEl.className = 'status-error';
    statusEl.textContent = 'Error: ' + (err.message || 'Encryption failed');
    statusEl.style.display = 'block';
    saveBtn.disabled = false;
  }
});
</script>
</body>
</html>"""
    }
}
