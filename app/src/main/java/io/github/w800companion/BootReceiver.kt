package io.github.w800companion

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import io.github.w800companion.link.CompanionService

/** Starts the companion service after a reboot, if the user enabled that. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        if (!Hub.prefs.startOnBoot) return
        try {
            CompanionService.start(context)
        } catch (e: Exception) {
            Log.w("BootReceiver", "Could not start service after boot", e)
        }
    }
}
