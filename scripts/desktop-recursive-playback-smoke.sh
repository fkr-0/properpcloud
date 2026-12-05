#!/usr/bin/env bash
# Build the test and app in the pinned container, then use real host mpv.
set -euo pipefail
cd "$(dirname "$0")/.."
command -v mpv >/dev/null
command -v dbus-run-session >/dev/null
java_home="${DESKTOP_JAVA_HOME:-/opt/android-studio/jbr}"
test -x "$java_home/bin/java"
bash scripts/docker-run.sh --offline --no-configuration-cache :desktop-app:testClasses :desktop-app:createDistributable
cache="${PROPERPCLOUD_GRADLE_CACHE:-$PWD/.cache/gradle}/caches/modules-2/files-2.1"
junit="$(find "$cache/junit/junit/4.13.2" -name 'junit-4.13.2.jar' -print -quit)"
hamcrest="$(find "$cache/org.hamcrest/hamcrest-core/1.3" -name 'hamcrest-core-1.3.jar' -print -quit)"
test -f "$junit" && test -f "$hamcrest"
app="$PWD/desktop-app/build/compose/binaries/main/app/properpcloud/lib/app"
test -d "$app"
classes="$PWD/desktop-app/build/classes/kotlin/test"
dbus-run-session -- "$java_home/bin/java" -Djava.awt.headless=true -Dproperpcloud.realMpvSmoke=true \
  -cp "$classes:$app/*:$junit:$hamcrest" org.junit.runner.JUnitCore \
  dev.fkr.properpcloud.desktop.DesktopRecursivePlaybackSmokeTest
