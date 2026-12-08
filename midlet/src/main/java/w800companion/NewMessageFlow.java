package w800companion;

import java.util.Vector;

import javax.microedition.lcdui.Command;
import javax.microedition.lcdui.CommandListener;
import javax.microedition.lcdui.Displayable;
import javax.microedition.lcdui.Image;
import javax.microedition.lcdui.List;
import javax.microedition.lcdui.TextBox;
import javax.microedition.lcdui.TextField;

/**
 * "New message" screens:
 *
 * <pre>
 *   New message                    SMS: favourites            To Anna (SMS)
 *   ▾ Chats (WhatsApp, Signal)     Search...                  [T9 text]
 *     Anna                  ──▶    Anna de Vries (Mobile) ──▶
 *     Family                       Piet (Work)
 *   ▾ SMS
 *     Choose contact...
 *     Enter number...
 * </pre>
 *
 * Recent chats and favourite contacts are sent by the phone ahead of time
 * (CHATS, FAVS), so these screens open instantly; only a contact search
 * asks the phone (FIND, answered with FOUND), and its results replace the
 * favourites in the list.
 */
public final class NewMessageFlow implements CommandListener {

    /** What the flow needs from the MIDlet. */
    public interface Host {
        void showScreen(Displayable d);

        boolean sendLine(String[] fields);

        void closeFlow();

        Image icon(String name);
    }

    private static final String ROW_HEADER = "H";
    private static final String ROW_NONE = "-";
    private static final String ROW_CHOOSE_CONTACT = "C";
    private static final String ROW_ENTER_NUMBER = "N";
    private static final String ROW_SEARCH = "S";

    private final Host host;
    private Vector chats = new Vector();      // String[] {id, app, title, link: L|P}
    private Vector favourites = new Vector(); // String[] {name, label, number}

    private final Command cmdSelect = new Command(T.t("Select"), Command.OK, 1);
    private final Command cmdBack = new Command(T.t("Back"), Command.BACK, 1);
    private final Command cmdOk = new Command(T.t("OK"), Command.OK, 1);
    private final Command cmdSend = new Command(T.t("Send"), Command.OK, 1);
    private final Command cmdCancel = new Command(T.t("Cancel"), Command.BACK, 1);

    private List chooser;
    private Vector chooserRows; // String {kind} or String[] chat row

    private List contacts;
    private Vector contactRows; // String kind or String[] contact row
    private String searchToken = "";
    private int searchCounter;
    private String lastQuery = "";

    private TextBox searchBox;
    private TextBox numberBox;
    private TextBox composeBox;
    private Displayable composeReturn;
    private String[] composeTarget; // {"CHAT", id} or {"SMS", number}

    public NewMessageFlow(Host host) {
        this.host = host;
    }

    // ------------------------------------------------------------------
    // Data from the phone
    // ------------------------------------------------------------------

    public void setChats(String field) {
        chats = Codec.rows(field);
        if (chooser != null && host != null) {
            buildChooser(true); // refresh if it is the current screen
        }
    }

    public void setFavourites(String field) {
        favourites = Codec.rows(field);
    }

    /** Search results; ignored when they belong to an older search. */
    public void found(String token, String field) {
        if (contacts == null || !token.equals(searchToken)) {
            return;
        }
        // Only replace the list when the user is still looking at it.
        showContactList(T.t("Contacts") + ": \"" + lastQuery + "\"", Codec.rows(field), T.t("(no matches)"), contacts.isShown());
    }

    // ------------------------------------------------------------------
    // Screens
    // ------------------------------------------------------------------

    /** Opens the "New message" screen. */
    public void start() {
        buildChooser(false);
        host.showScreen(chooser);
    }

    private void buildChooser(boolean onlyIfShown) {
        if (onlyIfShown && (chooser == null || !chooser.isShown())) {
            return;
        }
        List list = new List(T.t("New message"), List.IMPLICIT);
        Vector rows = new Vector();
        list.append(T.t("Chats"), host.icon("open"));
        rows.addElement(ROW_HEADER);
        if (chats.isEmpty()) {
            list.append(T.t("(none yet)"), null);
            rows.addElement(ROW_NONE);
        }
        for (int i = 0; i < chats.size(); i++) {
            String[] c = (String[]) chats.elementAt(i);
            // "P": no direct link right now - the phone opens WhatsApp and the
            // user finishes with a tap there.
            list.append(col(c, 2) + ("P".equals(col(c, 3)) ? " " + T.t("(phone)") : ""),
                    host.icon("SIG".equals(col(c, 1)) ? "signal" : "wa"));
            rows.addElement(c);
        }
        list.append("SMS", host.icon("open"));
        rows.addElement(ROW_HEADER);
        list.append(T.t("Choose contact..."), host.icon("sms"));
        rows.addElement(ROW_CHOOSE_CONTACT);
        list.append(T.t("Enter number..."), host.icon("sms"));
        rows.addElement(ROW_ENTER_NUMBER);
        list.setSelectCommand(cmdSelect);
        list.addCommand(cmdBack);
        list.setCommandListener(this);
        if (rows.size() > 1) {
            list.setSelectedIndex(1, true);
        }
        boolean wasShown = chooser != null && chooser.isShown();
        chooser = list;
        chooserRows = rows;
        if (wasShown) {
            host.showScreen(chooser);
        }
    }

    private void showContacts() {
        lastQuery = "";
        searchToken = "";
        showContactList(T.t("SMS: favourites"), favourites, T.t("(no favourites - use Search)"), true);
    }

