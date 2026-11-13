package app.channelsplus.pairing

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.channelsplus.ui.components.SafeVertical

data class PairingPresentation(val qrCode: Bitmap, val address: String)

@Composable
fun PhonePairingDialog(pairing: PairingPresentation, onDismiss: () -> Unit) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
            // The width of the title-safe area on a 960dp-wide TV screen.
            modifier = Modifier.width(864.dp).padding(vertical = SafeVertical),
        ) {
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(28.dp),
                verticalArrangement = Arrangement.spacedBy(22.dp),
            ) {
                Text("Set up from phone", style = MaterialTheme.typography.headlineMedium)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(28.dp),
                ) {
                    Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface) {
                        Image(
                            bitmap = pairing.qrCode.asImageBitmap(),
                            contentDescription = "Pairing QR code",
                            modifier = Modifier.size(300.dp),
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Scan this code with your phone camera.", style = MaterialTheme.typography.titleMedium)
                        Text("Open the page, enter the keys you want to add, then save them to this TV.")
                        Text("Blank fields keep the saved key unchanged.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(pairing.address, fontWeight = FontWeight.Medium)
                        Text(
                            "The page loads over plain HTTP. An active attacker changing traffic on this Wi-Fi could alter it.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                }
            }
        }
    }
}

@Composable
fun PhonePairingErrorDialog(message: String, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Phone setup unavailable") },
        text = { Text(message) },
        confirmButton = { Button(onClick = onDismiss) { Text("Close") } },
    )
}
