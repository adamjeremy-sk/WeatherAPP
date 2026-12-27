#!/bin/bash
# Makes a fresh cloud workspace able to build and test the app. Run it once from the clone:
#   git clone https://github.com/adamjeremy-sk/WeatherAPP /home/claude/weatherapp && bash /home/claude/weatherapp/docs/tools/cloud-workspace/setup.sh
# Only for the Orchestrator's workspace, never for Adam's computer. It holds no key: the build gets a placeholder.
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd)
base=/home/claude
sdk=$base/android-sdk
mkdir -p "$base/sdkdl" "$base/copies" "$sdk/platforms" "$sdk/build-tools" "$sdk/licenses" /root/.gradle/init.d

fetch() { # address, file, SHA-1
  [ -f "$2" ] || curl -fsSL --retry 3 -o "$2" "$1"
  echo "$3  $2" | sha1sum -c -
}
google=https://dl.google.com/android/repository
fetch $google/platform-37.0_r02.zip "$base/sdkdl/p.zip" ed8ebf7f8822a4de5686d427f237d2fa30ff7410
fetch $google/build-tools_r36_linux.zip "$base/sdkdl/b.zip" b0b6376977657e8ad9b969bacf4093601da2c6fb
[ -d "$sdk/platforms/android-37.0" ] || unzip -q "$base/sdkdl/p.zip" -d "$sdk/platforms"
if [ ! -d "$sdk/build-tools/36.0.0" ]; then
  unzip -q "$base/sdkdl/b.zip" -d "$base/sdkdl/b" && mv "$base/sdkdl/b/android-16" "$sdk/build-tools/36.0.0"
fi
# The zips have no package.xml; without one Gradle asks for the licence again
cp "$here/platform-37.0.package.xml" "$sdk/platforms/android-37.0/package.xml"
cp "$here/build-tools-36.0.0.package.xml" "$sdk/build-tools/36.0.0/package.xml"
printf '\n24333f8a63b6825ea9c5514f83c2829b004d1fee' > "$sdk/licenses/android-sdk-license"

# Maven Central answers 404 or 429 here at times: its mirror at Google instead
cp "$here/central-mirror.init.gradle.kts" /root/.gradle/init.d/
grep -qs METEOGATE_API_KEY /root/.gradle/gradle.properties || echo 'METEOGATE_API_KEY=placeholder' >> /root/.gradle/gradle.properties
rob=org/robolectric/android-all-instrumented/14-robolectric-10818077-i7
mkdir -p "$HOME/.m2/repository/$rob"
for end in jar pom; do
  file=android-all-instrumented-14-robolectric-10818077-i7.$end
  sum=$(curl -fsSL "https://maven-central.storage-download.googleapis.com/maven2/$rob/$file.sha1" | cut -c1-40)
  fetch "https://maven-central.storage-download.googleapis.com/maven2/$rob/$file" "$HOME/.m2/repository/$rob/$file" "$sum"
done

install -m 755 "$here/gw" "$here/gwclean" "$here/gwtime" "$base/"
cp "$here/testtime.init.gradle.kts" "$base/"
# For gwtime: a library that shifts the clock of one process
if [ ! -d "$base/faketime" ]; then
  pip download -q --no-deps -d "$base/sdkdl" libfaketime==3.0.1 && unzip -q "$base/sdkdl/libfaketime-3.0.1-py3-none-any.whl" -d "$base/faketime"
fi
echo "Ready. Baseline: cd $base/weatherapp && $base/gw :app:assembleDebug :app:testDebugUnitTest spotlessCheck (about 13 minutes the first time)"
