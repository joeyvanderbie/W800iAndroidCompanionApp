package w800companion;

/** One forwarded notification as received in a NOTIF message. */
public final class Notif {

    public String id;
    public String app;
    public String title;
    public String text;
    public String flags;
    public String time;
    /** Unread messages in this chat (0 when the last message is our own). */
    public int count = 1;
    /** Messages with sender, see {@link ChatLines}; "" when the Android app sent none. */
    public String chat = "";
    /** Date and time for the chat header ("07-Dec-26 08:42"); "" from older Android apps. */
    public String date = "";

    /** Header date line: the full date when known, otherwise the time. */
    public String dateLine() {
        return date != null && date.length() > 0 ? date : (time != null ? time : "");
    }

    public boolean canReply() {
        return flags != null && flags.indexOf('R') >= 0;
    }

    public boolean canMarkRead() {
        return flags != null && flags.indexOf('M') >= 0;
    }

    public boolean isNew() {
        return flags != null && flags.indexOf('N') >= 0;
    }

    /** Human readable app name for the detail screen. */
    public String appName() {
        if ("WA".equals(app)) {
            return "WhatsApp";
        }
        if ("WAB".equals(app)) {
            return "WhatsApp Business";
        }
        if ("SIG".equals(app)) {
            return "Signal";
        }
        if ("SMS".equals(app)) {
            return "SMS";
        }
        if ("CALL".equals(app)) {
            return T.t("Call");
        }
        return app;
    }

    /** Last line of the text: the most recent message of a chat. */
    public String preview() {
        if (text == null) {
            return "";
        }
        int nl = text.lastIndexOf('\n');
        return nl >= 0 ? text.substring(nl + 1) : text;
    }
}
