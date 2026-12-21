#!/data/data/com.termux/files/usr/bin/bash
set -e

echo "=== Forge3D Termux Android Build Helper ==="
echo "Checking Java & Gradle..."
java -version
if ! command -v gradle >/dev/null 2>&1; then
  echo "Installing gradle & openjdk-17..."
  pkg update -y && pkg install -y openjdk-17 gradle cmake
fi

if [ -z "$ANDROID_HOME" ]; then
  echo "NOTE: Set ANDROID_HOME to your Android SDK + NDK path in Termux."
  echo "Example: export ANDROID_HOME=$HOME/android-sdk"
  echo "Or push this repo to GitHub to build the APK automatically via GitHub Actions!"
  exit 1
fi

gradle assembleDebug --no-daemon
echo "Build complete! APK location:"
echo "app/build/outputs/apk/debug/app-debug.apk"
