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
 *   ▾ WhatsApp - recent chats      Search...                  [T9 text]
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
    private Vector chats = new Vector();      // String[] {id, app, title}
    private Vector favourites = new Vector(); // String[] {name, label, number}

    private final Command cmdSelect = new Command("Select", Command.OK, 1);
    private final Command cmdBack = new Command("Back", Command.BACK, 1);
    private final Command cmdOk = new Command("OK", Command.OK, 1);
    private final Command cmdSend = new Command("Send", Command.OK, 1);
    private final Command cmdCancel = new Command("Cancel", Command.BACK, 1);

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
        fillContacts("Contacts: \"" + lastQuery + "\"", Codec.rows(field), "(no matches)");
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
        List list = new List("New message", List.IMPLICIT);
        Vector rows = new Vector();
        list.append("WhatsApp - recent chats", host.icon("open"));
        rows.addElement(ROW_HEADER);
        if (chats.isEmpty()) {
            list.append("(none yet)", null);
            rows.addElement(ROW_NONE);
        }
        for (int i = 0; i < chats.size(); i++) {
            String[] c = (String[]) chats.elementAt(i);
            list.append(col(c, 2), host.icon("wa"));
            rows.addElement(c);
        }
        list.append("SMS", host.icon("open"));
        rows.addElement(ROW_HEADER);
        list.append("Choose contact...", host.icon("sms"));
        rows.addElement(ROW_CHOOSE_CONTACT);
        list.append("Enter number...", host.icon("sms"));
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
        contacts = new List("SMS: favourites", List.IMPLICIT);
        contacts.setSelectCommand(cmdSelect);
        contacts.addCommand(cmdBack);
        contacts.setCommandListener(this);
        lastQuery = "";
        searchToken = "";
        fillContacts("SMS: favourites", favourites, "(no favourites - use Search)");
        host.showScreen(contacts);
    }

    /** Replaces the rows of the contact list (first row is always Search). */
    private void fillContacts(String title, Vector rows, String emptyText) {
        contacts.deleteAll();
        contactRows = new Vector();
        contacts.setTitle(title);
        contacts.append(lastQuery.length() > 0 ? "Search: " + lastQuery : "Search...", host.icon("other"));
        contactRows.addElement(ROW_SEARCH);
        if (rows.isEmpty()) {
            contacts.append(emptyText, null);
            contactRows.addElement(ROW_NONE);
        }
        for (int i = 0; i < rows.size(); i++) {
            String[] r = (String[]) rows.elementAt(i);
            String label = col(r, 1);
            contacts.append(col(r, 0) + (label.length() > 0 ? " (" + label + ")" : ""), host.icon("sms"));
            contactRows.addElement(r);
        }
        if (contacts.size() > 1) {
            contacts.setSelectedIndex(1, true);
        }
    }

    private void showSearchBox() {
        searchBox = new TextBox("Search contacts", lastQuery, 30, TextField.ANY);
        searchBox.addCommand(cmdOk);
        searchBox.addCommand(cmdBack);
        searchBox.setCommandListener(this);
        host.showScreen(searchBox);
    }

    private void runSearch(String query) {
        lastQuery = query.trim();
        if (lastQuery.length() == 0) {
            fillContacts("SMS: favourites", favourites, "(no favourites - use Search)");
            host.showScreen(contacts);
            return;
        }
        searchToken = String.valueOf(++searchCounter);
        fillContacts("Searching...", new Vector(), "(searching...)");
        host.showScreen(contacts);
        if (!host.sendLine(new String[] {"FIND", searchToken, lastQuery})) {
            fillContacts("Contacts", new Vector(), "(not connected)");
        }
    }

    private void showNumberBox() {
        numberBox = new TextBox("Phone number", "", 20, TextField.PHONENUMBER);
        numberBox.addCommand(cmdOk);
        numberBox.addCommand(cmdBack);
        numberBox.setCommandListener(this);
        host.showScreen(numberBox);
    }

    private void compose(String kind, String target, String toLabel, Displayable returnTo) {
        composeTarget = new String[] {kind, target};
        composeReturn = returnTo;
        String t = toLabel.length() > 18 ? toLabel.substring(0, 18) : toLabel;
        composeBox = new TextBox("To " + t + ("SMS".equals(kind) ? " (SMS)" : " (WhatsApp)"), "", 500, TextField.ANY);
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
                    compose("CHAT", col(chat, 0), col(chat, 2), chooser);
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
                    compose("SMS", col(contact, 2), col(contact, 0), contacts);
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
                compose("SMS", number, number, chooser);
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