    /**
     * Builds a NEW contact list (first row always Search) and optionally
     * shows it. The existing List is never emptied and refilled: on the W800i
     * a List changed that way loses its focus and its soft keys stop working
     * (reported when search results replaced the favourites).
     */
    private void showContactList(String title, Vector rows, String emptyText, boolean show) {
        List list = new List(title, List.IMPLICIT);
        Vector listRows = new Vector();
        list.append(lastQuery.length() > 0 ? T.t("Search") + ": " + lastQuery : T.t("Search..."), host.icon("other"));
        listRows.addElement(ROW_SEARCH);
        if (rows.isEmpty()) {
            list.append(emptyText, null);
            listRows.addElement(ROW_NONE);
        }
        for (int i = 0; i < rows.size(); i++) {
            String[] r = (String[]) rows.elementAt(i);
            String label = col(r, 1);
            list.append(col(r, 0) + (label.length() > 0 ? " (" + label + ")" : ""), host.icon("sms"));
            listRows.addElement(r);
        }
        list.setSelectCommand(cmdSelect);
        list.addCommand(cmdBack);
        list.setCommandListener(this);
        if (list.size() > 1 && listRows.elementAt(1) != ROW_NONE) {
            list.setSelectedIndex(1, true);
        }
        contacts = list;
        contactRows = listRows;
        if (show) {
            host.showScreen(list);
        }
    }

    private void showSearchBox() {
        searchBox = new TextBox(T.t("Search contacts"), lastQuery, 30, TextField.ANY);
        searchBox.addCommand(cmdOk);
        searchBox.addCommand(cmdBack);
        searchBox.setCommandListener(this);
        host.showScreen(searchBox);
    }

    private void runSearch(String query) {
        lastQuery = query.trim();
        if (lastQuery.length() == 0) {
            showContactList(T.t("SMS: favourites"), favourites, T.t("(no favourites - use Search)"), true);
            return;
        }
        searchToken = String.valueOf(++searchCounter);
        if (host.sendLine(new String[] {"FIND", searchToken, lastQuery})) {
            showContactList(T.t("Searching..."), new Vector(), T.t("(searching...)"), true);
        } else {
            showContactList(T.t("Contacts"), new Vector(), T.t("(not connected)"), true);
        }
    }

    private void showNumberBox() {
        numberBox = new TextBox(T.t("Phone number"), "", 20, TextField.PHONENUMBER);
        numberBox.addCommand(cmdOk);
        numberBox.addCommand(cmdBack);
        numberBox.setCommandListener(this);
        host.showScreen(numberBox);
    }

    private void compose(String kind, String target, String toLabel, String via, Displayable returnTo) {
        composeTarget = new String[] {kind, target};
        composeReturn = returnTo;
        String t = toLabel.length() > 18 ? toLabel.substring(0, 18) : toLabel;
        composeBox = new TextBox(T.t("To") + " " + t + " (" + via + ")", "", 500, TextField.ANY);
        composeBox.addCommand(cmdSend);
        composeBox.addCommand(cmdCancel);
        composeBox.setCommandListener(this);
        host.showScreen(composeBox);
    }

    // ------------------------------------------------------------------
    // Commands
    // ------------------------------------------------------------------

    public void commandAction(Command c, Displayable d) {
        if (d == chooser) {
            if (c == cmdBack) {
                host.closeFlow();
            } else {
                Object row = selected(chooser, chooserRows);
                if (row instanceof String[]) {
                    String[] chat = (String[]) row;
                    compose("CHAT", col(chat, 0), col(chat, 2), "SIG".equals(col(chat, 1)) ? "Signal" : "WhatsApp", chooser);
                } else if (ROW_CHOOSE_CONTACT.equals(row)) {
                    showContacts();
                } else if (ROW_ENTER_NUMBER.equals(row)) {
                    showNumberBox();
                }
            }
        } else if (d == contacts) {
            if (c == cmdBack) {
                host.showScreen(chooser);
            } else {
                Object row = selected(contacts, contactRows);
                if (ROW_SEARCH.equals(row)) {
                    showSearchBox();
                } else if (row instanceof String[]) {
                    String[] contact = (String[]) row;
                    compose("SMS", col(contact, 2), col(contact, 0), "SMS", contacts);
                }
            }
        } else if (d == searchBox) {
            if (c == cmdOk) {
                runSearch(searchBox.getString());
            } else {
                host.showScreen(contacts);
            }
        } else if (d == numberBox) {
            if (c == cmdOk && numberBox.getString().trim().length() > 0) {
                String number = numberBox.getString().trim();
                compose("SMS", number, number, "SMS", chooser);
            } else if (c == cmdBack) {
                host.showScreen(chooser);
            }
        } else if (d == composeBox) {
            if (c == cmdSend) {
                String text = composeBox.getString();
                if (text.length() > 0
                        && host.sendLine(new String[] {"SEND", composeTarget[0], composeTarget[1], text})) {
                    host.closeFlow(); // the phone answers with a short STATUS
                }
            } else {
                host.showScreen(composeReturn != null ? composeReturn : chooser);
            }
        }
    }

    private static Object selected(List list, Vector rows) {
        int i = list.getSelectedIndex();
        return i >= 0 && i < rows.size() ? rows.elementAt(i) : null;
    }

    private static String col(String[] row, int i) {
        return i < row.length ? row[i] : "";
    }
}
