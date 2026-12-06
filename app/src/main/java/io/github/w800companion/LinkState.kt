package io.github.w800companion

/** State of the Bluetooth link, shown in the UI and the service notification. */
sealed interface LinkState {
    data object Stopped : LinkState
    data object NoPermission : LinkState
    data object BluetoothOff : LinkState
    data object Listening : LinkState
    data class Connected(val deviceName: String, val handset: String?) : LinkState
    data class Error(val message: String) : LinkState

    fun describe(): String = when (this) {
        Stopped -> "Stopped"
        NoPermission -> "Bluetooth permission missing"
        BluetoothOff -> "Bluetooth is off"
        Listening -> "Waiting for the W800i to connect"
        is Connected -> "Connected to $deviceName"
        is Error -> "Error: $message"
    }
}
