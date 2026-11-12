package app.channelsplus

import app.channelsplus.pairing.LocalPairingServer
import app.channelsplus.pairing.PairingQrCode
import com.google.zxing.BinaryBitmap
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

class LocalPairingTest {
    private val loopback get() = InetAddress.getByName("127.0.0.1")

    @Test fun qrCodeDecodesToTheExactPairingLink() {
        val link = "http://127.0.0.1:12345/?token=00000000000000000000000000000000#key=" + "00".repeat(32)
        val matrix = PairingQrCode.matrix(link, 512)
        val pixels = IntArray(matrix.width * matrix.height) { index ->
            val x = index % matrix.width
            val y = index / matrix.width
            if (matrix.get(x, y)) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
        }
        val decoded = QRCodeReader().decode(BinaryBitmap(HybridBinarizer(RGBLuminanceSource(matrix.width, matrix.height, pixels))))
        assertEquals(link, decoded.text)
    }

    @Test fun decryptsPublishedAesGcmVectors() {
        val key14 = LocalPairingServer.hexToBytes("00".repeat(32))
        val iv14 = LocalPairingServer.hexToBytes("00".repeat(12))
        val ct14 = LocalPairingServer.hexToBytes("cea7403d4d606b6e074ec5d3baf39d18")
        val tag14 = LocalPairingServer.hexToBytes("d0d1c8a799996bf0265b98b5d48ab919")
        assertEquals("00".repeat(16), LocalPairingServer.bytesToHex(LocalPairingServer.decryptAesGcm(iv14, ct14, tag14, key14)))

        val key15 = LocalPairingServer.hexToBytes("feffe9928665731c6d6a8f9467308308feffe9928665731c6d6a8f9467308308")
        val iv15 = LocalPairingServer.hexToBytes("cafebabefacedbaddecaf888")
        val ct15 = LocalPairingServer.hexToBytes("522dc1f099567d07f47f37a32a84427d643a8cdcbfe5c0c97598a2bd2555d1aa8cb08e48590dbb3da7b08b1056828838c5f61e6393ba7a0abcc9f662898015ad")
        val tag15 = LocalPairingServer.hexToBytes("b094dac5d93471bdec1a502270e3cc6c")
        val expected = "d9313225f88406e5a55909c5aff5269a86a7a9531534f7da2e4c303d8a318a721c3c0c95956809532fcf0e2449a6b525b16aedf5aa0de657ba637b391aafd255"
        assertEquals(expected, LocalPairingServer.bytesToHex(LocalPairingServer.decryptAesGcm(iv15, ct15, tag15, key15)))
    }

    @Test fun rejectsMissingAndBadTokensWithoutCors() {
        val server = server()
        server.start()
        try {
            val missing = connection("http://127.0.0.1:${server.port}/")
            assertEquals(403, missing.responseCode)
            assertNull(missing.getHeaderField("Access-Control-Allow-Origin"))
            val bad = connection("http://127.0.0.1:${server.port}/?token=bad")
            assertEquals(403, bad.responseCode)
            assertNull(bad.getHeaderField("Access-Control-Allow-Origin"))
            val good = connection("http://127.0.0.1:${server.port}/?token=${server.token}")
            assertEquals(200, good.responseCode)
            val html = good.inputStream.bufferedReader().use { it.readText() }
            assertTrue(html.contains("Keys are encrypted on your phone before being sent over Wi-Fi"))
            assertTrue(html.contains("plain HTTP"))
            assertFalse(html.contains("End-to-End Encrypted"))
        } finally {
            server.stop()
        }
    }

    @Test fun sportsFieldIsOnlyOnThePageWhenAskedFor() {
        for (askForSports in listOf(false, true)) {
            val server = LocalPairingServer(loopback, { _, _, _ -> true }, askForSports = askForSports)
            server.start()
            try {
                val html = connection("http://127.0.0.1:${server.port}/?token=${server.token}").inputStream.bufferedReader().use { it.readText() }
                assertEquals(askForSports, html.contains("id=\"sports\""))
                assertEquals(askForSports, html.contains("Sports Streams"))
            } finally {
                server.stop()
            }
        }
    }

    @Test fun rejectsPlaintextBodies() {
        val server = server()
        server.start()
        try {
            val response = post(server, """{"tmdb":"made-up-value"}""")
            assertEquals(400, response.responseCode)
        } finally {
            server.stop()
        }
    }

    @Test fun savesOnlyAuthenticatedEncryptedPayloadAndStops() {
        val saved = AtomicReference<Triple<String?, String?, String?>?>()
        val savedLatch = CountDownLatch(1)
        val server = server(
            credentialSaver = { tmdb, mdblist, sports -> saved.set(Triple(tmdb, mdblist, sports)); true },
            onSaved = { savedLatch.countDown() },
        )
        server.start()
        try {
            val response = post(server, encryptedPayload(server, """{"tmdb":"example-tmdb","mdblist":"example-mdblist","sports":"00000000-0000-4000-8000-000000000001"}"""))
            assertEquals(200, response.responseCode)
            assertTrue(savedLatch.await(2, TimeUnit.SECONDS))
            assertEquals(Triple("example-tmdb", "example-mdblist", "00000000-0000-4000-8000-000000000001"), saved.get())
            Thread.sleep(100)
            assertFalse(canConnect(server.port))
        } finally {
            server.stop()
        }
    }

