#!/usr/bin/env bash
set -euo pipefail

sdk="$RUNNER_TEMP/metronome-android-sdk"
archive="$(mktemp)"
trap 'rm -f -- "$archive"' EXIT

curl --fail --silent --show-error --location --retry 3 \
    'https://dl.google.com/android/repository/commandlinetools-linux-13114758_latest.zip' \
    --output "$archive"
printf '7ec965280a073311c339e571cd5de778b9975026cfcbe79f2b1cdcb1e15317ee  %s\n' "$archive" | sha256sum --check
mkdir -p "$sdk/cmdline-tools"
unzip -q "$archive" -d "$sdk/cmdline-tools"
mv "$sdk/cmdline-tools/cmdline-tools" "$sdk/cmdline-tools/latest"

export ANDROID_HOME="$sdk"
sdkmanager="$sdk/cmdline-tools/latest/bin/sdkmanager"
(set +o pipefail; yes | "$sdkmanager" --licenses)
"$sdkmanager" 'platforms;android-36' 'build-tools;35.0.0'
printf 'ANDROID_HOME=%s\nANDROID_SDK_ROOT=%s\n' "$sdk" "$sdk" >> "$GITHUB_ENV"
