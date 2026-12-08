package w800companion;

import java.util.Timer;
import java.util.TimerTask;
import java.util.Vector;

import javax.microedition.lcdui.Alert;
import javax.microedition.lcdui.AlertType;
import javax.microedition.lcdui.Command;
import javax.microedition.lcdui.CommandListener;
import javax.microedition.lcdui.Display;
import javax.microedition.lcdui.Displayable;
import javax.microedition.lcdui.Form;
import javax.microedition.lcdui.Image;
import javax.microedition.lcdui.List;
import javax.microedition.lcdui.StringItem;
import javax.microedition.lcdui.TextBox;
import javax.microedition.lcdui.TextField;
import javax.microedition.lcdui.Ticker;
import javax.microedition.midlet.MIDlet;

/**
 * W800 Companion: shows calls, SMS and WhatsApp notifications from an
 * Android phone on a Sony Ericsson W800i (or any MIDP 2.0 + JSR-82 phone).
 *
 * <p>Screens (all high-level LCDUI so the phone's own look and T9 input are
 * used):</p>
 * <ul>
 *   <li>main list - newest notification first, connection state in the title</li>
 *   <li>detail form - full text, Reply / Mark read / Dismiss</li>
 *   <li>reply text box</li>
 *   <li>call screen - Answer / Reject / Silence, or Hang up during a call</li>
 * </ul>
 *
 * <p>All network callbacks arrive on background threads and are moved to the
 * UI thread with {@link Display#callSerially(Runnable)}.</p>
 */
