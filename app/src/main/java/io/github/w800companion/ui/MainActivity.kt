package io.github.w800companion.ui

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.w800companion.Hub
import io.github.w800companion.LinkState
import io.github.w800companion.MidletInstaller
import io.github.w800companion.link.CompanionService
import io.github.w800companion.notifications.ForwarderListenerService

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val colors = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()
            MaterialTheme(colorScheme = colors) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    MainScreen()
                }
            }
        }
    }
}

private val bluetoothPermissions = arrayOf(
    Manifest.permission.BLUETOOTH_CONNECT,
    Manifest.permission.BLUETOOTH_ADVERTISE,
)

private val phonePermissions = arrayOf(
    Manifest.permission.READ_PHONE_STATE,
    Manifest.permission.READ_CALL_LOG,
    Manifest.permission.ANSWER_PHONE_CALLS,
    Manifest.permission.READ_CONTACTS,
    Manifest.permission.SEND_SMS,
)

private fun Context.granted(vararg permissions: String) = permissions.all {
    ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED
}

private fun Context.notificationsAllowed() =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || granted(Manifest.permission.POST_NOTIFICATIONS)

private fun Context.hasNotificationAccess() =
    NotificationManagerCompat.getEnabledListenerPackages(this).contains(packageName)

private fun Context.ignoresBatteryOptimizations() =
    getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName)

@Composable
private fun MainScreen() {
    val context = LocalContext.current
    val linkState by Hub.linkState.collectAsStateWithLifecycle()
    val lastEvent by Hub.lastEvent.collectAsStateWithLifecycle()

    // Bumped on resume and after permission dialogs, to re-read system state.
    var refresh by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { refresh++ }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { refresh++ }

    // Reading `refresh` makes these recompute when it changes.
    val btOk = refresh >= 0 && context.granted(*bluetoothPermissions)
    val phoneOk = refresh >= 0 && context.granted(*phonePermissions)
    val notifOk = refresh >= 0 && context.notificationsAllowed()
    val accessOk = refresh >= 0 && context.hasNotificationAccess()
    val batteryOk = refresh >= 0 && context.ignoresBatteryOptimizations()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("W800 Companion", style = MaterialTheme.typography.headlineMedium)
        Text(
            "Shows calls, SMS and WhatsApp notifications from this phone on a Sony Ericsson W800i " +
                "over Bluetooth, and lets you answer calls and reply from its keypad.",
            style = MaterialTheme.typography.bodyMedium,
        )

        StatusCard(linkState, lastEvent, canStart = btOk)

        SectionTitle("Setup")
        StepRow("1. Bluetooth permission", btOk, "Grant") {
            permissionLauncher.launch(bluetoothPermissions)
        }
        StepRow("2. Show the status notification", notifOk, "Grant") {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                permissionLauncher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
            }
        }
        StepRow("3. Phone, contacts and SMS permissions", phoneOk, "Grant") {
            permissionLauncher.launch(phonePermissions)
        }
        StepRow("4. Notification access (WhatsApp, SMS)", accessOk, "Open") {
            openNotificationAccess(context)
        }
        if (!accessOk) {
            Hint(
                "Android blocks notification access for apps installed outside the Play Store. " +
                    "If the switch is greyed out: App info → ⋮ menu → \"Allow restricted settings\", " +
                    "then try again.",
            )
            OutlinedButton(onClick = { openAppInfo(context) }) { Text("Open app info") }
        }
        StepRow("5. Run in the background (battery)", batteryOk, "Allow") {
            requestBatteryExemption(context)
        }
        StepRow("6. Pair the W800i with this phone", null, "Bluetooth") {
            context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Can't find this phone on the W800i? Make it visible for 2 minutes, then use Search " +
                    "in the W800i app.",
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodySmall,
            )
            OutlinedButton(onClick = { makeDiscoverable(context) }, enabled = btOk) { Text("Make visible") }
        }
        Hint(
            "Or choose Enter address in the W800i app's phone list. This phone's Bluetooth address is " +
                "under Settings → About phone (Bluetooth address).",
        )
        StepRow("7. Install the app on the W800i", null, "Send") {
            if (MidletInstaller.isBundled(context)) {
                MidletInstaller.share(context)
            } else {
                Toast.makeText(context, "MIDlet not bundled in this build", Toast.LENGTH_LONG).show()
            }
        }
        Hint(
            "Choose \"Bluetooth\" and then the W800i. On the W800i accept the file and choose Install. " +
                "Start \"W800 Companion\" (Menu → Organiser → Applications), pick this phone, and allow " +
                "Bluetooth access when asked.",
        )

        SectionTitle("Forward")
        Options()

        SectionTitle("Test")
        OutlinedButton(onClick = { Hub.sendTestNotification() }) { Text("Send test message to the W800i") }

        Spacer(Modifier.height(8.dp))
        AboutSection()
    }
}

