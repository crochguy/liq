# LIQ

A full-screen camera app: rounded viewfinder with a yellow focus bracket, a live
scene-caption tile with an ON/OFF switch, and a dot-matrix light/shutter tile.
Kotlin, Jetpack Compose, CameraX, ML Kit (on-device).

## Controls

| Gesture | Action | Haptic |
|---|---|---|
| Tap viewfinder | Focus + exposure, bracket moves there | light tick |
| Pinch | Zoom (tick every 0.5x) | tick |
| Double tap | Flip front/back camera | double click |
| Tap dot-matrix tile | Shutter, saves to Pictures/LIQ | heavy click, then confirm |
| Volume up/down | Shutter | heavy click, then confirm |
| Tap ON/OFF bar | Live scene captions on/off | click |

The dot grid reacts to scene brightness and pulses on capture.

## Build on GitHub (no Android SDK needed on the phone)

From Termux, inside this folder:

```
bash publish.sh
```

This creates the repo, pushes, and tags `v1.0.0`. GitHub Actions builds the APK
and attaches `LIQ.apk` to the Release. Any push to `main` also produces a
downloadable build under Actions > Artifacts.

## Local build (PC with Android Studio / JDK 17)

```
gradle assembleRelease
```

The release APK is signed with the debug key so it installs directly.
Use your own keystore before publishing to the Play Store.
