#!/usr/bin/env bash
# Starts an emulated phone without a window, and returns once it can be used. Needs ANDROID_HOME and a machine with KVM.
#
# Usage: start-emulator.sh [API level] [log file]
#
# EMULATOR_GPU says what draws. The older swiftshader_indirect crashes along with the whole phone on what Compose draws now.

set -euo pipefail

api_level=${1:-36}
log_file=${2:-emulator.log}
image="system-images;android-${api_level};google_apis;x86_64"
adb="${ANDROID_HOME}/platform-tools/adb"
emulator="${ANDROID_HOME}/emulator/emulator"
tools="${ANDROID_HOME}/cmdline-tools/latest/bin"
# The tools and the emulator look in different places otherwise, on machines that set XDG_CONFIG_HOME.
export ANDROID_AVD_HOME="${ANDROID_AVD_HOME:-${HOME}/.android/avd}"
mkdir -p "${ANDROID_AVD_HOME}"

"${tools}/sdkmanager" --install emulator platform-tools "${image}" > /dev/null
echo no | "${tools}/avdmanager" create avd --force --name phone --device pixel_7 --package "${image}"
"${emulator}" -accel-check || true

nohup "${emulator}" -avd phone -memory 6144 -cores 4 -no-window -no-audio -no-boot-anim -no-snapshot \
    -gpu "${EMULATOR_GPU:-swangle_indirect}" -camera-back emulated -camera-front emulated > "${log_file}" 2>&1 &
emulator_process=$!

deadline=$((SECONDS + 600))
until [[ "$(timeout 20 "${adb}" shell getprop sys.boot_completed 2> /dev/null | tr -d '\r')" == 1 ]]; do
    if ! kill -0 "${emulator_process}" 2> /dev/null || ((SECONDS > deadline)); then
        echo "The phone did not start:" >&2
        tail -n 60 "${log_file}" >&2
        exit 1
    fi
    sleep 3
done

"${adb}" shell settings put global window_animation_scale 0
"${adb}" shell settings put global transition_animation_scale 0
"${adb}" shell settings put secure long_press_timeout 800
# The phone is slow, and a dialog about another application that does not respond would cover the browser.
"${adb}" shell settings put global hide_error_dialogs 1
"${adb}" shell am force-stop com.google.android.apps.nexuslauncher
echo "The phone runs Android $("${adb}" shell getprop ro.build.version.release)"
