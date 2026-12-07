package w800companion;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Vector;

import javax.bluetooth.BluetoothStateException;
import javax.bluetooth.DeviceClass;
import javax.bluetooth.DiscoveryAgent;
import javax.bluetooth.DiscoveryListener;
import javax.bluetooth.LocalDevice;
import javax.bluetooth.RemoteDevice;
import javax.bluetooth.ServiceRecord;
import javax.bluetooth.UUID;
import javax.microedition.io.Connector;
import javax.microedition.io.StreamConnection;

/**
 * Owns the Bluetooth RFCOMM connection to the Android phone.
 *
 * <p>One worker thread loops forever: find the service (SDP, only when no
 * cached URL is known), connect, run the session, and after a disconnect
 * wait with back-off before trying again. During a session a second thread
 * drains the outgoing queue and acts as a watchdog: if nothing is received
 * for {@link #LINK_TIMEOUT_MS} (the phone pings every 25 s) the connection
 * is considered dead and closed.</p>
 */
public final class Link implements Runnable, DiscoveryListener {

    /** Callbacks are made from background threads. */
    public interface Listener {
        void linkStateChanged(int state, String detail);

        void lineReceived(String[] fields);
    }

    public static final int OFFLINE = 0;
    public static final int SEARCHING = 1;
    public static final int CONNECTING = 2;
    public static final int CONNECTED = 3;

    /** Must match the UUID the Android app registers (docs/PROTOCOL.md). */
    public static final String SERVICE_UUID = "EA7D8D8309A244C38B7DD12B6F897E9D";
    public static final String PROTOCOL_VERSION = "1";

    private static final int MAX_LINE = 8192;
    private static final long LINK_TIMEOUT_MS = 90000L;
    /**
     * The handset pings too. The Android phone's own pings stall when it
     * sleeps with the screen off, which used to make this side give up and
     * reconnect every few minutes; incoming Bluetooth data wakes the phone,
     * so it always answers our ping.
     */
    private static final long PING_INTERVAL_MS = 30000L;
    private static final long SEARCH_TIMEOUT_MS = 40000L;
    private static final long[] BACKOFF_MS = {3000L, 5000L, 10000L, 20000L, 30000L};

    private final Listener listener;
    private final Settings settings;

    private final Object wakeLock = new Object();
    private boolean wakeRequested;

    private final Vector outQueue = new Vector();

    private final Object discoveryLock = new Object();
    private String foundUrl;
    private boolean searchDone;

    private volatile boolean running;
    private volatile boolean connected;
    private volatile long lastReceived;
    private volatile StreamConnection connection;
    private volatile InputStream input;
    private volatile OutputStream output;

    public Link(Listener listener, Settings settings) {
        this.listener = listener;
        this.settings = settings;
    }

    public synchronized void start() {
        if (running) {
            return;
        }
        running = true;
        new Thread(this).start();
    }

    public void stop() {
        running = false;
        closeConnection();
        wake();
    }

    /**
     * Drops the current connection (if any) and retries right away.
     *
     * @param forgetUrl also forget the cached service URL, forcing a new SDP search
     */
    public void reconnect(boolean forgetUrl) {
        if (forgetUrl) {
            settings.serviceUrl = null;
            settings.save();
        }
        closeConnection();
        wake();
    }

    public boolean isConnected() {
        return connected;
    }

    /** Queues a message. Returns false (and drops it) when not connected. */
    public boolean send(String[] fields) {
        if (!connected) {
            return false;
        }
        synchronized (outQueue) {
            outQueue.addElement(Codec.join(fields));
            outQueue.notifyAll();
        }
        return true;
    }

    // ------------------------------------------------------------------
    // Worker thread
    // ------------------------------------------------------------------

