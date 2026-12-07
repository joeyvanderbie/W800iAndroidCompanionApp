package w800companion;

import java.util.Hashtable;

/**
 * Translations. Texts are written in English in the code as {@code T.t("...")};
 * on a phone set to Dutch ({@code microedition.locale} starting with "nl")
 * the Dutch translation is returned. Any other language falls back to English.
 *
 * <p>A unit test (TranslationsTest) checks that every {@code T.t("...")}
 * text in the sources has a Dutch translation.</p>
 */
public final class T {

    private static Hashtable table = forLanguage(System.getProperty("microedition.locale"));

    private T() {
    }

    /** The text in the phone's language (English when there is no translation). */
    public static String t(String english) {
        if (table == null) {
            return english;
        }
        String s = (String) table.get(english);
        return s != null ? s : english;
    }

    /** For tests and diagnostics: switch language, e.g. "nl-NL" or "en-GB". */
    public static void setLocale(String locale) {
        table = forLanguage(locale);
    }

    /** True when a Dutch translation exists (used by the tests). */
    public static boolean hasDutch(String english) {
        return dutch().containsKey(english);
    }

    private static Hashtable forLanguage(String locale) {
        if (locale != null && locale.toLowerCase().startsWith("nl")) {
            return dutch();
        }
        return null;
    }

    private static Hashtable dutchTable;

