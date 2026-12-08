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
import androidx.compose.ui.res.stringResource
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
import io.github.w800companion.R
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
        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineMedium)
        Text(
            stringResource(R.string.intro),
            style = MaterialTheme.typography.bodyMedium,
        )

        StatusCard(linkState, lastEvent, canStart = btOk)

        SectionTitle(stringResource(R.string.section_setup))
        StepRow(stringResource(R.string.step_bluetooth), btOk, stringResource(R.string.action_grant)) {
            permissionLauncher.launch(bluetoothPermissions)
        }
        StepRow(stringResource(R.string.step_notifications), notifOk, stringResource(R.string.action_grant)) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                permissionLauncher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
            }
        }
        StepRow(stringResource(R.string.step_phone), phoneOk, stringResource(R.string.action_grant)) {
            permissionLauncher.launch(phonePermissions)
        }
        StepRow(stringResource(R.string.step_access), accessOk, stringResource(R.string.action_open)) {
            openNotificationAccess(context)
        }
        if (!accessOk) {
            Hint(stringResource(R.string.hint_restricted))
            OutlinedButton(onClick = { openAppInfo(context) }) { Text(stringResource(R.string.open_app_info)) }
        }
        StepRow(stringResource(R.string.step_battery), batteryOk, stringResource(R.string.action_allow)) {
            requestBatteryExemption(context)
        }
        StepRow(stringResource(R.string.step_pair), null, stringResource(R.string.action_bluetooth)) {
            context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.hint_visible),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodySmall,
            )
            OutlinedButton(onClick = { makeDiscoverable(context) }, enabled = btOk) { Text(stringResource(R.string.make_visible)) }
        }
        Hint(stringResource(R.string.hint_address))
        val notBundled = stringResource(R.string.midlet_not_bundled)
        StepRow(stringResource(R.string.step_install), null, stringResource(R.string.action_send)) {
            if (MidletInstaller.isBundled(context)) {
                MidletInstaller.share(context)
            } else {
                Toast.makeText(context, notBundled, Toast.LENGTH_LONG).show()
            }
        }
        Hint(stringResource(R.string.hint_install))

        SectionTitle(stringResource(R.string.section_forward))
        Options()

        SectionTitle(stringResource(R.string.section_test))
        OutlinedButton(onClick = { Hub.sendTestNotification() }) { Text(stringResource(R.string.send_test)) }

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
            Text(stringResource(R.string.status), style = MaterialTheme.typography.titleMedium)
            Text(state.describe(context), fontWeight = FontWeight.Bold)
            if (state is LinkState.Connected && state.handset != null) {
                Text(stringResource(R.string.handset, state.handset), style = MaterialTheme.typography.bodySmall)
            }
            if (lastEvent.isNotEmpty()) {
                Text(lastEvent, style = MaterialTheme.typography.bodySmall)
            }
            Row {
                if (running) {
                    Button(onClick = { CompanionService.stop(context) }) { Text(stringResource(R.string.stop)) }
                } else {
                    Button(onClick = { CompanionService.start(context) }, enabled = canStart) { Text(stringResource(R.string.start)) }
                }
            }
            if (!canStart && !running) {
                Text(stringResource(R.string.grant_bluetooth_first), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun Options() {
    val prefs = Hub.prefs
    var whatsApp by remember { mutableStateOf(prefs.forwardWhatsApp) }
    var signal by remember { mutableStateOf(prefs.forwardSignal) }
    var sms by remember { mutableStateOf(prefs.forwardSms) }
    var calls by remember { mutableStateOf(prefs.forwardCalls) }
    var secure by remember { mutableStateOf(prefs.secureLink) }
    var boot by remember { mutableStateOf(prefs.startOnBoot) }

    ToggleRow(stringResource(R.string.opt_whatsapp), whatsApp) { whatsApp = it; prefs.forwardWhatsApp = it }
    ToggleRow(stringResource(R.string.opt_signal), signal) { signal = it; prefs.forwardSignal = it }
    ToggleRow(stringResource(R.string.opt_sms), sms) { sms = it; prefs.forwardSms = it }
    ToggleRow(stringResource(R.string.opt_calls), calls) { calls = it; prefs.forwardCalls = it }
    ToggleRow(stringResource(R.string.opt_boot), boot) { boot = it; prefs.startOnBoot = it }
    ToggleRow(stringResource(R.string.opt_secure), secure) {
        secure = it
        prefs.secureLink = it
    }
    Hint(stringResource(R.string.hint_secure))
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
        Toast.makeText(context, context.getString(R.string.could_not_make_visible, e.message.orEmpty()), Toast.LENGTH_LONG).show()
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
