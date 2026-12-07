package io.github.w800companion

import android.content.Context

/** State of the Bluetooth link, shown in the UI and the service notification. */
sealed interface LinkState {
    data object Stopped : LinkState
    data object NoPermission : LinkState
    data object BluetoothOff : LinkState
    data object Listening : LinkState
    data class Connected(val deviceName: String, val handset: String?) : LinkState
    data class Error(val message: String) : LinkState

    fun describe(context: Context): String = when (this) {
        Stopped -> context.getString(R.string.state_stopped)
        NoPermission -> context.getString(R.string.state_no_permission)
        BluetoothOff -> context.getString(R.string.state_bluetooth_off)
        Listening -> context.getString(R.string.state_listening)
        is Connected -> context.getString(R.string.state_connected, deviceName)
        is Error -> context.getString(R.string.state_error, message)
    }
}