    @Test fun rejectsMalformedEncryptedPayloadAndKeepsServerOpen() {
        val server = server()
        server.start()
        try {
            assertEquals(400, post(server, """{"iv":"00","ciphertext":"00","tag":"00"}""").responseCode)
            assertEquals(200, connection("http://127.0.0.1:${server.port}/?token=${server.token}").responseCode)
        } finally {
            server.stop()
        }
    }

    @Test fun fiveBadTokensBlockInvalidTokensButDoNotRejectTheValidPhoneToken() {
        val expired = CountDownLatch(1)
        val server = server(onExpired = { expired.countDown() })
        server.start()
        try {
            repeat(5) { index -> assertEquals("HTTP/1.1 403 Forbidden", get(server, "/?token=wrong$index", from = "127.0.0.2")) }
            assertNull(get(server, "/?token=another-wrong-token", from = "127.0.0.2"))
            // A valid QR token is still accepted, even if an attacker shares the phone's source IP.
            assertEquals("HTTP/1.1 200 OK", get(server, "/?token=${server.token}", from = "127.0.0.2"))
            assertEquals("HTTP/1.1 200 OK", get(server, "/?token=${server.token}", from = "127.0.0.1"))
            assertFalse(expired.await(300, TimeUnit.MILLISECONDS))
        } finally {
            server.stop()
        }
    }

    @Test fun manyBadTokensFromManyDevicesCannotStopThePairingServer() {
        val expired = CountDownLatch(1)
        val server = server(onExpired = { expired.countDown() })
        server.start()
        try {
            for (device in 2..11) repeat(5) { get(server, "/?token=wrong$it", from = "127.0.0.$device") }
            assertFalse(expired.await(300, TimeUnit.MILLISECONDS))
            assertEquals("HTTP/1.1 200 OK", get(server, "/?token=${server.token}", from = "127.0.0.1"))
            assertTrue(canConnect(server.port))
        } finally {
            server.stop()
        }
    }

    @Test fun droppingAConnectionDoesNotStopPairing() {
        val server = server()
        server.start()
        try {
            Socket("127.0.0.1", server.port).apply {
                getOutputStream().write("GET /".toByteArray())
                getOutputStream().flush()
                setSoLinger(true, 0)
                close()
            }
            Thread.sleep(150)
            assertEquals(200, connection("http://127.0.0.1:${server.port}/?token=${server.token}").responseCode)
        } finally {
            server.stop()
        }
    }

    @Test fun phonePairingSkipsEmptyCredentialFields() {
        val saved = AtomicReference<Triple<String?, String?, String?>?>()
        val server = server(credentialSaver = { tmdb, mdblist, sports -> saved.set(Triple(tmdb, mdblist, sports)); true })
        server.start()
        try {
            assertEquals(200, post(server, encryptedPayload(server, """{"tmdb":"","mdblist":"new-list","sports":""}""")).responseCode)
            assertEquals(Triple(null, "new-list", null), saved.get())
        } finally {
            server.stop()
        }
    }

    private fun server(
        credentialSaver: (String?, String?, String?) -> Boolean = { _, _, _ -> true },
        onSaved: (() -> Unit)? = null,
        onExpired: (() -> Unit)? = null,
    ) = LocalPairingServer(loopback, credentialSaver, onSaved, onExpired)

    private fun connection(url: String) = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 2_000
        readTimeout = 2_000
    }

    private fun post(server: LocalPairingServer, body: String): HttpURLConnection {
        val bytes = body.toByteArray(Charsets.UTF_8)
        val connection = connection("http://127.0.0.1:${server.port}/save?token=${server.token}").apply {
            requestMethod = "POST"
            doOutput = true
            setFixedLengthStreamingMode(bytes.size)
            setRequestProperty("Content-Type", "application/json")
        }
        connection.outputStream.use { it.write(bytes) }
        return connection
    }

    private fun encryptedPayload(server: LocalPairingServer, plaintext: String): String {
        val iv = ByteArray(12).also(java.security.SecureRandom()::nextBytes)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(Cipher.ENCRYPT_MODE, SecretKeySpec(LocalPairingServer.hexToBytes(server.keyHex), "AES"), GCMParameterSpec(128, iv))
        }
        val sealed = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val body = JSONObject()
            .put("iv", LocalPairingServer.bytesToHex(iv))
            .put("ciphertext", LocalPairingServer.bytesToHex(sealed.copyOfRange(0, sealed.size - 16)))
            .put("tag", LocalPairingServer.bytesToHex(sealed.copyOfRange(sealed.size - 16, sealed.size)))
        return body.toString()
    }

    /** The status line of a GET sent from loopback address [from], or null if the server hangs up. */
    private fun get(server: LocalPairingServer, path: String, from: String): String? = Socket().use { socket ->
        socket.bind(InetSocketAddress(from, 0))
        socket.connect(InetSocketAddress("127.0.0.1", server.port), 2_000)
        socket.soTimeout = 2_000
        socket.getOutputStream().write("GET $path HTTP/1.1\r\nHost: tv\r\n\r\n".toByteArray(Charsets.US_ASCII))
        runCatching { socket.getInputStream().bufferedReader().readLine() }.getOrNull()
    }

    private fun canConnect(port: Int): Boolean = runCatching {
        Socket("127.0.0.1", port).use { true }
    }.getOrDefault(false)
}
