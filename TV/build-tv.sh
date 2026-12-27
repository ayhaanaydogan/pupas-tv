#!/bin/zsh
# TV build: tests + signed release APK, compiled against the local core fork (../TV-Core).
# The signing password is read from the macOS Keychain (service tv-apk-keystore); never stored here.
set -euo pipefail
cd "${0:A:h}"
export JAVA_HOME="$(brew --prefix openjdk@21)/libexec/openjdk.jdk/Contents/Home"
export ANDROID_HOME="$HOME/Library/Android/sdk"
export KEYSTORE_FILE="$HOME/Documents/GitHub/Projeler/TV-signing/tv-release.jks" KEY_ALIAS=tv
export KEYSTORE_PASSWORD="$(security find-generic-password -s tv-apk-keystore -a tv-release -w)"
export KEY_PASSWORD="$KEYSTORE_PASSWORD"
export VERSION_NAME="${VERSION_NAME:-5.1.0-tv4}"
./gradlew --no-daemon -Powntv.corePath="$HOME/Documents/GitHub/Projeler/TV-Core" \
  :app:testStandardDebugUnitTest \
  --tests "tv.own.owntv.features.profiles.ProfileLaunchGateTest" \
  --tests "tv.own.owntv.features.movies.MacLibraryTest" \
  :app:assembleStandardRelease
echo "APK: $PWD/app/build/outputs/apk/standard/release/app-standard-release.apk"