    public void run() {
        int failures = 0;
        while (running) {
            if (settings.address == null) {
                setState(OFFLINE, T.t("No phone chosen"));
                waitForWake(0);
                continue;
            }
            boolean opened = false;
            boolean cached = settings.serviceUrl != null;
            try {
                String url = settings.serviceUrl;
                if (url == null) {
                    setState(SEARCHING, T.t("Searching phone..."));
                    url = discover(settings.address);
                    if (url == null) {
                        throw new IOException(T.t("Service not found. Is the app running on the phone?"));
                    }
                    settings.serviceUrl = url;
                    settings.save();
                }
                setState(CONNECTING, T.t("Connecting..."));
                StreamConnection c = (StreamConnection) Connector.open(url);
                opened = true;
                session(c);
                setState(OFFLINE, T.t("Disconnected"));
            } catch (BluetoothStateException e) {
                setState(OFFLINE, T.t("Bluetooth off?") + " " + message(e));
            } catch (SecurityException e) {
                setState(OFFLINE, T.t("Bluetooth not allowed"));
            } catch (IOException e) {
                if (!opened && cached) {
                    // The phone may have restarted and got a new RFCOMM
                    // channel: look the service up again next time.
                    settings.serviceUrl = null;
                    settings.save();
                }
                setState(OFFLINE, message(e));
            } catch (Throwable t) {
                setState(OFFLINE, T.t("Error") + ": " + message(t));
            } finally {
                closeConnection();
            }
            if (!running) {
                break;
            }
            failures = opened ? 0 : failures + 1;
            int idx = failures < BACKOFF_MS.length ? failures : BACKOFF_MS.length - 1;
            waitForWake(BACKOFF_MS[idx]);
        }
        setState(OFFLINE, T.t("Stopped"));
    }

    private void session(StreamConnection c) throws IOException {
        connection = c;
        input = c.openInputStream();
        output = c.openOutputStream();
        lastReceived = System.currentTimeMillis();
        synchronized (outQueue) {
            outQueue.removeAllElements();
        }
        connected = true;
        setState(CONNECTED, settings.name != null ? settings.name : T.t("phone"));

        String platform = System.getProperty("microedition.platform");
        send(new String[] {"HELLO", PROTOCOL_VERSION, platform != null ? platform : "J2ME"});

        new Thread(new Runnable() {
            public void run() {
                writerLoop();
            }
        }).start();

        readLoop(input);
    }

    private void readLoop(InputStream in) throws IOException {
        byte[] buf = new byte[256];
        byte[] line = new byte[MAX_LINE];
        int len = 0;
        boolean overflow = false;
        while (running) {
            int n = in.read(buf);
            if (n < 0) {
                throw new IOException(T.t("Connection closed by phone"));
            }
            lastReceived = System.currentTimeMillis();
            for (int i = 0; i < n; i++) {
                byte b = buf[i];
                if (b == '\n') {
                    if (!overflow && len > 0) {
                        deliver(Codec.fromUtf8(line, 0, len));
                    }
                    len = 0;
                    overflow = false;
                } else if (len < MAX_LINE) {
                    line[len++] = b;
                } else {
                    overflow = true;
                }
            }
        }
    }

    private void deliver(String line) {
        String[] fields = Codec.split(line);
        if ("PING".equals(fields[0])) {
            send(new String[] {"PONG", Codec.field(fields, 1)});
            return;
        }
        listener.lineReceived(fields);
    }

    private void writerLoop() {
        long lastPing = System.currentTimeMillis();
        int pingToken = 0;
        while (connected && running) {
            long now = System.currentTimeMillis();
            if (now - lastPing >= PING_INTERVAL_MS) {
                lastPing = now;
                synchronized (outQueue) {
                    outQueue.addElement(Codec.join(new String[] {"PING", "h" + (++pingToken)}));
                }
            }
            String line = null;
            synchronized (outQueue) {
                if (outQueue.isEmpty()) {
                    try {
                        outQueue.wait(5000);
                    } catch (InterruptedException ignored) {
                        // loop again
                    }
                }
                if (!outQueue.isEmpty()) {
                    line = (String) outQueue.elementAt(0);
                    outQueue.removeElementAt(0);
                }
            }
            if (System.currentTimeMillis() - lastReceived > LINK_TIMEOUT_MS) {
                closeConnection(); // watchdog: unblocks the reader too
                return;
            }
            if (line != null) {
                OutputStream o = output;
                if (o == null) {
                    return;
                }
                try {
                    o.write(Codec.toUtf8(line));
                    o.write('\n');
                    o.flush();
                } catch (IOException e) {
                    closeConnection();
                    return;
                }
            }
        }
    }

