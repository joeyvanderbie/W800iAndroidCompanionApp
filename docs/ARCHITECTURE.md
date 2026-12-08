# Architecture

## Overview

```
Android (app/)                                             W800i (midlet/)
──────────────────────────────────────────────            ───────────────────────────
ForwarderListenerService ─┐                                CompanionMidlet (UI)
  (NotificationListener)  │                                  ▲ callSerially
                          ▼                                  │
CallController ──────►   Hub  ◄──── HandsetCommand.parse     Link (worker + writer
  (PHONE_STATE,         (process-wide      ▲                       threads, SDP, reconnect)
   TelecomManager)       glue, state)      │                   ▲
                          │ Messages.*     │                   │ Codec (escaping, UTF-8)
                          ▼                │                   ▼
                     BluetoothLink ─── RFCOMM socket ───► JSR-82 btspp:// connection
                     (server, in CompanionService)
```

### Android app

| Class | Responsibility |
|---|---|
| `CompanionService` | Foreground service (`connectedDevice`). Owns the `BluetoothLink` and `CallController`, sends keep-alive pings, updates the status notification. |
| `BluetoothLink` | RFCOMM server registered under the service UUID. One handset at a time, only bonded devices. Reader loop + writer coroutine on `Dispatchers.IO`. |
| `ForwarderListenerService` | `NotificationListenerService`; passes everything to `Hub`. |
| `NotificationExtractor` | Filters WhatsApp / WhatsApp Business / Signal / SMS, flattens `MessagingStyle` chats, finds the reply and mark-as-read actions. |
| `NotificationStore` | Maps Android notification keys to short numeric ids for the wire; detects real content changes so re-posts don't buzz. |
| `ChatDirectory` | Stores up to 50 WhatsApp chats across restarts, plus (in memory only) the newest reply action of each - the "live link" for sending directly. |
| `ChatOpener` | Fallback without a live link: a notification that opens WhatsApp (chat by number, text typed in) or Signal (chat by number where supported), or the app's share picker for groups. |
| `ContactFinder` / `SmsSender` | Favourite contacts and contact search for new SMS messages; sending SMS through `SmsManager`. |
| `CallController` | Call state from `PHONE_STATE`, caller name from contacts, answer/end through `TelecomManager`, silence by muting the ring stream. |
| `Hub` | Singleton that connects the above. Android creates the listener service and the foreground service independently, so they meet here. |
| `HandsetText` | Simplifies text for the W800i font (emoji → `*`, smart quotes → ASCII, length limits). |
| `ui/MainActivity` | Compose setup checklist, status, options, test button, MIDlet sharing. |

### MIDlet

| Class | Responsibility |
|---|---|
| `CompanionMidlet` | All screens (high-level LCDUI: `List`, `Form`, `TextBox`, `Alert`), call ringing (vibrate, backlight, tone). |
| `ChatView` | A chat drawn on a `Canvas` with a white background, so it is readable with any phone theme: other people in grey bubbles on the left, own messages in green bubbles on the right, sender names in bold, word wrap, joystick scrolling. Used for the chat screen and the new-message pop-up. |
| `ChatLines` | Parses the NOTIF `chat` field (messages with sender and direction), with a fallback to the plain text. UI-free, unit tested. |
| `NewMessageFlow` | The "New message" screens: recent chats, SMS contacts (favourites first, search replaces them), number entry, compose. |
| `Inbox` | Groups the notifications into the main list: missed calls on top (only when there are any), then one foldable section per app with its unread count, one row per chat. UI-free, unit tested. |
| `Link` | Finds the service by UUID (SDP), connects, reads lines, writes from a queue, watchdog, reconnect with back-off. Caches the `btspp://` URL. |
| `DevicePicker` | Lists paired devices, inquiry fallback. |
| `Codec` | Protocol escaping and hand-written UTF-8 (CLDC does not guarantee a UTF-8 charset). |
| `Settings` | Persists the chosen phone and cached URL in a `RecordStore`. |

## Key decisions

**Android is the server, the W800i the client.** The W800i decides when to
connect (when the MIDlet runs), and Android can keep a server socket open in a
foreground service without user interaction. Android assigns the RFCOMM
channel dynamically, so the MIDlet finds it through an SDP search for the
service UUID, caches the URL, and searches again when the cached URL fails.

**A plain-text line protocol** (see [PROTOCOL.md](PROTOCOL.md)). It is trivial to
parse in CLDC (no JSON library, no `String.split`), easy to debug, and unknown
message types are ignored so either side can be extended. Both codecs are
tested against one shared vector file.

**Notifications instead of WhatsApp/SMS APIs.** WhatsApp has no public API.
Reading notifications and firing their inline-reply `RemoteInput` is how
Wear OS and other smartwatches do it, and it works the same for every
messaging app. The trade-off: only chats with a notification can be answered.

**Short numeric ids.** Android notification keys are long strings; the store
maps them to ids 1–9999 to keep lines short for the W800i.

**Building a 2005 MIDlet with 2026 tools.** Modern `javac` cannot target Java
1.3 or produce CLDC `StackMap` attributes, and Sun's Wireless Toolkit no
longer runs. The build uses ECJ 4.6.1 (the last Eclipse compiler with a 1.3
target), compiles only against the CLDC/MIDP/JSR-82 API jars (so Java SE APIs
cannot slip in), and runs ProGuard 6 with `-microedition` for shrinking and
preverification. Everything comes from Maven Central.

**Tracking the visible screen in the MIDlet.** `Display.setCurrent()` is
asynchronous; the MIDlet records the screen it asked for (`shown`) and briefly
delays pop-ups that arrive right after a screen change. Without that, a
"Reply sent" pop-up right after a call ended was lost in testing.

## Why no call audio?

Making the W800i a real handset for the Android phone's calls is not possible
with public APIs:

* Bluetooth calling profiles (HFP/HSP) have fixed roles: the *phone* (audio
  gateway) and the *headset*. Both the Fairphone and the W800i only implement
  the phone role; the W800i cannot act as a headset.
* Android does not allow normal apps to read or inject audio of cellular
  calls (`VOICE_CALL` audio capture needs a system permission). Even rooted,
  injecting uplink audio is blocked in most audio HALs.
* The W800i's Java audio API plays and records in chunks with large delays,
  unsuitable for a live conversation.

So the W800i controls calls (answer, reject, silence, hang up) and the
conversation happens on the Android phone or a headset connected to it.

## Threading

* **Android:** listener callbacks arrive on the main thread; Bluetooth I/O and
  handset commands on IO threads. `NotificationStore` is synchronized;
  `BluetoothLink.send` uses a coroutine `Channel`, so it can be called from
  any thread. State for the UI is exposed as `StateFlow`s.
* **MIDlet:** the `Link` worker thread (connect/read) and writer thread never
  touch the UI; they call the listener, which moves the work to the UI thread
  with `Display.callSerially`. A separate thread drives the ringing.

## Possible extensions

* Mark recent chats from the phone's own contacts as "pinned", so they stay in the list.
* Dial a number from the W800i keypad (`DIAL` message → `TelecomManager.placeCall`).
* Media controls (the W800i's Walkman keys are not available to Java apps, but
  the soft keys are).
* Notifications from more apps (Signal, Telegram) – a one-line change in
  `NotificationExtractor.appTag` plus a settings switch.
* Battery level and signal of the Android phone in the MIDlet title.
