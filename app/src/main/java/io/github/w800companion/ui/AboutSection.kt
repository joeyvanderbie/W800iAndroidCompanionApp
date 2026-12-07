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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.w800companion.MidletInstaller
import io.github.w800companion.R

private const val SOURCE_URL = "https://github.com/joeyvanderbie/W800iAndroidCompanionApp"
private const val LICENSE_URL = "$SOURCE_URL/blob/main/LICENSE"

/** One credited component: what it is, what it is used for (string resource), and its license. */
private data class Credit(val name: String, val use: Int, val license: String)

private val credits = listOf(
    Credit("AndroidX & Jetpack Compose", R.string.credit_compose, "Apache 2.0"),
    Credit("Kotlin & kotlinx.coroutines", R.string.credit_kotlin, "Apache 2.0"),
    Credit("Eclipse Compiler for Java (ECJ)", R.string.credit_ecj, "EPL 2.0"),
    Credit("ProGuard", R.string.credit_proguard, "GPL 2.0"),
    Credit("MicroEmulator", R.string.credit_microemu, "LGPL 2.1 / Apache 2.0"),
)

private fun Context.appVersion(): String {
    val info = packageManager.getPackageInfo(packageName, 0)
    return getString(R.string.about_version, info.versionName.orEmpty(), info.longVersionCode.toInt())
}

@Composable
fun AboutSection() {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val appVersion = remember { context.appVersion() }
    val notIncluded = stringResource(R.string.about_not_included)
    val midletVersion = remember { MidletInstaller.bundledVersion(context) } ?: notIncluded

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(R.string.about), style = MaterialTheme.typography.titleMedium)
            InfoRow(stringResource(R.string.about_android_app), appVersion)
            InfoRow(stringResource(R.string.about_w800_app), midletVersion)
            InfoRow(stringResource(R.string.about_made_by), "Joey van der Bie")
            InfoRow(stringResource(R.string.about_developed_with), "Claude Code (Anthropic)")
            InfoRow(stringResource(R.string.about_license), stringResource(R.string.about_license_value))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { uriHandler.openUri(SOURCE_URL) }) { Text(stringResource(R.string.about_source)) }
                OutlinedButton(onClick = { uriHandler.openUri(LICENSE_URL) }) { Text(stringResource(R.string.about_license)) }
            }

            Text(stringResource(R.string.about_credits), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
            credits.forEach { c ->
                Text(
                    "${c.name} – ${stringResource(c.use)} (${c.license})",
                    style = MaterialTheme.typography.bodySmall,
                )
            }

            Text(
                stringResource(R.string.trademarks),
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