    private static Hashtable dutch() {
        if (dutchTable != null) {
            return dutchTable;
        }
        String[] p = {
            // Connection
            "No phone chosen", "Geen telefoon gekozen",
            "Searching phone...", "Telefoon zoeken...",
            "Service not found. Is the app running on the phone?", "Dienst niet gevonden. Draait de app op de telefoon?",
            "Connecting...", "Verbinden...",
            "Disconnected", "Verbinding verbroken",
            "Bluetooth off?", "Bluetooth uit?",
            "Bluetooth not allowed", "Bluetooth niet toegestaan",
            "Error", "Fout",
            "Stopped", "Gestopt",
            "phone", "telefoon",
            "Connection closed by phone", "Verbinding gesloten door telefoon",
            "Starting...", "Starten...",
            "Connected", "Verbonden",
            "Offline", "Offline",
            "Connecting", "Verbinden",
            "Not connected to the phone", "Geen verbinding met de telefoon",
            // Phone picker
            "Choose phone", "Kies telefoon",
            "Select", "Kies",
            "Search", "Zoeken",
            "Cancel", "Annuleer",
            "Enter address", "Adres invoeren",
            "OK", "OK",
            "Back", "Terug",
            "Loading paired devices...", "Gekoppelde apparaten laden...",
            "Bluetooth error", "Bluetooth-fout",
            "No phone found. Make the phone visible (button in the Android app), then use Search - or use Enter address.",
            "Geen telefoon gevonden. Maak de telefoon zichtbaar (knop in de Android-app) en kies Zoeken - of kies Adres invoeren.",
            "12 hex digits, e.g. A1:B2:C3:D4:E5:F6", "12 hex-tekens, bijv. A1:B2:C3:D4:E5:F6",
            "Phone Bluetooth address", "Bluetooth-adres telefoon",
            "Searching...", "Zoeken...",
            "Search failed", "Zoeken mislukt",
            // Main list and messages
            "Missed calls", "Gemiste oproepen",
            "Test", "Test",
            "Call", "Oproep",
            "(no messages)", "(geen berichten)",
            "List error", "Lijstfout",
            "Open", "Open",
            "Hide", "Verberg",
            "New message", "Nieuw bericht",
            "About", "Over",
            "Reconnect", "Opnieuw verbinden",
            "Refresh list", "Lijst vernieuwen",
            "Exit", "Afsluiten",
            "Reply", "Beantw.",
            "Mark read", "Gelezen",
            "Dismiss", "Verwijder",
            "Close", "Sluiten",
            "Send", "Verstuur",
            "To", "Aan",
            // Calls
            "Answer", "Opnemen",
            "Reject", "Weigeren",
            "Silence", "Stil",
            "Hang up", "Ophangen",
            "Incoming call", "Inkomende oproep",
            "In call", "In gesprek",
            "Unknown number", "Onbekend nummer",
            "(audio on the Android phone)", "(geluid op de Android-telefoon)",
            // New message
            "WhatsApp chats", "WhatsApp-chats",
            "(none yet)", "(nog geen)",
            "(phone)", "(telefoon)",
            "Choose contact...", "Kies contact...",
            "Enter number...", "Nummer invoeren...",
            "SMS: favourites", "SMS: favorieten",
            "(no favourites - use Search)", "(geen favorieten - kies Zoeken)",
            "Search...", "Zoeken...",
            "Search contacts", "Contacten zoeken",
            "(searching...)", "(zoeken...)",
            "Contacts", "Contacten",
            "(no matches)", "(geen resultaten)",
            "(not connected)", "(geen verbinding)",
            "Phone number", "Telefoonnummer",
            // About
            "Version", "Versie",
            "for the Sony Ericsson W800i", "voor de Sony Ericsson W800i",
            "Made by", "Gemaakt door",
            "Developed with Claude Code (Anthropic).", "Ontwikkeld met Claude Code (Anthropic).",
            "What it does", "Wat het doet",
            "Shows calls, SMS and WhatsApp messages from your Android phone on this W800i, over Bluetooth. "
                + "No SIM card is needed in the W800i.",
            "Toont oproepen, sms- en WhatsApp-berichten van je Android-telefoon op deze W800i, via Bluetooth. "
                + "Er is geen simkaart nodig in de W800i.",
            "The \"W800 Companion\" app must run on the Android phone; both phones must be paired.",
            "De app \"W800 Companion\" moet op de Android-telefoon draaien; beide telefoons moeten gekoppeld zijn.",
            "Messages", "Berichten",
            "New messages pop up and vibrate, also when this app is hidden. Open a chat to read it; "
                + "Reply, Mark read or Dismiss from the menu. The middle key replies, the joystick scrolls.",
            "Nieuwe berichten verschijnen en trillen, ook als deze app verborgen is. Open een chat om hem te lezen; "
                + "Beantw., Gelezen of Verwijder via het menu. De middelste toets beantwoordt, de joystick scrolt.",
            "Menu > New message: write to a WhatsApp chat or send an SMS to any contact. "
                + "Chats marked (phone) are finished with one tap on the Android phone.",
            "Menu > Nieuw bericht: schrijf naar een WhatsApp-chat of stuur een sms naar elk contact. "
                + "Chats met (telefoon) rond je af met een tik op de Android-telefoon.",
            "Calls", "Oproepen",
            "Incoming calls ring here with name and number: Answer, Reject or Silence. "
                + "You talk on the Android phone or its headset.",
            "Inkomende oproepen gaan hier over met naam en nummer: Opnemen, Weigeren of Stil. "
                + "Je praat via de Android-telefoon of de headset daarvan.",
            "Tips", "Tips",
            "Use Hide to keep the app running in the background. Select an inbox header to fold it.",
            "Kies Verberg om de app op de achtergrond te laten draaien. Kies een kop in de lijst om die in te klappen.",
            "Connection", "Verbinding",
            "Connected to", "Verbonden met",
            "Phone", "Telefoon",
            "none chosen", "geen gekozen",
            "License", "Licentie",
            "Free software under the GNU GPL v3 or later.", "Vrije software onder de GNU GPL v3 of later.",
            "Source", "Broncode",
        };
        Hashtable t = new Hashtable(p.length);
        for (int i = 0; i + 1 < p.length; i += 2) {
            t.put(p[i], p[i + 1]);
        }
        dutchTable = t;
        return t;
    }
}
