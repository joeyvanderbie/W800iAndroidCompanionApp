# Wire protocol (version 1)

The Android app and the W800i MIDlet talk over a single Bluetooth **RFCOMM**
(serial port) connection. The protocol is deliberately tiny and text based so
that it can be implemented with nothing more than CLDC 1.1 on a 2005 phone.

## Transport

| Item | Value |
|---|---|
| Bluetooth profile | RFCOMM / SPP-style stream socket |
| Server | Android phone (`listenUsingRfcommWithServiceRecord`) |
| Client | W800i MIDlet (JSR-82 `searchServices` + `Connector.open`) |
| Service UUID | `ea7d8d83-09a2-44c3-8b7d-d12b6f897e9d` (JSR-82 form `EA7D8D8309A244C38B7DD12B6F897E9D`) |
| Service name | `W800 Companion` |

Only devices that are **paired (bonded)** with the Android phone are accepted.
The RFCOMM channel number is assigned dynamically by Android, which is why the
MIDlet looks the service up by UUID (SDP) instead of hard-coding a channel. The
MIDlet caches the resulting `btspp://` URL and re-runs the SDP search when the
cached URL stops working.

## Framing

* Every message is **one line** of **UTF-8** text terminated by `\n` (LF, 0x0A).
* A line consists of **fields separated by `|`**. The first field is the
  message type.
