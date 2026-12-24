# GrailLapse — Holy Grail Timelapse & 60fps Studio

Standalone Android app in **Kotlin + Jetpack Compose + Camera2 API + OpenGL ES 3.0 + MediaCodec**, built for **Day ↔ Sunset ↔ Night ↔ Sunrise (Holy Grail)** timelapses with Velocity Lapse-style **60fps** on-device post-processing.

## Key Features
- **Manual Camera2 Lock**: `AE_MODE_OFF`, `AF_MODE_OFF`, `AWB_LOCK`, live `YUV_420_888` trimmed-mean luminance metering (drops top/bottom 15% outliers like car headlights), multi-lens selector, optional DNG RAW capture.
- **Holy Grail Closed-Loop Ramping (`HolyGrailRampEngine`)**:
  - EMA luminance smoothing + `±0.30 EV` hysteresis deadband + 3-frame confirmation + max `1/3 EV` step.
  - **SUNSET (`D→N`)**: slows shutter first up to user cap, then raises ISO.
  - **SUNRISE (`N→D`)**: lowers ISO first down to base ISO, then speeds up shutter.
  - Live `±1/3 EV` nudge during capture without pausing.
- **Zero-Drift Engine**: monotonic `SystemClock.elapsedRealtime()` absolute-deadline scheduler, auto-stretch guard when exposure exceeds interval, Foreground Service (`camera|dataSync`) + `PARTIAL_WAKE_LOCK`, auto safe-stop on battery `< 5%` or storage `< 250 MB`.
- **OpenGL ES 3.0 Export Studio (`VideoExporter60`)**:
  - Deflicker rolling median + Gaussian curve from `telemetry.csv`.
  - Velocity Lapse-style **Motion Blur Trails** (ping-pong FBO frame blending `0..92%`).
  - Speed ramp curves (Linear, Ease In-Out, Fast Middle, Custom).
  - Color grade shaders (exposure trim, contrast, warmth/WB, sharpen, vignette), aspect crop (`16:9` / `9:16` / Original), optional Ken Burns zoom.
  - Hardware `MediaCodec` (`H.264` / `HEVC`) + `MediaMuxer` → **24 / 30 / 60 fps**, **1080p / 4K**, saved directly to Gallery (`Movies/GrailLapse`).

## Build APK via GitHub Actions
1. Create a new GitHub repo named `GrailLapse`.
2. Push this folder:
```bash
git init
git add .
git commit -m "feat: initial GrailLapse Android app"
git branch -M main
git remote add origin https://github.com/Roshan0746/GrailLapse.git
git push -u origin main
```
3. Open **Actions → Build GrailLapse APK** on GitHub and download `GrailLapse-debug-apk` or `GrailLapse-release-apk`.

## Requirements
- Min SDK: 26 (Android 8.0) | Target/Compile SDK: 35 | JDK 17 | Gradle 8.10.2
- Zero FFmpeg binary bloat (100% native Android Camera2 / GLES 3.0 / MediaCodec).
