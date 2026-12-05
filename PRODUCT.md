# Product

<!-- impeccable:product-schema 1 -->

## Platform

android

## Product Purpose

Metronome keeps a steady practice tempo with sound and light. Set the BPM
directly or tap out a rhythm, then explicitly start playback.

## Capabilities and Constraints

- The large BPM readout doubles as the numeric editor. The lower part of the
  screen is a tap-tempo surface.
- Full-screen white flashes are enabled by default, require a first-use warning
  and acknowledgment, and can be turned off in Settings. The visual fallback
  is a small beat light; the audible beat is independent of the flash limit.
- The app is published on GitHub as a signed Android APK with the application
  ID `fyi.mllab.metronome`.
- Metronome, Lyrics, and Tuner are the bottom-navigation tools. Lyrics sheets,
  text zoom, and independent auto-scroll speed are saved locally on the device.
- Tuner detects chromatic pitches against a fixed A4 = 440 Hz reference,
  displays the note name and a five-second scrolling pitch history, with green
  for within ±3 cents and red outside that range. Live microphone audio is
  processed in memory on-device, never recorded or saved, and capture stops
  when the tuner leaves the foreground.

## Performance Requirements

- On the Huawei STK-LX3, cold-start time-to-usable p90 must be strictly under
  550 ms. Time-to-usable ends when the Start control becomes enabled after the
  click sample loads. Measure from the `am start -W` launch request through the
  app readiness marker, including ADB delivery overhead. Calculate p90 using
  the nearest-rank method.