* Field values are escaped so they can never contain a raw `|` or LF:

  | Character | Escaped as |
  |---|---|
  | `\` | `\\` |
  | `\|` | `\p` |
  | LF (newline) | `\n` |
  | CR | *(dropped)* |

  Any other `\x` sequence decodes to `x`.
* Receivers **ignore unknown message types** and extra trailing fields, so new
  messages can be added without breaking older builds.
* Maximum line length is 8192 bytes; the MIDlet drops longer lines.

## Messages: phone → handset (Android → W800i)

| Type | Fields | Meaning |
|---|---|---|
| `HELLO` | `version`, `phoneName` | Sent right after the connection is accepted. |
| `PING` | `token` | Keep-alive (every 25 s). The handset answers `PONG` with the same token. |
| `PONG` | `token` | Answer to a handset `PING`. |
| `CLEAR` | – | Forget all notifications; a full re-sync of `NOTIF` messages follows. |
| `NOTIF` | `id`, `app`, `title`, `text`, `flags`, `time`, `count`, `chat`, `date` | Add or replace notification `id`. |
| `REMOVE` | `id` | Notification `id` is gone (read / dismissed on the phone). |
| `CALL` | `state`, `number`, `name` | Phone call state changed. |
| `STATUS` | `message` | Short human readable result, e.g. `Reply sent`. Shown as a pop-up. |
| `FAVS` | `table` | Favourite contacts (★ in the phone's contacts app) for new SMS messages; rows `name TAB label TAB number`. Sent with every full sync. |
| `CHATS` | `table` | WhatsApp and Signal chats (app `WA`, `WAB` or `SIG`) a new message can be sent to, newest first (stored on the phone, at most 50); rows `id TAB app TAB title TAB link`, link `L` = sent directly, `P` = the phone shows a notification that opens WhatsApp with the text, the user taps Send there. Sent with every full sync and whenever the list changes. |
| `FOUND` | `token`, `table` | Answer to `FIND`: matching contacts, rows as in `FAVS` (at most 20). |

Field details:

* `id` – small decimal integer chosen by the phone, unique while the
  notification exists. Much shorter than Android notification keys.
* `app` – short tag shown on the handset: `WA` (WhatsApp), `WAB` (WhatsApp
  Business), `SIG` (Signal), `SMS`, `CALL` (missed call entries), `TEST`.
* `text` – may contain newlines (escaped as `\n`), e.g. the last few messages
  of a chat as `Sender: message` lines. Already simplified for the W800i font:
  emoji become `*`, typographic quotes/dashes become ASCII.
* `flags` – a string of single-letter flags:
  * `R` – can be replied to (`REPLY` will work)
  * `M` – can be marked as read (`READ` will work)
  * `N` – a new message: the handset should pop up, vibrate and beep. Only set
    when the newest message is newer than the one already alerted for that chat
    and at most 10 minutes old, so messaging apps re-posting their
    notifications (and re-syncs) never make the handset pop up. The handset
    also ignores `N` when the content is identical to what it already has.
* `time` – display time, `HH:mm`, in the phone's time zone.
* `count` – number of unread messages in this chat: the messages after our own
  last message, so `0` right after replying. Shown as `Anna (2)` and summed in
  the inbox headers. *Added in app 1.0.3 / MIDlet 1.1.0*; a handset that gets
  no `count` field assumes `1`, and older handsets ignore it.
* `chat` – the same messages with their sender, for the handset's chat view
  (left/right bubbles): one message per line (escaped `\n`), each line
  `who TAB sender TAB text`, where `who` is `m` for our own messages and `o`
  for everyone else. Newlines and tabs inside a message become spaces.
  Messages are sent in full; at most 3000 characters, oldest messages dropped
  first (only a single longer message is cut). A notification without a
  conversation is sent as one message with its full text. *Added in app 1.2.0 /
  MIDlet 1.4.0*; a handset without it shows the `text` lines as messages from
  `title`.
* `date` – date and time for the chat header, like the W800i's own SMS screen:
  `dd-MMM-yy HH:mm` in English, e.g. `07-Dec-26 08:42`. *Added in app 1.3.0 /
  MIDlet 1.5.0*; without it the handset shows `time`.
* Maximum line length for `NOTIF` is 8192 bytes (MIDlet 1.4.0+).
* `state` (for `CALL`) – one of
  * `RINGING` – incoming call ringing on the phone
  * `ACTIVE` – a call is in progress (answered or outgoing)
  * `IDLE` – no call
  `number` and `name` may be empty when unknown. A missed call additionally
  produces a `NOTIF` with app `CALL`.

## Messages: handset → phone (W800i → Android)

| Type | Fields | Meaning |
|---|---|---|
| `HELLO` | `version`, `handsetName` | Sent right after connecting (`handsetName` is `microedition.platform`). |
| `PING` / `PONG` | `token` | Keep-alive, as above. The handset pings every 30 s too (MIDlet 1.6.1+): the phone's own pings stall while Android sleeps with the screen off, but incoming Bluetooth data wakes it, so it always answers. |
| `SYNC` | – | Ask for `CLEAR` + full re-sync. |
| `ANSWER` | – | Answer the ringing call (audio stays on the Android phone / its headset). |
| `REJECT` | – | Reject the ringing call or hang up the active call. |
| `SILENCE` | – | Mute the ringer of the current incoming call. |
| `REPLY` | `id`, `text` | Send `text` through the notification's inline-reply action. |
| `READ` | `id` | Trigger the notification's "mark as read" action. |
| `DISMISS` | `id` | Dismiss the notification on the phone. |
| `FIND` | `token`, `query` | Search the phone's contacts (name or number); answered with `FOUND` carrying the same token. |
| `SEND` | `CHAT`, `chatId`, `text` | New WhatsApp message to a recent chat from `CHATS`. |
| `SEND` | `SMS`, `number`, `text` | New SMS from the phone's own number. |

### Tables

`FAVS`, `FOUND` and `CHATS` carry a small table in one field: rows separated by
LF (escaped `\n` on the wire), columns by TAB. Tabs and newlines inside values
are replaced by spaces.

### WhatsApp chats: direct or "finish on the phone"

WhatsApp offers no way for other apps to send messages. The phone stores every
chat (people and groups) that messaged us, across restarts. A message is sent
directly through the inline-reply action of the chat's last notification when
that link is still known (`L`); Android cannot store these links, so after a
restart, or for an old chat, the phone shows a notification instead (`P`):
tapping it opens WhatsApp with the text typed in (people by their WhatsApp
number from the contacts, groups through WhatsApp's chat picker).

## Example session

```
→ = phone to handset, ← = handset to phone

→ HELLO|1|Fairphone 6
← HELLO|1|SonyEricssonW800i/R1BD001
→ CLEAR
→ NOTIF|3|WA|Anna|Hoi!\nBel je straks?|RM|14:02|2|o	Anna	Hoi!\no	Anna	Bel je straks?
→ CALL|IDLE||
→ NOTIF|4|WA|Family|Piet: Etenstijd \p 18:00|RMN|14:05|1
← REPLY|4|Ben onderweg
→ STATUS|Reply sent
→ CALL|RINGING|+31612345678|Anna
← ANSWER
→ CALL|ACTIVE|+31612345678|Anna
→ CALL|IDLE||
→ PING|17
← PONG|17
```

## Test vectors

`docs/protocol-test-vectors.txt` contains encoded/decoded pairs. Both the
Kotlin unit tests (`app/src/test`) and the MIDlet codec test (`midlet/src/test`)
run against this file, so the two implementations cannot drift apart.
