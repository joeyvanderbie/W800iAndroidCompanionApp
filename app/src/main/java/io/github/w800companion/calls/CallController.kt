package io.github.w800companion.calls

import android.Manifest
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.Uri
import android.provider.ContactsContract
import android.telecom.TelecomManager
import android.telephony.TelephonyManager
import android.util.Log
import androidx.core.content.ContextCompat
import io.github.w800companion.R
import io.github.w800companion.protocol.CallState

/**
 * Follows the phone's call state and executes call commands from the W800i.
 *
 * Call audio itself can NOT be forwarded: Android does not give normal apps
 * access to call audio. The W800i acts as a remote control and caller-ID
 * display; the conversation happens on the Android phone or its headset.
 *
 * State comes from the `PHONE_STATE` broadcast (needs READ_PHONE_STATE; the
 * number additionally needs READ_CALL_LOG). Answer / end use
 * [TelecomManager.acceptRingingCall] / [TelecomManager.endCall], which are
 * deprecated but still the only public API for this outside a dialer app
 * (needs ANSWER_PHONE_CALLS). "Silence" mutes the ring stream, because
 * [TelecomManager.silenceRinger] is reserved for system apps.
 */
class CallController(
    private val context: Context,
    private val onChanged: (CallInfo) -> Unit,
    private val onMissed: (CallInfo) -> Unit,
) {
    data class CallInfo(val state: CallState, val number: String = "", val name: String = "")

    @Volatile
    var current = CallInfo(CallState.IDLE)
        private set

    private var ringingSeen = false
    private var answered = false
    private var ringerMuted = false
    private var registered = false

    private val telecom = context.getSystemService(TelecomManager::class.java)
    private val audio = context.getSystemService(AudioManager::class.java)

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, intent: Intent) {
            if (intent.action != TelephonyManager.ACTION_PHONE_STATE_CHANGED) return
            val state = intent.getStringExtra(TelephonyManager.EXTRA_STATE)
            @Suppress("DEPRECATION")
            val number = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER)
            onPhoneState(state, number)
        }
    }

    fun start() {
        if (!has(Manifest.permission.READ_PHONE_STATE)) {
            Log.w(TAG, "READ_PHONE_STATE not granted: calls are not forwarded")
            return
        }
        ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter(TelephonyManager.ACTION_PHONE_STATE_CHANGED),
            ContextCompat.RECEIVER_EXPORTED,
        )
        registered = true
        @SuppressLint("MissingPermission")
        val inCall = runCatching { telecom.isInCall }.getOrDefault(false)
        if (inCall) publish(CallInfo(CallState.ACTIVE))
    }

    fun stop() {
        if (registered) {
            runCatching { context.unregisterReceiver(receiver) }
            registered = false
        }
        restoreRinger()
    }

    @Synchronized
    fun onPhoneState(state: String?, number: String?) {
        when (state) {
            TelephonyManager.EXTRA_STATE_RINGING -> {
                if (!ringingSeen) {
                    ringingSeen = true
                    answered = false
                }
                // The broadcast arrives twice: once without and once with the number.
                val num = number?.takeIf { it.isNotEmpty() } ?: current.number
                val name = lookupName(num).ifEmpty { current.name }
                publish(CallInfo(CallState.RINGING, num, name))
            }
            TelephonyManager.EXTRA_STATE_OFFHOOK -> {
                if (ringingSeen) {
                    answered = true
                    publish(current.copy(state = CallState.ACTIVE))
                } else {
                    publish(CallInfo(CallState.ACTIVE)) // outgoing call
                }
            }
            TelephonyManager.EXTRA_STATE_IDLE -> {
                if (ringingSeen && !answered) onMissed(current)
                ringingSeen = false
                answered = false
                restoreRinger()
                publish(CallInfo(CallState.IDLE))
            }
        }
    }

    /** Caller name seen in the dialer's incoming-call notification (fallback for unknown contacts). */
    @Synchronized
    fun offerCallerName(name: String) {
        if (current.state == CallState.RINGING && current.name.isEmpty() && name.isNotBlank() && name != current.number) {
            publish(current.copy(name = name))
        }
    }

    private fun publish(info: CallInfo) {
        if (info == current) return
        current = info
        onChanged(info)
    }

    // --- commands from the W800i ---------------------------------------------

    @SuppressLint("MissingPermission")
    fun answer(): String {
        if (current.state != CallState.RINGING) return text(R.string.no_incoming_call)
        if (!has(Manifest.permission.ANSWER_PHONE_CALLS)) return text(R.string.answer_not_allowed_permission)
        return try {
            @Suppress("DEPRECATION")
            telecom.acceptRingingCall()
            text(R.string.answered)
        } catch (e: SecurityException) {
            text(R.string.answer_not_allowed)
        }
    }

    @SuppressLint("MissingPermission")
    fun reject(): String {
        if (current.state == CallState.IDLE) return text(R.string.no_call)
        if (!has(Manifest.permission.ANSWER_PHONE_CALLS)) return text(R.string.end_not_allowed_permission)
        return try {
            @Suppress("DEPRECATION")
            if (telecom.endCall()) text(R.string.call_ended) else text(R.string.call_not_ended)
        } catch (e: SecurityException) {
            text(R.string.end_not_allowed)
        }
    }

    @Synchronized
    fun silence(): String {
        if (current.state != CallState.RINGING) return text(R.string.no_incoming_call)
        return try {
            audio.adjustStreamVolume(AudioManager.STREAM_RING, AudioManager.ADJUST_MUTE, 0)
            ringerMuted = true
            text(R.string.ringer_muted)
        } catch (e: SecurityException) {
            // Can happen when muting would change Do Not Disturb.
            text(R.string.ringer_not_muted)
        }
    }

    private fun restoreRinger() {
        if (!ringerMuted) return
        ringerMuted = false
        runCatching { audio.adjustStreamVolume(AudioManager.STREAM_RING, AudioManager.ADJUST_UNMUTE, 0) }
    }

    // --- helpers ---------------------------------------------------------------

    private fun lookupName(number: String): String {
        if (number.isEmpty() || !has(Manifest.permission.READ_CONTACTS)) return ""
        val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
        return try {
            context.contentResolver.query(uri, arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME), null, null, null)
                ?.use { c -> if (c.moveToFirst()) c.getString(0).orEmpty() else "" }
                .orEmpty()
        } catch (e: Exception) {
            Log.w(TAG, "Contact lookup failed", e)
            ""
        }
    }

    private fun text(id: Int) = context.getString(id)

    private fun has(permission: String) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    private companion object {
        const val TAG = "CallController"
    }
}
