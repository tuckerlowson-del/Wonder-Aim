# Wonder Aim

**Wonder Studios · Android · Open source**

Wonder Aim is a free Android controller companion focused on a preconfigured **Garena Free Fire (regular) + PlayStation DualShock 4** profile.

> **Compatibility notice:** Android does not expose a universal privileged multi-touch injection API to ordinary apps. This project uses the public AccessibilityService gesture API. Continuous left-stick movement, right-stick camera, and held R2 fire are composed as multiple strokes inside a single GestureDescription so they do not cancel one another. This is still subject to Android Accessibility limits and is not equivalent to root/Shizuku-level InputManager or evdev injection. Calibrate the HUD markers against your actual Free Fire layout.

## Current status (v0.2.0)

- DualShock 4 / generic gamepad detection and disconnection handling
- Ready-to-use Free Fire button map (R2 = only fire, hold-to-fire)
- Multi-stroke simultaneous move + look + fire
- Configurable dead zone and stick sensitivity
- Draggable HUD editor + percentage-based coordinates (scales across resolutions)
- Live controller status, vibration test, diagnostics screen
- minSdk 26 (Android 8.0) – motion events for full analogue on Android 14+
- GitHub Actions debug APK build

## Requirements

- Android 8.0 (API 26) or newer
- Bluetooth or USB DualShock 4 (or compatible gamepad)
- Accessibility service enabled by the user
- Free Fire (regular) installed separately

## Build / APK

Open in Android Studio or push to main – the workflow builds and uploads `app-debug.apk` as artifact `wonder-aim-debug`.

## Default mapping

| DualShock 4 | Action |
|---|---|
| R2 | Fire (hold) |
| L1 | Aim |
| Left stick | Movement |
| Right stick | Camera / look |
| R1 | Next weapon |
| L2 | Previous weapon |
| ✕ (Cross) | Jump |
| ○ (Circle) | Crouch |
| □ (Square) | Reload / interact |
| △ (Triangle) | Weapon / tool mode |

## Fair-play note

Wonder Aim performs only controller → touchscreen mapping. It does not implement aimbot, target lock, wallhack, memory reading, or anti-cheat bypass. Check Garena rules before use.

## License

MIT. See [LICENSE](LICENSE).
