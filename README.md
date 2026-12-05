# Metronome

A native Android metronome with an audible click, a visual beat, and tap tempo.

[Download the signed APK from GitHub Releases](https://github.com/mikeliddle/metronome-app/releases/latest) · Android 8.0 or later

- Tap the large BPM number to enter a tempo from 30 to 300 BPM, or tap repeatedly in the lower pad to set it by feel.
- Press **Start** to play. Playback stops when the app leaves the foreground.
- **Settings → Full-screen flash** controls the white pulse. It is on by default and requires acknowledgment before use. At faster tempos, when Android animations are disabled, or when the flash limit is reached, a small beat light replaces the white pulse. The click continues at the selected tempo.
- **Lyrics** stores multiple lyric sheets on-device. Select, create, edit, or delete sheets; pinch the lyrics to resize the text, and use the independent speed slider to control auto-scroll.
- **Tuner** detects chromatic pitches against a fixed A4 = 440 Hz reference, displays the note name, and plots a scrolling five-second pitch history with a note-and-octave axis that zooms to the visible pitches (green within ±3 cents of the nearest note; red outside it). Microphone samples are analyzed live in memory on-device and are never recorded or saved; listening stops when you leave the tuner.

Metronome works offline. It has no network permission or analytics and stores the tempo and flash preferences on the device.

## Development

Use JDK 17, Android SDK 36, and the Gradle wrapper. Run `./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug` (`gradlew.bat` on Windows). The debug app uses `fyi.mllab.metronome.debug` so it installs alongside the signed app.

### Measure Android launch time

With the debug app installed and an authorized Android device connected over ADB, run this from PowerShell:

```powershell
.\scripts\measure-launch-time.ps1
```

By default, the script measures 100 cold launches of `fyi.mllab.metronome.debug`. It force-stops the app before each launch, then times until the app reports that its **Start** control is enabled after the click sample loads. This app-side marker defines when the metronome can be started; one persistent logcat monitor minimizes observation overhead, though ADB launch and log delivery are included. The script also reports Android's separate `am start -W` `TotalTime`, plus mean, median, p90, p95, p99, minimum, maximum, and any failed attempts. Percentiles use the nearest-rank method. Use `-Count 5` for a short run, `-Serial <device-serial>` when multiple devices are connected, or `-Package <application-id>` to measure another installed build of this app.

## Releases

Update `versionName` and increment `versionCode` in `app/build.gradle`, then push an annotated `v<versionName>` tag pointing to a commit on `main`. Only repository administrators can create or change version tags. The release workflow checks the version, signs with the project key from the tag-only `release-signing` environment, verifies the APK, and publishes it alongside `SHA256SUMS.txt`. Keep the signing key backed up privately: installed release builds can only be updated with the same key.
