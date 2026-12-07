# Development

## Requirements

* JDK 17 or newer (the build has been run with JDK 21)
* Android SDK with platform 36 (`ANDROID_HOME`, or `sdk.dir` in `local.properties`)
* Internet access to Google Maven and Maven Central on the first build

## Common commands

```bash
./gradlew build                  # APK (debug + release), MIDlet, all tests, lint
./gradlew :app:assembleDebug     # app/build/outputs/apk/debug/app-debug.apk
./gradlew :app:testDebugUnitTest # Android unit tests
./gradlew :app:lintDebug         # report: app/build/reports/lint-results-debug.html
./gradlew :midlet:assemble       # midlet/build/dist/W800Companion.jar + .jad
./gradlew :midlet:test           # MIDlet codec tests (run on the desktop JVM)
```

Install on a connected phone: `./gradlew :app:installDebug`.

## Project layout

```
app/                    Android app (Kotlin, Compose)
  src/main/java/io/github/w800companion/
    protocol/           wire codec, message builders, handset text simplifier
    link/               BluetoothLink (RFCOMM server), CompanionService
    calls/              CallController
    notifications/      listener, extractor, store
    ui/                 MainActivity (setup screen)
  src/test/             unit tests
midlet/                 J2ME MIDlet
  src/main/java/w800companion/
  src/test/             codec tests (JUnit, desktop JVM)
  proguard.pro          shrinking + CLDC preverification
docs/                   documentation, protocol test vectors, screenshots
tools/midlet-preview/   run the MIDlet UI in MicroEmulator and screenshot it
```

## How the MIDlet is built

See the header of [`midlet/build.gradle.kts`](../midlet/build.gradle.kts):
ECJ 4.6.1 → jar with MIDlet manifest → ProGuard 6 (`-microedition`) → `.jad`.
The `midletDist` configuration exposes `midlet/build/dist`, and the app's
`bundleMidlet` task copies it into the APK assets (`assets/midlet/`).

MIDlet code must stay **CLDC 1.1 / Java 1.3** compatible: no generics,
autoboxing, enhanced `for`, `StringBuilder`, `String.split`, `String.format`,
collections other than `Vector`/`Hashtable`. The compiler only sees the CLDC,
MIDP and JSR-82 API jars, so using anything else fails the build.

## Previewing the MIDlet UI without a phone

```bash
./gradlew :midlet:assemble
tools/midlet-preview/run.sh            # screenshots in tools/midlet-preview/out/
```

`UiPreview` starts the real MIDlet in [MicroEmulator](https://github.com/barteo/microemu),
feeds it protocol lines (messages, an incoming call, a status pop-up) and saves
a screenshot of each screen. Without a display it uses `xvfb-run`. MicroEmulator
has no Bluetooth stack, so the MIDlet's own connection attempts fail with
"not JSR-82 implementation"; that is expected.

`docs/images/midlet-screens.png` is made from these screenshots.

## Translations (English, Dutch)

Both apps follow the language of their own phone; anything other than Dutch
falls back to English.

* **Android:** texts live in `app/src/main/res/values/strings.xml` (English) and
  `values-nl/strings.xml` (Dutch). Android Lint fails the build when a text has
  no Dutch translation (`MissingTranslation`). Confirmations sent to the W800i
  ("Reply sent", ...) come from these files too.
* **W800i:** texts are written in English as `T.t("...")`; `T.java` holds the
  Dutch table and picks it when `microedition.locale` starts with `nl`.
  `TranslationsTest` scans the sources and fails for any `T.t` text without a
  Dutch translation. Preview in Dutch with
  `java -Duser.language=nl -Duser.country=NL ...` (MicroEmulator takes the
  locale from the JVM).

## Changing the protocol

1. Describe the change in [PROTOCOL.md](PROTOCOL.md). Add new message types;
   both sides ignore types they do not know.
2. Android: builder in `protocol/Messages.kt`, parser case in `HandsetCommand.parse`,
   handling in `Hub.handle`.
3. MIDlet: `CompanionMidlet.handleLine` for incoming types, `link.send(...)` for
   outgoing ones.
4. Add encoded/decoded examples to `docs/protocol-test-vectors.txt`; both test
   suites pick them up automatically.

## Debugging on the phones

* Android: `adb logcat -s BluetoothLink CompanionService CallController Hub`
* The *Send test message* button exercises the full path to the W800i and back
  (replies to the test message are reported in the app's status card).
* On the W800i, errors are shown in the scrolling ticker of the main list.

## Versions

Versions live in [`gradle/libs.versions.toml`](../gradle/libs.versions.toml).
The Compose BOM is pinned to 2026.06.00: newer BOMs require compileSdk 37.
