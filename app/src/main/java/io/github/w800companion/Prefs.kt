package io.github.w800companion

import android.content.Context
import androidx.core.content.edit
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty

/** User settings, stored in SharedPreferences. */
class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var forwardWhatsApp by flag("forward_whatsapp", true)
    var forwardSignal by flag("forward_signal", true)
    var forwardSms by flag("forward_sms", true)
    var forwardCalls by flag("forward_calls", true)

    /**
     * Use an authenticated + encrypted RFCOMM socket. Works with phones that
     * were paired normally; switch off only if the W800i fails to connect.
     */
    var secureLink by flag("secure_link", true)

    var startOnBoot by flag("start_on_boot", false)

    private fun flag(key: String, default: Boolean) = object : ReadWriteProperty<Any, Boolean> {
        override fun getValue(thisRef: Any, property: KProperty<*>) = sp.getBoolean(key, default)
        override fun setValue(thisRef: Any, property: KProperty<*>, value: Boolean) {
            sp.edit { putBoolean(key, value) }
        }
    }
}
