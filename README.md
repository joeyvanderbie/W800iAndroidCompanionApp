# W800 Companion

Use a **Sony Ericsson W800i** (2005) as a Bluetooth companion for a modern
Android phone: it shows **incoming calls, SMS and WhatsApp messages**, lets you
**answer / reject calls** and **reply to messages** with the W800i keypad,
while the Android phone stays in your bag.

![The MIDlet on the W800i (MicroEmulator screenshots)](docs/images/midlet-screens.png)

The project has two parts that talk over Bluetooth:

| Part | Runs on | Written in |
|---|---|---|
| [`app/`](app) – companion app | Android 12+ (built and tuned for a Fairphone 6 on Android 16) | Kotlin, Jetpack Compose |
| [`midlet/`](midlet) – handset app | Sony Ericsson W800i (any MIDP 2.0 phone with JSR-82 Bluetooth) | Java ME (CLDC 1.1 / MIDP 2.0) |

```
 ┌──────────────── Android phone ────────────────┐            ┌──── W800i ─────┐
 │ WhatsApp / SMS ──notifications──► Listener ─┐ │            │                │
 │ Phone calls ──PHONE_STATE─────► CallControl ─┼─► Bluetooth │  W800 Companion│
 │                                             │ │  RFCOMM ◄──►  MIDlet        │
 │ reply / mark read / answer / reject ◄───────┘ │  (text     │  list, reply, │
 │                                               │  protocol) │  call screen  │
 └───────────────────────────────────────────────┘            └────────────────┘
```

## Features

* **Calls** – the W800i rings, vibrates and shows the caller's name and number.
  *Answer*, *Reject* and *Silence* from the W800i; *Hang up* during a call.
  Missed calls appear in the message list.
* **WhatsApp** (and WhatsApp Business) and **Signal** – the last messages of
  each chat, group sender names, **reply** with T9, **mark as read**, dismiss.
* **SMS** – from the default SMS app (e.g. Google Messages), with reply.
* **Readable chats** on the W800i: white background whatever the phone's theme,
  the other person's messages on the left, yours on the right, names in bold.
* **New messages** from the W800i: to WhatsApp and Signal chats (people and
  groups that ever messaged you, stored on the phone) and **SMS** to any contact, with your
  favourite contacts listed first. Chats without a direct link are finished
  with one tap on the phone.
* An **inbox per app** on the W800i: *Missed calls*, *WhatsApp*, *SMS* headers
  with unread counts, one line per chat with a small app icon; select a header
  to fold it.
* **English and Dutch**: both apps follow the language of their phone.
* Works **without a SIM card in the W800i** and keeps working after KPN turns
  off 2G: it only uses Bluetooth.
* Reconnects automatically; keep-alive detects when the W800i walks out of range.
* The Android app can **send the MIDlet to the W800i over Bluetooth**, so no
  cable or PC is needed to install it.

## Important limitations

* **Call audio stays on the Android phone** (or a headset connected to it).
  Android does not let normal apps access call audio, and the W800i cannot act
  as a Bluetooth headset for another phone. The W800i is a remote control and
  caller-ID display for calls. See [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md#why-no-call-audio).
* Replying works through the notification's own **inline reply** – the same
  mechanism smartwatches use. A new WhatsApp message goes out directly only
  while that chat's notification link is known; otherwise you finish it with a
  tap on the phone. SMS works for any contact.
  Scrolling back through a chat's history is not possible.
* Bluetooth range: roughly 10 m between the two phones.
* Emoji and other symbols the W800i font cannot draw are shown as `*`.

## Quick start

1. Build (or download from CI) the APK and install it on the Android phone.
2. Open **W800 Companion** and work through the setup checklist.
3. Pair the W800i with the phone, then use *Install the app on the W800i* to
   send the MIDlet over Bluetooth.
4. Start the MIDlet on the W800i, pick your phone, and press *Start* in the
   Android app.

The full walkthrough, including the Sony Ericsson menus and troubleshooting, is
in **[docs/SETUP.md](docs/SETUP.md)**.

## Building

Requirements: JDK 17 or newer and the Android SDK (platform 36). The MIDlet
toolchain (an old Eclipse compiler, ProGuard and the J2ME API stubs) is
downloaded from Maven Central by Gradle; no Sun Wireless Toolkit is needed.

```bash
./gradlew build          # everything: APK, MIDlet, unit tests, lint
./gradlew :app:assembleDebug     # → app/build/outputs/apk/debug/app-debug.apk
./gradlew :midlet:assemble       # → midlet/build/dist/W800Companion.jar + .jad
```

The APK always contains the freshly built MIDlet. More in
[docs/DEVELOPMENT.md](docs/DEVELOPMENT.md).

## Documentation

* [docs/SETUP.md](docs/SETUP.md) – installation and pairing, step by step
* [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) – how it works and why
* [docs/PROTOCOL.md](docs/PROTOCOL.md) – the Bluetooth wire protocol
* [docs/DEVELOPMENT.md](docs/DEVELOPMENT.md) – building, testing, UI preview

## Status

Both apps compile and their unit tests pass. The MIDlet UI has been tested in
MicroEmulator. **The Bluetooth link has not yet been tested on real hardware**
(a Fairphone 6 and a W800i) – see the checklist in
[docs/SETUP.md](docs/SETUP.md#first-test-checklist) and please report what
does and does not work.

## License

Copyright (C) 2026 Joey van der Bie

This program is free software: you can redistribute it and/or modify it under
the terms of the **GNU General Public License version 3** or (at your option)
any later version. See [LICENSE](LICENSE).

In short: anyone who distributes this app or a modified version of it must
make the full source code available under the same license.

"Sony Ericsson", "W800i" and "WhatsApp" are trademarks of their respective
owners. This project is not affiliated with them.
