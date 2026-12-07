package io.github.w800companion.sms

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.telephony.SmsManager
import android.util.Log
import io.github.w800companion.R

/** Sends a new SMS from the Android phone's own number. */
object SmsSender {
    fun send(context: Context, number: String, text: String): String {
        if (context.checkSelfPermission(Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED) {
            return context.getString(R.string.sms_not_allowed)
        }
        return try {
            val sms = context.getSystemService(SmsManager::class.java)
            val parts = sms.divideMessage(text)
            if (parts.size > 1) {
                sms.sendMultipartTextMessage(number, null, parts, null, null)
            } else {
                sms.sendTextMessage(number, null, text, null, null)
            }
            context.getString(R.string.sms_sent)
        } catch (e: Exception) {
            Log.w("SmsSender", "Sending SMS failed", e)
            context.getString(R.string.sms_failed)
        }
    }
}
