package w800companion;

import javax.microedition.rms.RecordStore;

/**
 * Persists the chosen Android phone (Bluetooth address + name) and the
 * cached btspp:// service URL in a RecordStore, so the MIDlet can
 * reconnect without asking again after a restart.
 */
public final class Settings {

    private static final String STORE = "w800companion";

    /** Bluetooth address of the Android phone, 12 hex digits, or null. */
    public String address;
    /** Friendly name of the Android phone (for display only). */
    public String name;
    /** Cached connection URL from the last successful SDP search, or null. */
    public String serviceUrl;

    public void load() {
        RecordStore rs = null;
        try {
            rs = RecordStore.openRecordStore(STORE, true);
            if (rs.getNumRecords() > 0) {
                byte[] data = rs.getRecord(1);
                if (data != null) {
                    String[] f = Codec.split(Codec.fromUtf8(data, 0, data.length));
                    address = emptyToNull(Codec.field(f, 0));
                    name = emptyToNull(Codec.field(f, 1));
                    serviceUrl = emptyToNull(Codec.field(f, 2));
                }
            }
        } catch (Exception e) {
            // Corrupt or missing store: start fresh.
            address = null;
            name = null;
            serviceUrl = null;
        } finally {
            close(rs);
        }
    }

    public void save() {
        RecordStore rs = null;
        try {
            byte[] data = Codec.toUtf8(Codec.join(new String[] {
                nullToEmpty(address), nullToEmpty(name), nullToEmpty(serviceUrl)
            }));
            rs = RecordStore.openRecordStore(STORE, true);
            if (rs.getNumRecords() == 0) {
                rs.addRecord(data, 0, data.length);
            } else {
                rs.setRecord(1, data, 0, data.length);
            }
        } catch (Exception e) {
            // Not fatal: we simply have to ask again next time.
        } finally {
            close(rs);
        }
    }

    private static void close(RecordStore rs) {
        if (rs != null) {
            try {
                rs.closeRecordStore();
            } catch (Exception ignored) {
                // nothing sensible to do
            }
        }
    }

    private static String emptyToNull(String s) {
        return s == null || s.length() == 0 ? null : s;
    }

    private static String nullToEmpty(String s) {
        return s == null ? "" : s;
    }
}
