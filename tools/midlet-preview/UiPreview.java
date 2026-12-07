import java.awt.Rectangle;
import java.awt.Robot;
import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import javax.imageio.ImageIO;

/**
 * Development tool: runs the real MIDlet inside MicroEmulator, feeds it the
 * protocol lines the Android app would send (no Bluetooth needed) and saves
 * a screenshot of every screen to the output directory.
 *
 * Run it through run.sh, which downloads MicroEmulator and sets the classpath.
 */
public class UiPreview {
    private static Object midlet;
    private static File out;

    public static void main(String[] args) throws Exception {
        out = new File(args.length > 0 ? args[0] : "out");
        out.mkdirs();
        new Thread(() -> org.microemu.app.Main.main(new String[] {"w800companion.CompanionMidlet"})).start();
        for (int i = 0; i < 40 && midlet == null; i++) {
            Thread.sleep(500);
            midlet = org.microemu.MIDletBridge.getCurrentMIDlet();
        }
        if (midlet == null) {
            throw new IllegalStateException("MIDlet did not start");
        }
        Thread.sleep(3000);
        shot("01-choose-phone");

        // Pretend the user picked the phone and the link came up.
        call("devicePicked", new Class<?>[] {String.class, String.class}, "001122334455", "Fairphone 6");
        Thread.sleep(1000);
        call("linkStateChanged", new Class<?>[] {int.class, String.class}, 3, "Fairphone 6");
        line("HELLO|1|Fairphone 6");
        line("CLEAR");
        line("NOTIF|1|SMS|KPN|Je bundel is bijna op|M|09:12|1");
        line("NOTIF|3|WA|Anna|Hoi!\\nBel je straks?|RM|14:02|2|"
                + "o\tAnna\tHoi! Ben je al thuis?\\nm\tYou\tBijna, sta nog in de file op de A12\\n"
                + "o\tAnna\tOk! Neem je brood mee van de bakker op de hoek?\\no\tAnna\tBel je straks?"
                + "|07-Dec-26 14:02");
        line("NOTIF|9|CALL|Missed call|Anna\\n+31612345678||14:20|1");
        line("NOTIF|4|WA|Family|Piet: Etenstijd \\p 18:00|RMN|14:05|1|"
                + "o\tPiet\tWie komt er eten?\\no\tMarie\tIk!\\nm\tYou\tIk ook\\no\tPiet\tEtenstijd \\p 18:00"
                + "|07-Dec-26 14:05");
        shot("02-new-message");
        Thread.sleep(3500);
        shot("03-list");

        select(5); // the "SMS" header: fold it
        command("cmdOpen", "mainList");
        shot("03b-sms-folded");
        command("cmdOpen", "mainList"); // unfold again

        select(4); // "Anna (2): Bel je straks?"
        command("cmdOpen", "mainList");
        shot("04-detail");
        command("cmdReply", "detailForm");
        shot("05-reply");
        command("cmdCancel", "replyBox");
        command("cmdBack", "detailForm");

        line("CALL|RINGING|+31612345678|Anna");
        shot("06-incoming-call");
        line("CALL|ACTIVE|+31612345678|Anna");
        shot("07-in-call");
        line("CALL|IDLE||");
        line("STATUS|Reply sent");
        Thread.sleep(800);
        shot("08-status");
        call("linkStateChanged", new Class<?>[] {int.class, String.class}, 0, "Connection closed by phone");
        Thread.sleep(2500);
        shot("09-offline");
        System.out.println("Screenshots written to " + out.getAbsolutePath());
        System.exit(0);
    }

    private static void call(String name, Class<?>[] types, Object... args) throws Exception {
        midlet.getClass().getMethod(name, types).invoke(midlet, args);
    }

    private static void line(String raw) throws Exception {
        Class<?> codec = Class.forName("w800companion.Codec", true, midlet.getClass().getClassLoader());
        String[] fields = (String[]) codec.getMethod("split", String.class).invoke(null, raw);
        call("lineReceived", new Class<?>[] {String[].class}, (Object) fields);
    }

    private static void select(int index) throws Exception {
        Object list = field("mainList");
        list.getClass().getMethod("setSelectedIndex", int.class, boolean.class).invoke(list, index, true);
    }

    private static Object field(String name) throws Exception {
        Field f = midlet.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return f.get(midlet);
    }

    private static void command(String command, String screen) throws Exception {
        ClassLoader cl = midlet.getClass().getClassLoader();
        Method m = midlet.getClass().getMethod("commandAction",
                Class.forName("javax.microedition.lcdui.Command", true, cl),
                Class.forName("javax.microedition.lcdui.Displayable", true, cl));
        m.invoke(midlet, field(command), field(screen));
    }

    private static void shot(String name) throws Exception {
        Thread.sleep(1500);
        // The emulator window sits in the top-left corner; this crops the phone.
        ImageIO.write(new Robot().createScreenCapture(new Rectangle(0, 0, 230, 500)), "png", new File(out, name + ".png"));
    }
}
