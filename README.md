# LIQ

A full-screen camera app: rounded viewfinder with a yellow focus bracket, a live
scene-caption tile with an ON/OFF switch, and a dot-matrix light/shutter tile.
Kotlin, Jetpack Compose, CameraX, ML Kit (on-device).

## Controls

| Gesture | Action | Haptic |
|---|---|---|
| Tap viewfinder | Focus + exposure, bracket glides there with a ripple | tick |
| Pinch | Zoom (tick every 0.5x) | tick |
| Double tap | Flip front/back camera (3D card flip) | double click |
| Tap dot-matrix tile | Shutter (or start the self-timer) | heavy click, then confirm |
| Hold dot-matrix tile | Burst of 5 photos | heavy / click, then confirm |
| Volume up/down | Shutter | same as above |
| Tap the yellow tile's handle | Show / hide control chips | tick |
| Tap the ON/OFF bar | Live scene captions on/off | click |

### Control chips
FLASH (off / auto / on), TIMER (off / 3s / 10s), GRID (rule of thirds),
TORCH, EV (exposure -2 to +2).
Tap the shutter again during a countdown to cancel it.

### Animations
- Shutter: blades close and open, white flash, viewfinder punch, dots ripple,
  and the captured frame shrinks and flies into the dot tile.
- Self-timer: big countdown digits, dots kick each second, rising haptic buzz at zero.
- Every button springs down when pressed; chips slide up with a bounce.

Photos are saved to Pictures/LIQ.

## Build on GitHub (no Android SDK needed on the phone)

First time, from Termux inside this folder:

```
bash publish.sh
```

For later updates:

```
bash update.sh v1.1.0
```

GitHub Actions builds the APK and attaches `LIQ.apk` to the Release.
Any push to `main` also produces a downloadable build under Actions > Artifacts.

## Local build (PC with JDK 17)

```
gradle assembleRelease
```

The release APK is signed with the debug key so it installs directly.
Use your own keystore before publishing to the Play Store.
