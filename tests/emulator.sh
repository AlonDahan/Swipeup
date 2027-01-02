#!/bin/bash
set -eu
export PATH="$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$PATH"
image="system-images;android-34;default;x86_64"
sdkmanager "emulator" "platform-tools" "$image" > build/sdk.log || { tail build/sdk.log; exit 1; }
export ANDROID_USER_HOME="$HOME/.android"
export ANDROID_AVD_HOME="$ANDROID_USER_HOME/avd"
mkdir -p "$ANDROID_AVD_HOME"
echo no | avdmanager create avd --name smoke --package "$image" --path "$ANDROID_AVD_HOME/smoke.avd"
test -f "$ANDROID_AVD_HOME/smoke.avd/config.ini"
printf 'avd.ini.encoding=UTF-8\npath=%s/smoke.avd\ntarget=android-34\n' "$ANDROID_AVD_HOME" > "$ANDROID_AVD_HOME/smoke.ini"
emulator -list-avds | grep -x smoke
# Configure the display at boot to avoid live graphics surface resizing.
config="$ANDROID_AVD_HOME/smoke.avd/config.ini"
sed -i '/^hw.lcd\./d' "$config"
if [[ "${1:-emulator}" == banners ]]; then
  # Render at the recording resolution for smoother motion on software graphics.
  printf 'hw.lcd.width=540\nhw.lcd.height=1080\nhw.lcd.density=210\n' >> "$config"
else
  printf 'hw.lcd.width=1080\nhw.lcd.height=2160\nhw.lcd.density=420\n' >> "$config"
fi
sudo chmod 666 /dev/kvm
# Keep rendering in the guest. Host graphics translation can crash on ColorBuffer release in headless CI.
emulator -avd smoke -no-window -no-snapshot -no-audio -gpu off -feature -Vulkan -memory 3072 -no-boot-anim > build/emulator.log 2>&1 &
trap 'tail -20 build/emulator.log; adb -e emu kill || true' EXIT
sleep 3
kill -0 $!
timeout 90 adb -e wait-for-device
for i in {1..90}; do
  if [[ "$(adb -e shell getprop sys.boot_completed | tr -d '\r')" == 1 ]]; then break; fi
  sleep 2
done
adb -e shell input keyevent 82
for animation in window_animation_scale transition_animation_scale animator_duration_scale; do
  adb -e shell settings put global "$animation" 0
done
initial=build/Swipeup.apk
if test -f build/previous/build/Swipeup.apk; then initial=build/previous/build/Swipeup.apk; fi
adb -e install -g "$initial"
python3 "tests/${1:-emulator}.py"
