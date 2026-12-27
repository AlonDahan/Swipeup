#!/bin/bash
set -eu
export PATH="$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$PATH"
image="system-images;android-34;default;x86_64"
sdkmanager "emulator" "platform-tools" "$image" > build/sdk.log || { tail build/sdk.log; exit 1; }
echo no | avdmanager create avd --name smoke --package "$image"
sudo chmod 666 /dev/kvm
emulator -avd smoke -no-window -no-snapshot -no-audio -gpu swiftshader_indirect -no-boot-anim > build/emulator.log 2>&1 &
trap 'tail -20 build/emulator.log; adb -e emu kill || true' EXIT
timeout 200 adb -e wait-for-device
for i in {1..90}; do
  if [[ "$(adb -e shell getprop sys.boot_completed | tr -d '\r')" == 1 ]]; then break; fi
  sleep 2
done
adb -e shell wm size 1080x2160
adb -e shell wm density 360
adb -e shell input keyevent 82
adb -e install -g build/Swipeup.apk
python3 tests/emulator.py
