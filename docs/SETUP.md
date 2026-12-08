# Setup guide

This guide assumes a **Fairphone 6 on Android 16** and a **Sony Ericsson
W800i**, but any Android 12+ phone and any Sony Ericsson Java phone with
Bluetooth (K750i, W810i, W890i, W995, …) should work the same way.

Sony Ericsson menu names differ a little between firmware versions; the paths
below are the usual ones.

## 1. Install the Android app

1. Build the APK (`./gradlew :app:assembleDebug`) or download the
   `w800-companion` artifact from the latest GitHub Actions run.
2. Copy `app-debug.apk` to the phone and open it. Android asks to allow
   installing from that source (Files app / browser) – allow it once.
3. **Google Play Protect** will probably block it ("App blocked to protect your
   device"): apps that read notifications and control calls look like fraud
   apps to it. Tap **More details → Install anyway**. If that option is
   missing, turn off *Play Store → profile → Play Protect → ⚙ → Scan apps with
   Play Protect*, install, and turn it back on.

> APKs built on different machines (your PC vs. CI) are signed with different
> debug keys. To switch between them, uninstall the app first.

## 2. Work through the checklist in the app

Open **W800 Companion**. Each line turns ✅ when done:

| Step | Why |
|---|---|
| **Bluetooth permission** | To run the Bluetooth service the W800i connects to. |
| **Status notification** | Android requires a visible notification for a background service. |
| **Phone permissions** | Call state, caller number (*call logs*), contact names, and answering / ending calls. |
| **Notification access** | To read WhatsApp/SMS notifications and use their reply buttons. |
| **Run in the background** | Without it, Android's battery saver eventually kills the link. |

### "Restricted setting" for notification access

Android 13+ blocks notification access for apps that were not installed from an
app store. If the switch is greyed out or you see *Restricted setting*:

1. First try to turn on the switch once and close the *Restricted setting*
   message – the unlock option only appears after that.
2. In W800 Companion press **Open app info** (or long-press the app icon → App info).
3. Tap the **⋮** menu (top right) → **Allow restricted settings** and confirm
   with your PIN/fingerprint.
4. Go back and turn on notification access for W800 Companion.

If that is not possible, it can be done from a computer with ADB:

```
adb shell appops set io.github.w800companion ACCESS_RESTRICTED_SETTINGS allow
adb shell cmd notification allow_listener io.github.w800companion/io.github.w800companion.notifications.ForwarderListenerService
```

## 3. Pair the W800i with the phone

1. On the **W800i**: *Menu → Settings → Connectivity → Bluetooth → Turn on*,
   and set *Visibility* to *Show phone*.
2. On the **Fairphone**: *Settings → Connected devices → Pair new device*
   (the app's step 6 button opens Bluetooth settings).
3. Tap the W800i in the list. The W800i is too old for "confirm the code"
   pairing, so you will be asked for a **passcode/PIN**: enter the same code
   (for example `0000`) on both phones.
4. On the W800i, allow the Fairphone to connect without asking each time if
   it offers that option (*My devices → Fairphone → More → Allow connection*
   or similar).

## 4. Install the MIDlet on the W800i

**Over Bluetooth (easiest):**

1. In the Android app press **Send** at *Install the app on the W800i*.
2. In the share sheet choose **Bluetooth** and then the W800i.
3. On the W800i accept the incoming file. It offers to install the
   application – choose **Yes/Install**.

Use the app's button rather than sharing the `.jar` from a file manager: Android's
Bluetooth share target does not accept the Java-archive file type, so a file
manager does not offer *Bluetooth* for a `.jar`. The app shares it as a ZIP
(which a jar is), keeping the `.jar` name the W800i needs.

If Bluetooth still does not appear, send the `.jar` from a computer instead
(Windows: *Settings → Bluetooth & devices → Send or receive files via
Bluetooth*; macOS: *Bluetooth File Exchange*), or use the cable method.

**With a USB cable:** connect the W800i in *File transfer* mode, copy
`W800Companion.jar` (and `.jad`) from `midlet/build/dist/` (or the CI artifact)
to the phone's `other` folder, disconnect, then open the file in *File manager*
and install it.

### Java permissions

Unsigned Java apps ask before using Bluetooth. To reduce the prompts:
*File manager → Applications (or Organizer → Applications) → W800 Companion →
More → Permissions → Connectivity* (Bluetooth) and pick the least-asking option
your firmware allows.

## 5. Connect

1. In the Android app press **Start**. The status shows *Waiting for the W800i
   to connect*, and a status notification appears.
2. On the W800i start **W800 Companion** (*Organizer → Applications*).
3. Choose the Fairphone from the list. The list shows the W800i's paired and
   recently seen devices. If the Fairphone is not there:
   * press **Make visible** in the Android app (visible for 2 minutes) and then
     **Search** in the W800i app, or
   * choose **Enter address** and type the Fairphone's Bluetooth address
     (*Settings → About phone → Bluetooth address* on the Fairphone).

   The phones must be paired for the connection to be accepted.
4. Allow Bluetooth access when asked. The title changes to **Connected**.
5. In the Android app press **Send test message to the W800i**. It should
   buzz on the W800i; reply to it and the Android app shows
   *Test reply from W800i: …*.

### Keep it running in the background

Choose **Hide** (right soft key in the list) on the W800i: Sony Ericsson phones
keep Java apps running in the background, so the connection stays up. A new
message or an incoming call brings the app back to the front with a pop-up and
vibration; after a call it goes back to the background. Updates without a new
message (your own replies, messages marked as read) do not wake it.
Choosing *Exit* stops the app and the connection.

## Using it

| On the W800i | What happens |
|---|---|
| Main list | Missed calls (when there are any), then *WhatsApp*, *SMS*, … each with its unread count, and one line per chat. |
| Select a header (e.g. **WhatsApp (3)**) | Folds or unfolds that inbox. |
| Incoming call screen → **Answer** | Answers on the Android phone (talk on the Android phone or its headset). |
| **Reject** | Rejects the call. |
| **Silence** | Mutes the Android phone's ringer for this call and stops the W800i ringing. |
| **Hang up** (during a call) | Ends the call. |
| New-message pop-up → **Reply** / **Mark read** / **Dismiss** / **Open** / **Close** | The same options as the message screen, plus Open for the whole chat. If the message woke the app from the background, it goes back to the background afterwards. |
| Message → **Reply** | Type with T9, **Send**; sent through WhatsApp/SMS's own reply action. The chat is then marked as read on the Android phone. |
| Message → **Mark read** / **Dismiss** | Marks the chat read / removes the notification on the Android phone. |
| List → Menu → **New message** | Start a new message: a **WhatsApp or Signal chat** under *Chats* (people and groups that ever messaged you; the list is stored on the Fairphone). Chats marked *(phone)* have no direct link right now: the Fairphone shows a notification, tap it and press Send in WhatsApp / Signal (for Signal and for groups you may have to pick the chat). Or an **SMS**: *Choose contact...* opens your favourite contacts (★ in the Fairphone's contacts app) right away, *Search...* replaces them with matching contacts; or *Enter number...*. The SMS is sent from the Fairphone's number. |
| List → **Refresh list** | Re-sends all current notifications. |
| List → Menu → **About** | Version, author, a short explanation of the app, the connected phone and the license. |
| List → **Reconnect** | Reconnects right away (it also retries by itself). |
| List → **Choose phone** | Pick a different Android phone. |

## First test checklist

Nothing in this project has been tested on real hardware yet. When trying it
for the first time, please check and note results:

- [ ] W800i finds the service and connects (title *Connected*)
- [ ] Test message arrives; replying to it shows up in the Android app
- [ ] WhatsApp message arrives; reply is delivered; *Mark read* works
- [ ] SMS arrives; reply is delivered
- [ ] Incoming call shows name/number; Answer, Reject and Silence work
- [ ] Missed call appears in the list
- [ ] Walking out of range and back reconnects within about a minute
- [ ] Hidden in the background, the W800i still rings for a call
- [ ] Link survives an hour with the Fairphone screen off

## Troubleshooting

| Problem | Try |
|---|---|
| W800i says *Service not found* | Make sure the Android app shows *Waiting for the W800i to connect*; press *Reconnect*. The service record is looked up again automatically. |
| Connects and immediately disconnects | Remove the pairing on both phones and pair again. If it still fails, turn off *Secure Bluetooth link* in the app, press Stop and Start. |
| *Bluetooth not allowed* on the W800i | Check the Java permissions (step 4). |
| No WhatsApp/Signal/SMS messages | Check notification access (step 2), and that the option is enabled under *Forward*. The app's own notifications must be enabled, and in Signal *Notifications → Show* must include the message (not "No name or message"). |
| Messages have no *Reply* | That notification has no inline reply button on Android either. |
| Caller shown as *Unknown number* | Grant the phone permissions (incl. *call logs*) – the number needs that permission. |
| The link stops after a while | Allow *Run in the background* (battery) and keep the status notification. |
| Answer/Reject do nothing | Grant the phone permissions; some phones need the *Phone* permission re-granted after an update. |