    private void closeConnection() {
        connected = false;
        InputStream i = input;
        OutputStream o = output;
        StreamConnection c = connection;
        input = null;
        output = null;
        connection = null;
        if (i != null) {
            try {
                i.close();
            } catch (IOException ignored) {
                // closing anyway
            }
        }
        if (o != null) {
            try {
                o.close();
            } catch (IOException ignored) {
                // closing anyway
            }
        }
        if (c != null) {
            try {
                c.close();
            } catch (IOException ignored) {
                // closing anyway
            }
        }
        synchronized (outQueue) {
            outQueue.notifyAll();
        }
    }

    private void waitForWake(long ms) {
        synchronized (wakeLock) {
            if (!wakeRequested) {
                try {
                    wakeLock.wait(ms);
                } catch (InterruptedException ignored) {
                    // fall through
                }
            }
            wakeRequested = false;
        }
    }

    private void wake() {
        synchronized (wakeLock) {
            wakeRequested = true;
            wakeLock.notifyAll();
        }
    }

    private void setState(int state, String detail) {
        listener.linkStateChanged(state, detail);
    }

    private static String message(Throwable t) {
        String m = t.getMessage();
        return m != null && m.length() > 0 ? m : t.getClass().getName();
    }

    // ------------------------------------------------------------------
    // Service discovery (SDP)
    // ------------------------------------------------------------------

    private String discover(String address) throws IOException {
        DiscoveryAgent agent = LocalDevice.getLocalDevice().getDiscoveryAgent();
        RemoteDevice device = findDevice(agent, address);
        synchronized (discoveryLock) {
            foundUrl = null;
            searchDone = false;
        }
        UUID[] uuids = new UUID[] {new UUID(SERVICE_UUID, false)};
        int transaction = agent.searchServices(null, uuids, device, this);
        long deadline = System.currentTimeMillis() + SEARCH_TIMEOUT_MS;
        synchronized (discoveryLock) {
            while (!searchDone && running) {
                long left = deadline - System.currentTimeMillis();
                if (left <= 0) {
                    break;
                }
                try {
                    discoveryLock.wait(left);
                } catch (InterruptedException ignored) {
                    // re-check
                }
            }
            if (!searchDone) {
                try {
                    agent.cancelServiceSearch(transaction);
                } catch (Exception ignored) {
                    // best effort
                }
            }
            return foundUrl;
        }
    }

    private static RemoteDevice findDevice(DiscoveryAgent agent, String address) {
        RemoteDevice d = findIn(agent.retrieveDevices(DiscoveryAgent.PREKNOWN), address);
        if (d == null) {
            d = findIn(agent.retrieveDevices(DiscoveryAgent.CACHED), address);
        }
        return d != null ? d : new AddressOnlyDevice(address);
    }

    private static RemoteDevice findIn(RemoteDevice[] devices, String address) {
        if (devices != null) {
            for (int i = 0; i < devices.length; i++) {
                if (address.equalsIgnoreCase(devices[i].getBluetoothAddress())) {
                    return devices[i];
                }
            }
        }
        return null;
    }

    /** RemoteDevice's constructor is protected; this is the standard JSR-82 way to address a known device. */
    private static final class AddressOnlyDevice extends RemoteDevice {
        AddressOnlyDevice(String address) {
            super(address);
        }
    }

    public void servicesDiscovered(int transID, ServiceRecord[] records) {
        synchronized (discoveryLock) {
            for (int i = 0; i < records.length && foundUrl == null; i++) {
                foundUrl = records[i].getConnectionURL(ServiceRecord.NOAUTHENTICATE_NOENCRYPT, false);
            }
        }
    }

    public void serviceSearchCompleted(int transID, int respCode) {
        synchronized (discoveryLock) {
            searchDone = true;
            discoveryLock.notifyAll();
        }
    }

    public void deviceDiscovered(RemoteDevice device, DeviceClass cod) {
        // not used: device inquiry is done by DevicePicker
    }

    public void inquiryCompleted(int discType) {
        // not used
    }
}
