package io.github.w800companion.contacts

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.util.Log
import io.github.w800companion.protocol.ContactRow

/** Phone numbers from the Android contacts, for new SMS messages on the W800i. */
object ContactFinder {
    private const val TAG = "ContactFinder"
    private const val MAX_FAVOURITES = 30
    private const val MAX_RESULTS = 20

    /** Contacts marked as favourite (★ in the contacts app), one row per number. */
    fun favourites(context: Context): List<ContactRow> =
        query(context, Phone.CONTENT_URI, "${Phone.STARRED} = 1", MAX_FAVOURITES)

    /** Contacts whose name or number matches [text]. */
    fun search(context: Context, text: String): List<ContactRow> {
        if (text.isBlank()) return favourites(context)
        val uri = Uri.withAppendedPath(Phone.CONTENT_FILTER_URI, Uri.encode(text.trim()))
        return query(context, uri, null, MAX_RESULTS)
    }

    private fun query(context: Context, uri: Uri, selection: String?, limit: Int): List<ContactRow> {
        if (context.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            return emptyList()
        }
        val rows = mutableListOf<ContactRow>()
        val seen = HashSet<String>()
        try {
            context.contentResolver.query(
                uri,
                arrayOf(Phone.DISPLAY_NAME, Phone.NUMBER, Phone.TYPE, Phone.LABEL, Phone.NORMALIZED_NUMBER),
                selection,
                null,
                "${Phone.DISPLAY_NAME} COLLATE NOCASE ASC",
            )?.use { c ->
                while (c.moveToNext() && rows.size < limit) {
                    val name = c.getString(0).orEmpty()
                    val number = c.getString(1).orEmpty()
                    val normalized = c.getString(4) ?: number.filter { it.isDigit() || it == '+' }
                    if (number.isBlank() || !seen.add("$name|$normalized")) continue // same number twice
                    val label = Phone.getTypeLabel(context.resources, c.getInt(2), c.getString(3)).toString()
                    rows += ContactRow(name, label, number)
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Contact query failed", e)
        }
        return rows
    }
}
