package io.github.w800companion

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File

/**
 * The MIDlet (W800Companion.jar) is bundled in the APK's assets. This
 * copies it to the cache and opens the share sheet, so it can be sent to
 * the W800i with "Bluetooth"; the W800i then offers to install it.
 */
object MidletInstaller {
    private const val JAR = "W800Companion.jar"

    fun isBundled(context: Context): Boolean =
        runCatching { context.assets.open("midlet/$JAR").close() }.isSuccess

    /** Version of the bundled MIDlet (from its .jad), or null if it is not bundled. */
    fun bundledVersion(context: Context): String? =
        runCatching {
            context.assets.open("midlet/W800Companion.jad").bufferedReader().use { parseMidletVersion(it.readText()) }
        }.getOrNull()

    /** Reads `MIDlet-Version` from the text of a .jad descriptor. */
    fun parseMidletVersion(jad: String): String? =
        jad.lineSequence()
            .map { it.trim() }
            .firstOrNull { it.startsWith("MIDlet-Version:") }
            ?.substringAfter(':')
            ?.trim()
            ?.ifEmpty { null }

    fun share(context: Context) {
        val dir = File(context.cacheDir, "midlet").apply { mkdirs() }
        val file = File(dir, JAR)
        context.assets.open("midlet/$JAR").use { input ->
            file.outputStream().use { input.copyTo(it) }
        }
        val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
        // Android's Bluetooth share target does not accept application/java-archive,
        // so a .jar would not show "Bluetooth" in the share sheet. A jar is a ZIP
        // file, and application/zip is accepted; the file name stays *.jar, which is
        // what the W800i uses to recognise and install the MIDlet.
        val send = Intent(Intent.ACTION_SEND)
            .setType("application/zip")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(
            Intent.createChooser(send, context.getString(R.string.send_midlet_title)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}
