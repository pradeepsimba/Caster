package mano.algo.caster.ui

import androidx.compose.ui.text.style.TextOverflow
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mano.algo.caster.CrashLog

/** Shows why the app closed, if it did, with a button to copy the full record. */
@Composable
fun DiagnosticsCard() {
    val context = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var report by remember { mutableStateOf("") }
    var loaded by remember { mutableStateOf(false) }

    LaunchedEffect(context) {
        report = withContext(Dispatchers.IO) { CrashLog.read(context) }
        loaded = true
    }

    val scheme = MaterialTheme.colorScheme
    CasterCard(high = false) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("If the app keeps closing", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!loaded) {
                Text(
                    "Checking diagnostics…",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            } else if (report.isBlank()) {
                Text(
                    "Nothing recorded yet. If Caster closes by itself, open this page again: it keeps the reason.",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            } else {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = scheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.4f)),
                ) {
                    Text(
                        report.takeLast(1600),
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier.padding(12.dp),
                    )
                }
                if (report.contains("o-kill", ignoreCase = true) || report.contains("POWER SAVING")) {
                    Text(
                        "Your phone's own battery manager is closing Caster, not a crash. Open the app's settings → Battery, " +
                            "allow background activity and auto-start, and lock Caster in the recent apps list.",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                    )
                    OutlinedButton(onClick = {
                        context.startActivity(
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
                        )
                    }, shape = RoundedCornerShape(14.dp)) { Text("Open app settings", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        context.getSystemService(ClipboardManager::class.java)
                            .setPrimaryClip(ClipData.newPlainText("Caster report", report))
                        Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
                    }, shape = RoundedCornerShape(14.dp)) { Text("Copy report") }
                    OutlinedButton(onClick = {
                        scope.launch {
                            val bundle = withContext(Dispatchers.IO) { CrashLog.exportBundle(context) }
                            val share = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, "Caster diagnostics")
                                putExtra(Intent.EXTRA_TEXT, bundle)
                            }
                            context.startActivity(Intent.createChooser(share, "Share diagnostics"))
                        }
                    }, shape = RoundedCornerShape(14.dp)) { Text("Share bundle") }
                    androidx.compose.material3.IconButton(onClick = {
                        report = ""
                        scope.launch(kotlinx.coroutines.Dispatchers.IO) { CrashLog.clear(context) }
                    }) {
                        androidx.compose.material3.Icon(
                            androidx.compose.material.icons.Icons.Filled.Close,
                            contentDescription = "Clear report",
                        )
                    }
                }
            }
        }
    }
}
