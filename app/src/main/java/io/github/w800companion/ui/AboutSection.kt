package io.github.w800companion.ui

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.w800companion.MidletInstaller

private const val SOURCE_URL = "https://github.com/joeyvanderbie/W800iAndroidCompanionApp"
private const val LICENSE_URL = "$SOURCE_URL/blob/main/LICENSE"

/** One credited component: what it is, what it is used for, and its license. */
private data class Credit(val name: String, val use: String, val license: String)

private val credits = listOf(
    Credit("AndroidX & Jetpack Compose", "Android app user interface", "Apache 2.0"),
    Credit("Kotlin & kotlinx.coroutines", "Android app language and background work", "Apache 2.0"),
    Credit("Eclipse Compiler for Java (ECJ)", "compiling the W800i app for Java ME", "EPL 2.0"),
    Credit("ProGuard", "shrinking and preverifying the W800i app", "GPL 2.0"),
    Credit("MicroEmulator", "Java ME API stubs and UI preview", "LGPL 2.1 / Apache 2.0"),
)

private fun Context.appVersion(): String {
    val info = packageManager.getPackageInfo(packageName, 0)
    return "${info.versionName} (build ${info.longVersionCode})"
}

@Composable
fun AboutSection() {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val appVersion = remember { context.appVersion() }
    val midletVersion = remember { MidletInstaller.bundledVersion(context) ?: "not included" }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("About", style = MaterialTheme.typography.titleMedium)
            InfoRow("Android app", appVersion)
            InfoRow("W800i app (included)", midletVersion)
            InfoRow("Made by", "Joey van der Bie")
            InfoRow("Developed with", "Claude Code (Anthropic)")
            InfoRow("License", "GNU GPL v3 or later")

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { uriHandler.openUri(SOURCE_URL) }) { Text("Source code") }
                OutlinedButton(onClick = { uriHandler.openUri(LICENSE_URL) }) { Text("License") }
            }

            Text("Credits", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
            credits.forEach { c ->
                Text(
                    "${c.name} – ${c.use} (${c.license})",
                    style = MaterialTheme.typography.bodySmall,
                )
            }

            Text(
                "Sony Ericsson, W800i and WhatsApp are trademarks of their respective owners. " +
                    "This project is not affiliated with them.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(value, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
    }
}
