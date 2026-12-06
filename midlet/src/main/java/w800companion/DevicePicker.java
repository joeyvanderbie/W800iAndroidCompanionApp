package w800companion;

import java.util.Vector;

import javax.bluetooth.DeviceClass;
import javax.bluetooth.DiscoveryAgent;
import javax.bluetooth.DiscoveryListener;
import javax.bluetooth.LocalDevice;
import javax.bluetooth.RemoteDevice;
import javax.bluetooth.ServiceRecord;
import javax.microedition.lcdui.Command;
import javax.microedition.lcdui.CommandListener;
import javax.microedition.lcdui.Display;
import javax.microedition.lcdui.Displayable;
import javax.microedition.lcdui.List;

/**
 * Lets the user choose the Android phone. Shows the paired ("pre-known")
 * devices first; "Search" runs a normal Bluetooth inquiry as a fallback.
 */
public final class DevicePicker implements CommandListener, DiscoveryListener {

    /** Called on the UI thread with the chosen device, or null on cancel. */
    public interface Callback {
        void devicePicked(String address, String name);
    }

    private final Display display;
    private final Callback callback;
    private final List list = new List("Choose phone", List.IMPLICIT);
    private final Vector addresses = new Vector();
    private final Vector names = new Vector();

    private final Command cmdSelect = new Command("Select", Command.OK, 1);
    private final Command cmdSearch = new Command("Search", Command.SCREEN, 2);
    private final Command cmdCancel = new Command("Cancel", Command.BACK, 3);

    private DiscoveryAgent agent;
    private boolean searching;

    public DevicePicker(Display display, Callback callback) {
        this.display = display;
        this.callback = callback;
        list.setSelectCommand(cmdSelect);
        list.addCommand(cmdSearch);
        list.addCommand(cmdCancel);
        list.setCommandListener(this);
    }

    public Displayable screen() {
        return list;
    }

    public void show() {
        display.setCurrent(list);
        list.deleteAll();
        addresses.removeAllElements();
        names.removeAllElements();
        list.append("Loading paired devices...", null);
        new Thread(new Runnable() {
            public void run() {
                loadPaired();
            }
        }).start();
    }

    private void loadPaired() {
        RemoteDevice[] paired = null;
        String error = null;
        try {
            agent = LocalDevice.getLocalDevice().getDiscoveryAgent();
            paired = agent.retrieveDevices(DiscoveryAgent.PREKNOWN);
        } catch (Exception e) {
            error = "Bluetooth error: " + e.getMessage();
        }
        // Resolve names here, off the UI thread: a name lookup can block.
        int count = paired != null ? paired.length : 0;
        final String[] addr = new String[count];
        final String[] name = new String[count];
        for (int i = 0; i < count; i++) {
            addr[i] = paired[i].getBluetoothAddress();
            name[i] = nameOf(paired[i]);
        }
        final String err = error;
        display.callSerially(new Runnable() {
            public void run() {
                list.deleteAll();
                if (err != null) {
                    list.append(err, null);
                    return;
                }
                for (int i = 0; i < addr.length; i++) {
                    add(addr[i], name[i]);
                }
                if (addresses.isEmpty()) {
                    list.append("No paired devices. Pair the phone first, or use Search.", null);
                }
            }
        });
    }

    private static String nameOf(RemoteDevice d) {
        String name = null;
        try {
            name = d.getFriendlyName(false);
        } catch (Exception ignored) {
            // name lookup can fail; fall back to the address
        }
        return name == null || name.length() == 0 ? d.getBluetoothAddress() : name;
    }

    /** UI thread only. */
    private void add(String address, String name) {
        if (addresses.contains(address)) {
            return;
        }
        if (addresses.isEmpty() && list.size() > 0) {
            list.deleteAll(); // remove the placeholder line
        }
        addresses.addElement(address);
        names.addElement(name);
        list.append(name, null);
    }

    public void commandAction(Command c, Displayable d) {
        if (c == cmdSelect) {
            int i = list.getSelectedIndex();
            if (i >= 0 && i < addresses.size()) {
                cancelSearch();
                callback.devicePicked((String) addresses.elementAt(i), (String) names.elementAt(i));
            }
        } else if (c == cmdSearch) {
            startSearch();
        } else if (c == cmdCancel) {
            cancelSearch();
            callback.devicePicked(null, null);
        }
    }

    private void startSearch() {
        if (searching || agent == null) {
            return;
        }
        try {
            searching = agent.startInquiry(DiscoveryAgent.GIAC, this);
            list.setTitle("Searching...");
        } catch (Exception e) {
            list.setTitle("Search failed");
        }
    }

    private void cancelSearch() {
        if (searching && agent != null) {
            try {
                agent.cancelInquiry(this);
            } catch (Exception ignored) {
                // best effort
            }
        }
        searching = false;
    }

    public void deviceDiscovered(RemoteDevice device, DeviceClass cod) {
        final String address = device.getBluetoothAddress();
        final String name = nameOf(device);
        display.callSerially(new Runnable() {
            public void run() {
                add(address, name);
            }
        });
    }

    public void inquiryCompleted(int discType) {
        searching = false;
        display.callSerially(new Runnable() {
            public void run() {
                list.setTitle("Choose phone");
            }
        });
    }

    public void servicesDiscovered(int transID, ServiceRecord[] records) {
        // not used
    }

    public void serviceSearchCompleted(int transID, int respCode) {
        // not used
    }
}