public final class CompanionMidlet extends MIDlet
        implements CommandListener, Link.Listener, DevicePicker.Callback, NewMessageFlow.Host {

    private static final int MAX_NOTIFS = 30;

    private final Settings settings = new Settings();
    private final Vector notifs = new Vector(); // of Notif, newest first

    private Display display;
    /**
     * The screen we last asked for. Display.getCurrent() cannot be used for
     * this: setCurrent() is asynchronous, so right after it getCurrent() may
     * still return the old screen (seen in testing when a pop-up arrived just
     * after the call screen closed). null = hidden / running in background.
     */
    private Displayable shown;
    /** Last real screen (never null): shown again when the app returns from the background. */
    private Displayable lastScreen;
    private long lastScreenChange;
    private final Timer timer = new Timer();

    /** An Alert set right after another screen switch can get lost (seen in testing); delay it. */
    private static final long SETTLE_MS = 700;
    private Link link;
    private boolean started;

    private int linkState = Link.OFFLINE;
    private String linkDetail = T.t("Starting...");

    private List mainList;
    private final Inbox inbox = new Inbox();
    /** Rows currently in mainList (Vector of Inbox.Row), same order as the list items. */
    private Vector rows = new Vector();
    /** Key of the selected row, so the selection survives rebuilding the list. */
    private String selectedKey;
    private Image iconWhatsApp;
    private Image iconSms;
    private Image iconSignal;
    private Image iconCall;
    private Image iconOther;
    private Image iconOpen;
    private Image iconFolded;
    private ChatView detailForm;
    private Notif detailNotif;
    private TextBox replyBox;
    private Notif replyTarget;
    /** Screen to go back to when a reply is cancelled (detail or new-message pop-up). */
    private Displayable replyReturn;

    /** "New message" pop-up with Reply / Open / Close. */
    private ChatView popup;
    private Notif popupNotif;
    /** The pop-up brought the app to the front: hide it again when the user is done. */
    private boolean popupWoke;

    private Form callForm;
    private Displayable beforeCall;
    private volatile boolean ringing;
    private volatile boolean silenced;
    private volatile int ringGeneration;
    /** The call screen woke the app from the background: hide it again afterwards. */
    private boolean hideAfterCall;

    // Main list
    private final Command cmdOpen = new Command(T.t("Open"), Command.OK, 1);
    private final Command cmdHide = new Command(T.t("Hide"), Command.BACK, 1);
    private final Command cmdNew = new Command(T.t("New message"), Command.SCREEN, 1);
    private final Command cmdAbout = new Command(T.t("About"), Command.SCREEN, 5);
    private Displayable aboutView;

    private final NewMessageFlow newMessage = new NewMessageFlow(this);
    private final Command cmdReconnect = new Command(T.t("Reconnect"), Command.SCREEN, 2);
    private final Command cmdSync = new Command(T.t("Refresh list"), Command.SCREEN, 3);
    private final Command cmdChoose = new Command(T.t("Choose phone"), Command.SCREEN, 4);
    private final Command cmdExit = new Command(T.t("Exit"), Command.EXIT, 5);
    // Detail
    private final Command cmdReply = new Command(T.t("Reply"), Command.OK, 1);
    private final Command cmdBack = new Command(T.t("Back"), Command.BACK, 1);
    private final Command cmdRead = new Command(T.t("Mark read"), Command.SCREEN, 2);
    private final Command cmdDismiss = new Command(T.t("Dismiss"), Command.SCREEN, 3);
    // New-message pop-up
    private final Command cmdPopupReply = new Command(T.t("Reply"), Command.OK, 1);
    private final Command cmdPopupClose = new Command(T.t("Close"), Command.BACK, 1);
    private final Command cmdPopupOpen = new Command(T.t("Open"), Command.SCREEN, 2);
    // Reply
    private final Command cmdSend = new Command(T.t("Send"), Command.OK, 1);
    private final Command cmdCancel = new Command(T.t("Cancel"), Command.BACK, 1);
    // Call
    private final Command cmdAnswer = new Command(T.t("Answer"), Command.OK, 1);
    private final Command cmdReject = new Command(T.t("Reject"), Command.BACK, 1);
    private final Command cmdSilence = new Command(T.t("Silence"), Command.SCREEN, 2);
    private final Command cmdHangUp = new Command(T.t("Hang up"), Command.OK, 1);

    // ------------------------------------------------------------------
    // MIDlet lifecycle
    // ------------------------------------------------------------------

    protected void startApp() {
        if (started) {
            // Back from the background (after "Hide", or after the phone paused
            // us). "Hide" set the current screen to null, so the phone has
            // nothing to show by itself: put the last screen back.
            back(lastScreen);
            return;
        }
        started = true;
        display = Display.getDisplay(this);
        settings.load();

        iconWhatsApp = loadImage("/wa.png");
        iconSms = loadImage("/sms.png");
        iconSignal = loadImage("/signal.png");
        iconCall = loadImage("/call.png");
        iconOther = loadImage("/other.png");
        iconOpen = loadImage("/open.png");
        iconFolded = loadImage("/folded.png");

        mainList = buildMainList();

        link = new Link(this, settings);
        if (settings.address == null) {
            showPicker();
        } else {
            showMain();
            link.start();
        }
    }

    protected void pauseApp() {
        // Keep running: the Bluetooth link stays up while minimised.
    }

    protected void destroyApp(boolean unconditional) {
        ringing = false;
        timer.cancel();
        if (link != null) {
            link.stop();
        }
    }

    // ------------------------------------------------------------------
    // Callbacks from the link (background threads)
    // ------------------------------------------------------------------

    public void linkStateChanged(final int state, final String detail) {
        display.callSerially(new Runnable() {
            public void run() {
                linkState = state;
                linkDetail = detail;
                if (state != Link.CONNECTED && ringing) {
                    // Lost the phone while ringing: stop buzzing.
                    endCallScreen();
                }
                refreshMain();
            }
        });
    }

    public void lineReceived(final String[] f) {
        if (!isVisible()) {
            // The W800i does not run callSerially() for a MIDlet in the
            // background: messages would wait until the app is opened again.
            // Handle them right here on the Bluetooth thread instead.
            handleLineSafely(f);
            return;
        }
        display.callSerially(new Runnable() {
            public void run() {
                handleLineSafely(f);
            }
        });
    }

    /**
     * Not synchronized on purpose: on the Bluetooth thread this may show a
     * screen, which can wait for the UI thread; holding a lock the UI thread
     * also needs would then deadlock.
     */
    private void handleLineSafely(String[] f) {
        try {
            handleLine(f);
        } catch (Throwable t) {
            // Never let one bad message stop the Bluetooth thread.
        }
    }

    /** True when this app is on the phone's screen (not hidden or in the background). */
    private boolean isVisible() {
        Displayable cur = display.getCurrent();
        return cur != null && cur.isShown();
    }

    private void handleLine(String[] f) {
        String type = f[0];
        if ("HELLO".equals(type)) {
            String phone = Codec.field(f, 2);
            if (phone.length() > 0 && !phone.equals(settings.name)) {
                settings.name = phone;
                settings.save();
            }
        } else if ("CLEAR".equals(type)) {
            notifs.removeAllElements();
            refreshMain();
            if (shown == detailForm) {
                showMain();
            } else if (shown == popup) {
                finishPopup();
            }
        } else if ("NOTIF".equals(type)) {
            Notif n = new Notif();
            n.id = Codec.field(f, 1);
            n.app = Codec.field(f, 2);
            n.title = Codec.field(f, 3);
            n.text = Codec.field(f, 4);
            n.flags = Codec.field(f, 5);
            n.time = Codec.field(f, 6);
            n.count = parseCount(Codec.field(f, 7));
            n.chat = Codec.field(f, 8);
            n.date = Codec.field(f, 9);
            onNotif(n);
        } else if ("REMOVE".equals(type)) {
            onRemove(Codec.field(f, 1));
        } else if ("CALL".equals(type)) {
            onCall(Codec.field(f, 1), Codec.field(f, 2), Codec.field(f, 3));
        } else if ("FAVS".equals(type)) {
            newMessage.setFavourites(Codec.field(f, 1));
        } else if ("CHATS".equals(type)) {
            newMessage.setChats(Codec.field(f, 1));
        } else if ("FOUND".equals(type)) {
            newMessage.found(Codec.field(f, 1), Codec.field(f, 2));
        } else if ("STATUS".equals(type)) {
            info(Codec.field(f, 1));
        }
        // PONG and unknown types are ignored.
    }

    // ------------------------------------------------------------------
    // Notifications
    // ------------------------------------------------------------------

    private void onNotif(Notif n) {
        int old = indexOf(n.id);
        boolean sameAsBefore = false;
        if (old >= 0) {
            Notif previous = (Notif) notifs.elementAt(old);
            // Safety net: the same content again is never a new message.
            sameAsBefore = previous.text.equals(n.text) && previous.chat.equals(n.chat);
            notifs.removeElementAt(old);
        }
        notifs.insertElementAt(n, 0);
        while (notifs.size() > MAX_NOTIFS) {
            notifs.removeElementAt(notifs.size() - 1);
        }
        refreshMain();
        if (detailNotif != null && detailNotif.id.equals(n.id) && shown == detailForm) {
            showDetail(n);
        }
        if (n.isNew() && !sameAsBefore) {
            announce(n);
        }
    }

    private void onRemove(String id) {
        int i = indexOf(id);
        if (i >= 0) {
            notifs.removeElementAt(i);
            refreshMain();
        }
        if (detailNotif != null && detailNotif.id.equals(id) && shown == detailForm) {
            showMain();
        }
        if (popupNotif != null && popupNotif.id.equals(id) && shown == popup) {
            finishPopup(); // read or dismissed on the Android phone
        }
    }

    private int indexOf(String id) {
        for (int i = 0; i < notifs.size(); i++) {
            if (((Notif) notifs.elementAt(i)).id.equals(id)) {
                return i;
            }
        }
        return -1;
    }

    /** Vibrate + beep; pop up a short alert when the main list is showing. */
    /**
     * A new message arrived: show the "new message" pop-up (Reply / Open /
     * Close), beep and vibrate - also when the app is hidden, in which case
     * showing the pop-up brings the app to the front.
     */
    private void announce(Notif n) {
        boolean visible = isVisible();
        if (visible && shown != mainList && shown != popup) {
            // Reading a message or typing a reply: don't interrupt, just signal.
            AlertType.INFO.playSound(display);
            display.vibrate(300);
            return;
        }
        if (!visible) {
            popupWoke = true;
            rememberSelection();
            mainList = buildMainList(); // up to date for when the pop-up closes
        } else if (shown != popup) {
            popupWoke = false;
        }
        showPopup(n);
        AlertType.INFO.playSound(display);
        display.vibrate(300);
    }

    private void showPopup(Notif n) {
        popupNotif = n;
        // The newest messages only; "Open" shows the whole chat.
        popup = new ChatView(n.title, n.appName() + "  " + n.dateLine(), ChatLines.last(ChatLines.of(n), 3));
        if (n.canReply()) {
            popup.addCommand(cmdPopupReply);
            popup.setFireCommand(cmdPopupReply);
        } else {
            popup.setFireCommand(cmdPopupOpen);
        }
        // Same options as the message screen (Reply, Back/Close, Mark read,
        // Dismiss), plus Open to see the whole chat.
        popup.addCommand(cmdPopupClose);
        if (n.canMarkRead()) {
            popup.addCommand(cmdRead);
        }
        popup.addCommand(cmdDismiss);
        popup.addCommand(cmdPopupOpen);
        popup.setCommandListener(this);
        show(popup);
    }

    /** Leaves the pop-up / reply flow: back to the background if the message woke us. */
    private void finishPopup() {
        boolean hide = popupWoke;
        popupWoke = false;
        popup = null;
        popupNotif = null;
        if (hide) {
            show(null);
        } else {
            showMain();
        }
    }

    private void popupCommand(Command c) {
        Notif n = popupNotif;
        if (c == cmdPopupClose || n == null) {
            finishPopup();
        } else if (c == cmdPopupReply) {
            showReply(n);
        } else if (c == cmdRead) {
            if (send(new String[] {"READ", n.id})) {
                finishPopup(); // back to the list, or to the background if the message woke us
            }
        } else if (c == cmdDismiss) {
            if (send(new String[] {"DISMISS", n.id})) {
                finishPopup();
            }
        } else if (c == cmdPopupOpen) {
            popupWoke = false;
            popup = null;
            showDetail(n);
        }
    }

    /**
     * Brings the main list up to date.
     *
     * <p>The list is never changed while it is not on screen: on the W800i a
     * List that was emptied and refilled behind another screen (an alert, a
     * message, or with the app hidden) came back as one blank row. Instead,
     * a completely new List is built whenever the main screen is shown.</p>
     */
    private void refreshMain() {
        // Only when visible: showing a screen from the background would bring
        // the app to the front for every small update.
        if (shown == mainList && isVisible()) {
            showMain();
        }
    }

    /** Builds a fresh main list and shows it. */
    private void showMain() {
        rememberSelection();
        mainList = buildMainList();
        show(mainList);
    }

    /** Shows [d], or a freshly built main list when [d] is the main list (or nothing). */
    private void back(Displayable d) {
        if (d == null || d == mainList) {
            showMain();
        } else {
            show(d);
        }
    }

    private void rememberSelection() {
        if (mainList == null) {
            return;
        }
        int sel = mainList.getSelectedIndex();
        if (sel >= 0 && sel < rows.size()) {
            selectedKey = ((Inbox.Row) rows.elementAt(sel)).key();
        }
    }

    private List buildMainList() {
        List list = new List(mainTitle(), List.IMPLICIT);
        if (linkState != Link.CONNECTED) {
            list.setTicker(new Ticker(linkDetail));
        }
        list.setSelectCommand(cmdOpen);
        list.addCommand(cmdHide);
        list.addCommand(cmdReconnect);
        list.addCommand(cmdNew);
        list.addCommand(cmdSync);
        list.addCommand(cmdAbout);
        list.addCommand(cmdChoose);
        list.addCommand(cmdExit);
        list.setCommandListener(this);
        try {
            rows = inbox.rows(notifs);
            int newSel = 0;
            for (int i = 0; i < rows.size(); i++) {
                Inbox.Row row = (Inbox.Row) rows.elementAt(i);
                Image icon = row.header ? (row.folded ? iconFolded : iconOpen) : iconFor(row.section);
                list.append(row.label, icon);
                if (row.key().equals(selectedKey)) {
                    newSel = i;
                }
            }
            if (rows.isEmpty()) {
                list.append(T.t("(no messages)"), null);
            }
            list.setSelectedIndex(newSel, true);
        } catch (Throwable t) {
            // Show something usable plus the error, so it can be reported.
            list.deleteAll();
            rows = new Vector();
            for (int i = 0; i < notifs.size(); i++) {
                Notif n = (Notif) notifs.elementAt(i);
                rows.addElement(new Inbox.Row(false, n.app, n, Inbox.chatLabel(n), false));
                list.append(Inbox.chatLabel(n), null);
            }
            list.setTicker(new Ticker(T.t("List error") + ": " + t));
        }
        return list;
    }

    private String mainTitle() {
        if (linkState == Link.CONNECTED) {
            int unread = Inbox.unread(notifs);
            return unread == 0 ? T.t("Connected") : T.t("Connected") + " (" + unread + ")";
        }
        return linkState == Link.OFFLINE ? T.t("Offline") : T.t("Connecting");
    }

    private Image iconFor(String section) {
        if ("WA".equals(section) || "WAB".equals(section)) {
            return iconWhatsApp;
        }
        if ("SIG".equals(section)) {
            return iconSignal;
        }
        if ("SMS".equals(section)) {
            return iconSms;
        }
        if (Inbox.CALLS.equals(section)) {
            return iconCall;
        }
        return iconOther;
    }

    private static Image loadImage(String path) {
        try {
            return Image.createImage(path);
        } catch (Exception e) {
            return null; // the list simply shows no icon
        }
    }

    private static int parseCount(String s) {
        if (s.length() == 0) {
            return 1; // older Android app without the count field
        }
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return 1;
        }
    }

    private void showDetail(Notif n) {
        detailNotif = n;
        detailForm = new ChatView(n.title, n.dateLine(), ChatLines.of(n));
        if (n.canReply()) {
            detailForm.addCommand(cmdReply);
            detailForm.setFireCommand(cmdReply);
        }
        detailForm.addCommand(cmdBack);
        if (n.canMarkRead()) {
            detailForm.addCommand(cmdRead);
        }
        detailForm.addCommand(cmdDismiss);
        detailForm.setCommandListener(this);
        show(detailForm);
    }

    private void showReply(Notif n) {
        replyTarget = n;
        replyReturn = shown;
        String t = n.title.length() > 20 ? n.title.substring(0, 20) : n.title;
        replyBox = new TextBox(T.t("To") + " " + t, "", 500, TextField.ANY);
        replyBox.addCommand(cmdSend);
        replyBox.addCommand(cmdCancel);
        replyBox.setCommandListener(this);
        show(replyBox);
    }

    // ------------------------------------------------------------------
    // Calls
    // ------------------------------------------------------------------

    private void onCall(String state, String number, String name) {
        if ("RINGING".equals(state)) {
            showCallScreen(true, number, name);
            if (!ringing) {
                startRinging();
            }
        } else if ("ACTIVE".equals(state)) {
            ringing = false;
            if (!isVisible() && shown != callForm) {
                return; // an outgoing call made on the Android phone: don't wake the W800i
            }
            showCallScreen(false, number, name);
        } else {
            endCallScreen();
        }
    }

    private void showCallScreen(boolean incoming, String number, String name) {
        Displayable cur = shown;
        if (cur != callForm || callForm == null) {
            beforeCall = (cur == null || cur instanceof Alert) ? mainList : cur;
            hideAfterCall = !isVisible();
        }
        callForm = new Form(incoming ? T.t("Incoming call") : T.t("In call"));
        String who = name.length() > 0 ? name : (number.length() > 0 ? number : T.t("Unknown number"));
        callForm.append(new StringItem(null, who));
        if (name.length() > 0 && number.length() > 0) {
            callForm.append(new StringItem(null, "\n" + number));
        }
        if (incoming) {
            callForm.addCommand(cmdAnswer);
            callForm.addCommand(cmdReject);
            callForm.addCommand(cmdSilence);
        } else {
            callForm.append(new StringItem(null, "\n" + T.t("(audio on the Android phone)")));
            callForm.addCommand(cmdHangUp);
            callForm.addCommand(cmdBack);
        }
        callForm.setCommandListener(this);
        show(callForm);
    }

    private void endCallScreen() {
        ringing = false;
        display.vibrate(0);
        if (callForm != null && shown == callForm) {
            if (hideAfterCall) {
                show(null); // back to where the user was: app in the background
            } else {
                back(beforeCall);
            }
        }
        hideAfterCall = false;
        callForm = null;
    }

    private void startRinging() {
        ringing = true;
        silenced = false;
        final int generation = ++ringGeneration; // an older buzzer thread must stop
        new Thread() {
            public void run() {
                while (ringing && generation == ringGeneration) {
                    if (!silenced) {
                        display.vibrate(800);
                        display.flashBacklight(800);
                        AlertType.ALARM.playSound(display);
                    }
                    try {
                        Thread.sleep(2000);
                    } catch (InterruptedException e) {
                        return;
                    }
                }
            }
        }.start();
    }

    // ------------------------------------------------------------------
    // Device picker
    // ------------------------------------------------------------------

    public void devicePicked(String address, String name) {
        if (address != null) {
            settings.address = address;
            settings.name = name;
            settings.serviceUrl = null;
            settings.save();
            notifs.removeAllElements();
            refreshMain();
            link.start();
            link.reconnect(true);
        }
        showMain();
    }

    // ------------------------------------------------------------------
    // Commands
    // ------------------------------------------------------------------

    public void commandAction(Command c, Displayable d) {
        // Main-list commands exist only on main lists, so recognise them by
        // the command itself: the list is rebuilt now and then, and a command
        // from a slightly older copy of the list must still work (reported:
        // "About" did nothing on the W800i).
        if (isMainCommand(c)) {
            if (c == cmdOpen && d != mainList) {
                showMain(); // the rows of an older list may have changed
            } else {
                mainCommand(c);
            }
            return;
        }
        if (d == mainList) {
            mainCommand(c);
        } else if (d == detailForm) {
            detailCommand(c);
        } else if (d == replyBox) {
            replyCommand(c);
        } else if (d == popup) {
            popupCommand(c);
        } else if (d == callForm) {
            callCommand(c);
        } else if (d == aboutView) {
            aboutView = null;
            showMain();
        } else {
            // A screen we no longer track (should not happen): never leave the
            // user stuck on it.
            popup = null;
            popupWoke = false;
            showMain();
        }
    }

    private boolean isMainCommand(Command c) {
        return c == cmdOpen || c == cmdHide || c == cmdNew || c == cmdAbout || c == cmdReconnect
                || c == cmdSync || c == cmdChoose || c == cmdExit;
    }

    private void mainCommand(Command c) {
        if (c == cmdOpen) {
            int i = mainList.getSelectedIndex();
            if (i >= 0 && i < rows.size()) {
                Inbox.Row row = (Inbox.Row) rows.elementAt(i);
                if (row.header) {
                    inbox.toggle(row.section); // fold / unfold this inbox
                    refreshMain();
                } else {
                    showDetail(row.notif);
                }
            }
        } else if (c == cmdHide) {
            show(null); // Sony Ericsson: run in background
        } else if (c == cmdReconnect) {
            link.start();
            link.reconnect(false);
        } else if (c == cmdNew) {
            newMessage.start();
        } else if (c == cmdAbout) {
            showAbout();
        } else if (c == cmdSync) {
            send(new String[] {"SYNC"});
        } else if (c == cmdChoose) {
            showPicker();
        } else if (c == cmdExit) {
            destroyApp(true);
            notifyDestroyed();
        }
    }

    private void detailCommand(Command c) {
        Notif n = detailNotif;
        if (c == cmdBack || n == null) {
            showMain();
        } else if (c == cmdReply) {
            showReply(n);
        } else if (c == cmdRead) {
            if (send(new String[] {"READ", n.id})) {
                showMain();
            }
        } else if (c == cmdDismiss) {
            if (send(new String[] {"DISMISS", n.id})) {
                showMain();
            }
        }
    }

    private void replyCommand(Command c) {
        if (c == cmdCancel) {
            back(replyReturn);
        } else if (c == cmdSend && replyTarget != null) {
            String text = replyBox.getString();
            if (text.length() > 0 && send(new String[] {"REPLY", replyTarget.id, text})) {
                if (replyReturn != null && replyReturn == popup) {
                    finishPopup();
                } else {
                    showMain();
                }
            }
        }
    }

    private void callCommand(Command c) {
        if (c == cmdAnswer) {
            ringing = false;
            send(new String[] {"ANSWER"});
        } else if (c == cmdReject || c == cmdHangUp) {
            ringing = false;
            send(new String[] {"REJECT"});
        } else if (c == cmdSilence) {
            silenced = true;
            display.vibrate(0);
            send(new String[] {"SILENCE"});
        } else if (c == cmdBack) {
            back(beforeCall);
        }
    }

    /** Sends a message, or shows "Not connected" and returns false. */
    private boolean send(String[] fields) {
        if (link.send(fields)) {
            return true;
        }
        info(T.t("Not connected to the phone"));
        return false;
    }

    // ------------------------------------------------------------------
    // About
    // ------------------------------------------------------------------

    /** Heading/text pairs of the About screen (English; translated through T). */
    private String[] aboutTexts() {
        String version = getAppProperty("MIDlet-Version");
        boolean connected = link != null && link.isConnected();
        return new String[] {
            "", version != null ? T.t("Version") + " " + version : T.t("for the Sony Ericsson W800i"),
            T.t("Made by"), "Joey van der Bie",
            "", T.t("Developed with Claude Code (Anthropic)."),
            T.t("What it does"), T.t("Shows calls, SMS and WhatsApp messages from your Android phone on this W800i, "
                + "over Bluetooth. No SIM card is needed in the W800i."),
            "", T.t("The \"W800 Companion\" app must run on the Android phone; both phones must be paired."),
            T.t("Messages"), T.t("New messages pop up and vibrate, also when this app is hidden. "
                + "Open a chat to read it; Reply, Mark read or Dismiss from the menu. "
                + "The middle key replies, the joystick scrolls."),
            "", T.t("Menu > New message: write to a WhatsApp chat or send an SMS to any contact. "
                + "Chats marked (phone) are finished with one tap on the Android phone."),
            T.t("Calls"), T.t("Incoming calls ring here with name and number: Answer, Reject or Silence. "
                + "You talk on the Android phone or its headset."),
            T.t("Tips"), T.t("Use Hide to keep the app running in the background. "
                + "Select an inbox header to fold it."),
            T.t("Connection"), (connected ? T.t("Connected to") : T.t("Phone")) + ": "
                + (settings.name != null ? settings.name : T.t("none chosen")),
            T.t("License"), T.t("Free software under the GNU GPL v3 or later."),
            "", T.t("Source") + ": github.com/joeyvanderbie/W800iAndroidCompanionApp",
        };
    }

    private void showAbout() {
        String[] texts = null;
        try {
            texts = aboutTexts();
            AboutView a = new AboutView("W800 Companion", texts[1]);
            for (int i = 2; i + 1 < texts.length; i += 2) {
                if (texts[i].length() > 0) {
                    a.heading(texts[i]);
                }
                a.text(texts[i + 1]);
            }
            a.addCommand(cmdBack);
            a.setCommandListener(this);
            aboutView = a;
            show(a);
        } catch (Throwable t) {
            // Reported: on the W800i "About" did not open. Fall back to a
            // plain Form with the same text and the error, so it is visible.
            showAboutForm(texts, t);
        }
    }

    /** Plain fallback About screen (phone theme), also used when drawing fails. */
    void showAboutForm(String[] texts, Throwable error) {
        Form f = new Form("W800 Companion");
        try {
            if (texts == null) {
                texts = aboutTexts();
            }
            for (int i = 0; i + 1 < texts.length; i += 2) {
                f.append(new StringItem(texts[i].length() > 0 ? texts[i] : null, texts[i + 1] + "\n"));
            }
        } catch (Throwable ignored) {
            f.append("Joey van der Bie\n");
        }
        if (error != null) {
            f.append(new StringItem(T.t("Error") + ": ", error.toString()));
        }
        f.addCommand(cmdBack);
        f.setCommandListener(this);
        aboutView = f;
        show(f);
    }

    // ------------------------------------------------------------------
    // NewMessageFlow.Host
    // ------------------------------------------------------------------

    public void showScreen(Displayable d) {
        show(d);
    }

    public boolean sendLine(String[] fields) {
        return send(fields);
    }

    public void closeFlow() {
        showMain();
    }

    public Image icon(String name) {
        if ("wa".equals(name)) {
            return iconWhatsApp;
        }
        if ("sms".equals(name)) {
            return iconSms;
        }
        if ("signal".equals(name)) {
            return iconSignal;
        }
        if ("open".equals(name)) {
            return iconOpen;
        }
        return iconOther;
    }

    private void showPicker() {
        DevicePicker picker = new DevicePicker(display, this);
        shown = picker.screen();
        lastScreen = shown;
        picker.show();
    }

    private void show(Displayable d) {
        shown = d;
        // Going to the background (d == null) always comes back to the list:
        // a pop-up, reply box or call screen that was left behind may already
        // be closed, and showing it again left a screen whose buttons did
        // nothing (reported: a stuck test-message pop-up).
        lastScreen = d != null ? d : mainList;
        lastScreenChange = System.currentTimeMillis();
        display.setCurrent(d);
    }

    private void show(final Alert a, final Displayable next) {
        shown = next;
        lastScreen = next;
        long wait = lastScreenChange + SETTLE_MS - System.currentTimeMillis();
        if (wait <= 0) {
            display.setCurrent(a, next);
            return;
        }
        timer.schedule(new TimerTask() {
            public void run() {
                display.callSerially(new Runnable() {
                    public void run() {
                        if (shown == next) { // still on the same screen
                            display.setCurrent(a, next);
                        }
                    }
                });
            }
        }, wait);
    }

    /**
     * Short confirmation such as "Reply sent" or "Marked as read": text only,
     * no sound or vibration (that is reserved for new messages and calls).
     */
    private void info(String text) {
        if (!isVisible()) {
            return; // confirmations only matter while the user is looking
        }
        Displayable next = shown;
        if (next == null || next instanceof Alert) {
            next = mainList;
        }
        Alert a = new Alert("W800 Companion", text, null, null);
        a.setTimeout(1500);
        show(a, next);
    }
}
