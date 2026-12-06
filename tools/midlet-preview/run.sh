#!/usr/bin/env bash
# Preview the W800i MIDlet UI on a desktop, without a phone or Bluetooth.
#
#   ./gradlew :midlet:assemble
#   tools/midlet-preview/run.sh [output-dir]
#
# Uses the un-obfuscated MIDlet jar (midlet/build/tmp/midlet) so the driver
# can call the MIDlet's methods. Needs Java 17+ and, when there is no
# display (CI, SSH), xvfb-run.
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
root="$(cd "$here/../.." && pwd)"
out="${1:-$here/out}"
cache="$here/.cache"
mkdir -p "$cache"

maven=https://repo.maven.apache.org/maven2/org/microemu
for artifact in microemulator microemu-jsr-82; do
    jar="$cache/$artifact-2.0.4.jar"
    [ -f "$jar" ] || curl -sfL -o "$jar" "$maven/$artifact/2.0.4/$artifact-2.0.4.jar"
done

midlet_jar="$root/midlet/build/tmp/midlet/W800Companion-raw.jar"
if [ ! -f "$midlet_jar" ]; then
    echo "Build the MIDlet first: ./gradlew :midlet:assemble" >&2
    exit 1
fi

cp="$cache/microemulator-2.0.4.jar:$cache/microemu-jsr-82-2.0.4.jar:$midlet_jar"
javac -cp "$cp" -d "$cache/classes" "$here/UiPreview.java"

if [ -z "${DISPLAY:-}" ]; then
    xvfb-run -a -s "-screen 0 600x700x24" java -cp "$cache/classes:$cp" UiPreview "$out"
else
    java -cp "$cache/classes:$cp" UiPreview "$out"
fi