@Composable
private fun StatusCard(state: LinkState, lastEvent: String, canStart: Boolean) {
    val context = LocalContext.current
    val running = state != LinkState.Stopped
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Status", style = MaterialTheme.typography.titleMedium)
            Text(state.describe(), fontWeight = FontWeight.Bold)
            if (state is LinkState.Connected && state.handset != null) {
                Text("Handset: ${state.handset}", style = MaterialTheme.typography.bodySmall)
            }
            if (lastEvent.isNotEmpty()) {
                Text(lastEvent, style = MaterialTheme.typography.bodySmall)
            }
            Row {
                if (running) {
                    Button(onClick = { CompanionService.stop(context) }) { Text("Stop") }
                } else {
                    Button(onClick = { CompanionService.start(context) }, enabled = canStart) { Text("Start") }
                }
            }
            if (!canStart && !running) {
                Text("Grant the Bluetooth permission first.", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun Options() {
    val prefs = Hub.prefs
    var whatsApp by remember { mutableStateOf(prefs.forwardWhatsApp) }
    var sms by remember { mutableStateOf(prefs.forwardSms) }
    var calls by remember { mutableStateOf(prefs.forwardCalls) }
    var secure by remember { mutableStateOf(prefs.secureLink) }
    var boot by remember { mutableStateOf(prefs.startOnBoot) }

    ToggleRow("WhatsApp messages", whatsApp) { whatsApp = it; prefs.forwardWhatsApp = it }
    ToggleRow("SMS messages", sms) { sms = it; prefs.forwardSms = it }
    ToggleRow("Phone calls", calls) { calls = it; prefs.forwardCalls = it }
    ToggleRow("Start when the phone boots", boot) { boot = it; prefs.startOnBoot = it }
    ToggleRow("Secure Bluetooth link (restart service after changing)", secure) {
        secure = it
        prefs.secureLink = it
    }
    Hint("Only turn off \"Secure Bluetooth link\" if the W800i cannot connect while it is paired.")
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
}

@Composable
private fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall)
}

/** One setup step. [done] = null means "can't be checked automatically". */
@Composable
private fun StepRow(label: String, done: Boolean?, action: String, onClick: () -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            when (done) {
                true -> "✅"
                false -> "⚠️"
                null -> "•"
            },
        )
        Spacer(Modifier.width(8.dp))
        Text(label, modifier = Modifier.weight(1f))
        if (done != true) {
            OutlinedButton(onClick = onClick) { Text(action) }
        }
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

/** Asks Android to make this phone discoverable, so a W800i inquiry ("Search") can find it. */
private fun makeDiscoverable(context: Context) {
    val intent = Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE)
        .putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, 120)
    try {
        context.startActivity(intent)
    } catch (e: Exception) {
        Toast.makeText(context, "Could not make the phone visible: ${e.message}", Toast.LENGTH_LONG).show()
    }
}

private fun openNotificationAccess(context: Context) {
    val component = ComponentName(context, ForwarderListenerService::class.java).flattenToString()
    val detail = Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
        .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, component)
    try {
        context.startActivity(detail)
    } catch (e: Exception) {
        context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
    }
}

private fun openAppInfo(context: Context) {
    context.startActivity(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
    )
}

@android.annotation.SuppressLint("BatteryLife") // sideloaded companion app that must keep a Bluetooth link open
private fun requestBatteryExemption(context: Context) {
    context.startActivity(
        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, ("package:" + context.packageName).toUri()),
    )
}
