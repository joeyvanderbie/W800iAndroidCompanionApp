package io.github.w800companion.contacts

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.telephony.PhoneNumberUtils
import android.telephony.TelephonyManager
import java.util.Locale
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

    /**
     * WhatsApp number (digits with country code, no "+") of the contact
     * whose name is exactly [name], or null. Prefers the WhatsApp entry
     * WhatsApp adds to the contacts; falls back to the contact's phone number.
     */
    fun whatsAppNumber(context: Context, name: String): String? {
        if (context.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            return null
        }
        try {
            context.contentResolver.query(
                ContactsContract.Data.CONTENT_URI,
                arrayOf(ContactsContract.Data.DATA1),
                "${ContactsContract.Data.MIMETYPE} = ? AND ${ContactsContract.Data.DISPLAY_NAME} = ?",
                arrayOf("vnd.android.cursor.item/vnd.com.whatsapp.profile", name),
                null,
            )?.use { c ->
                if (c.moveToFirst()) {
                    // e.g. "31612345678@s.whatsapp.net"
                    val jid = c.getString(0).orEmpty().substringBefore('@').filter { it.isDigit() }
                    if (jid.length >= 8) return jid
                }
            }
            val uri = Uri.withAppendedPath(Phone.CONTENT_FILTER_URI, Uri.encode(name))
            context.contentResolver.query(uri, arrayOf(Phone.DISPLAY_NAME, Phone.NUMBER), null, null, null)?.use { c ->
                while (c.moveToNext()) {
                    if (c.getString(0).equals(name, ignoreCase = true)) {
                        return internationalDigits(context, c.getString(1).orEmpty())
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "WhatsApp number lookup failed", e)
        }
        return null
    }

    /** "06 1234 5678" -> "31612345678", using the phone's country for local numbers. */
    private fun internationalDigits(context: Context, number: String): String? {
        val tm = context.getSystemService(TelephonyManager::class.java)
        val country = (tm?.networkCountryIso?.takeIf { it.isNotEmpty() } ?: tm?.simCountryIso?.takeIf { it.isNotEmpty() }
            ?: Locale.getDefault().country).uppercase(Locale.ROOT)
        val e164 = PhoneNumberUtils.formatNumberToE164(number, country) ?: return null
        return e164.removePrefix("+").takeIf { it.length >= 8 }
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
