package w800companion;

/** One forwarded notification as received in a NOTIF message. */
public final class Notif {

    public String id;
    public String app;
    public String title;
    public String text;
    public String flags;
    public String time;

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
        if ("SMS".equals(app)) {
            return "SMS";
        }
        if ("CALL".equals(app)) {
            return "Call";
        }
        return app;
    }

    /** One-line label for the main list, e.g. "WA Anna: Bel je straks?". */
    public String label() {
        StringBuffer b = new StringBuffer();
        b.append(app).append(' ').append(title);
        String last = preview();
        if (last.length() > 0) {
            b.append(": ").append(last);
        }
        return b.length() > 60 ? b.toString().substring(0, 59) + "~" : b.toString();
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
