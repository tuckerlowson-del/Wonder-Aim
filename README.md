# Wonder Aim

**Wonder Studios · Android · Open source**

Wonder Aim is a free Android controller companion prototype focused on a preconfigured **Free Fire + PlayStation DualShock 4** button profile.

> **Compatibility notice:** Android does not expose a universal way for an ordinary app to translate every gamepad axis into touch input in every game. This prototype uses Android's AccessibilityService gesture API for mapped button taps. It does not yet provide continuous left-stick movement or right-stick camera control, and the starter coordinates may need calibration for your Free Fire HUD. It is not represented as a fully working Fortnite-style mapper until tested on real devices.

## Current prototype

- Detects connected Android game controllers.
- Includes a starter Free Fire button profile for DualShock 4.
- Maps supported controller buttons to configurable screen tap coordinates.
- Uses Android's built-in Accessibility settings; no root, paid activation, account, or proprietary activation server.
- Dark gaming dashboard built with Jetpack Compose.
- Includes a GitHub Actions Android debug-build workflow.

## Requirements

- Android 8.0 (API 26) or newer.
- Bluetooth or USB gamepad recognized by Android.
- Android accessibility service enabled manually by the user.
- Free Fire installed separately.

## Build

Open the project in Android Studio (Hedgehog or newer) and let Gradle sync, then build the **app** debug variant.

Or use the included GitHub Actions workflow to build the debug APK. The workflow uploads the debug APK as an artifact.

## Setup on the tablet

1. Install the debug APK.
2. Pair the DualShock 4 in Android Bluetooth settings.
3. Open Wonder Aim and confirm the controller appears.
4. Open **Enable mapper** and enable Wonder Aim under Android Accessibility.
5. Start Free Fire in landscape.
6. Test each mapped button in Training mode. Adjust the profile coordinates to match your own HUD before relying on it.

## Default starter mapping

| DualShock 4 | Android gamepad key | Default action |
|---|---|---|
| Cross | BUTTON_A | Jump |
| Circle | BUTTON_B | Crouch |
| Square | BUTTON_X | Reload |
| Triangle | BUTTON_Y | Switch weapon |
| L1 | BUTTON_L1 | Utility |
| R1 | BUTTON_R1 | Alternate action |
| L2 | BUTTON_L2 | Scope |
| R2 | BUTTON_R2 | Fire |

The default tap positions are only a starting template. Free Fire HUD layouts, aspect ratios, and button locations vary.

## Important limitations and fair-play note

- The prototype maps discrete button presses only. Analog stick movement and camera aiming are not implemented.
- Accessibility-based input automation may be restricted by a game's terms or anti-cheat rules. Check Garena's current rules before use. Wonder Aim does not bypass anti-cheat, modify Free Fire, read game memory, or automate gameplay decisions.
- Android accessibility permissions are powerful. Enable the service only if you understand and trust the app. The service does not collect or transmit data.

## License

MIT. See [LICENSE](LICENSE).
