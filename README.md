# Dotboard

A premium, privacy-first Android keyboard (IME) inspired by Nothing OS: monochrome surfaces, dot-matrix accents, restrained red, satisfying clicks and taps, a clipboard strip and a dedicated Paste button. English and Georgian.

Tested on a Nothing phone (model A001T, Android 16 / API 36, 1080×2392 @ 420 dpi, 3-button navigation).

## Screenshots

Captured on the Nothing phone. Clipboard previews are pixelated for privacy.

| Nothing Dark | Nothing Light | OLED Black |
|---|---|---|
| ![](docs/screenshots/nothing-dark.png) | ![](docs/screenshots/nothing-light.png) | ![](docs/screenshots/oled-black.png) |
| **Soft Gray** | **Tactile** | **Christmas** |
| ![](docs/screenshots/soft-gray.png) | ![](docs/screenshots/tactile.png) | ![](docs/screenshots/christmas.png) |
| **RGB Wave** | **RGB Wave, key press ripple** | **Settings** |
| ![](docs/screenshots/rgb-wave.png) | ![](docs/screenshots/rgb-wave-ripple.png) | ![](docs/screenshots/settings.png) |

## Features

- Full QWERTY IME built on `InputMethodService`: letters, Shift, caps lock (double-tap or long-press Shift), chorded Shift, Backspace with long-press repeat, space, editor-aware Enter (Go / Search / Send / Next / Done / Previous / custom label / newline), two symbol pages, number pad, phone pad.
- **English and Georgian.** Georgian uses the standard Georgian QWERTY mapping; Shift on W R T S J Z C gives ჭ ღ თ შ ჟ ძ ჩ, so all 33 letters are reachable. Lari ₾ on the symbols page, and „“ quotes. Tap 🌐 to switch language; long-press 🌐 or the space bar for the system keyboard picker.
- Long-press alternatives (digits on the top row, accents, punctuation, Georgian letters) with a slide-to-select panel; key preview pop-ups (never in password fields).
- **11 themes:** Nothing Dark, Nothing Light, OLED Black, Soft Gray, Tactile, Tactile Dark, ThinkPad (with a working red TrackPoint), RGB Wave, Spectrum, Neon and Christmas. Switching crossfades instantly while the keyboard is open.
- **Realistic keys:** an on/off switch that gives any theme 3D keycaps.
- **RGB lighting (AULA-style):** Off, Static, Spectrum, Wave and Breathing, with your own colour, speed and brightness, plus a reactive ripple on key press.
- **TrackPoint (ThinkPad theme):** push the red nub between G, H and B to move the cursor; push harder to move faster. With Shift on, it selects text.
- **Emoji keyboard:** long-press comma. It has categories, a Recent tab and flags, and a choice of System or **Fluent 3D** emoji style (Microsoft, MIT licence; only the picker changes, since apps show the phone's own emoji).
- **Selection actions:** when text is selected, the toolbar shows Select all · Cut · Paste · Copy.
- **6 sound profiles:** Soft, Crisp, Thock, Typewriter, Bubble and Wood. All are original sounds synthesized by `tools/generate_sounds.py`, played through a preloaded `SoundPool`, with a volume slider and loudness-matched profiles.
- **Haptics:** platform `KEYBOARD_TAP`, which follows the system touch-feedback setting.
- **Clipboard strip** (latest clip, tap to paste, × to hide) and a **Paste button**, each independently switchable.
- Auto-capitalisation (off by default), double-space period and key pop-up toggles.
- **No permissions at all:** no INTERNET, no analytics, no account. Settings are excluded from cloud backup.

## Build

Requirements: JDK 17 and the Android SDK (platform 36, build-tools 36). On this machine they live in `~/Android/jdk/jdk-17.0.21+9` and `~/Android/Sdk`.

```bash
export JAVA_HOME=~/Android/jdk/jdk-17.0.21+9
./gradlew assembleDebug testDebugUnitTest lintDebug
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`. The project also opens directly in Android Studio.

## Install

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Or copy the APK to the phone and open it; you'll need to allow installs from that source.

## Enable and select the keyboard

1. Open **Dotboard** from the launcher.
2. Under *Get started*, tap **Enable**. This opens *Settings → System → Keyboard → On-screen keyboard → Manage keyboards*; turn on **Dotboard** and accept Android's standard warning.
3. Back in Dotboard, tap **Choose** and pick **Dotboard**.

Over ADB you can instead run:

```bash
adb shell ime enable dev.dotboard/.ime.DotboardIme
```

```bash
adb shell ime set dev.dotboard/.ime.DotboardIme
```

## Settings

Open the Dotboard app from the launcher, or long-press **?123** on the keyboard.

## Switch back to Gboard

Long-press the space bar or 🌐, then choose Gboard. Alternatively use *Settings → System → Keyboard*, or run:

```bash
adb shell ime set com.google.android.inputmethod.latin/com.android.inputmethod.latin.LatinIME
```

## Project layout

```
app/src/main/java/dev/dotboard/
  ime/        DotboardIme (InputMethodService), EditorMode (EditorInfo decoding), TextOps
  keyboard/   KeyboardView (rendering + touch), Layouts (EN/KA/symbols/num), ShiftState,
              KeyPopups, Icons, KeyboardTokens (design tokens), DotFont
  feedback/   SoundEngine + SoundProfile, HapticEngine
  clipboard/  ClipboardController, ToolbarView (strip + Paste)
  theme/      KeyboardTheme + Themes (colour tokens), KeyboardBackground
  settings/   SettingsActivity, SettingsScreen (Compose M3), SettingsRepository (DataStore)
tools/generate_sounds.py   original click synthesiser (regenerates res/raw)
```

## Known limitations

- No word suggestions or autocorrect, swipe typing, emoji panel or clipboard history. All of these are intentionally out of scope for v1.
- TrackPoint cursor movement and the selection toolbar are implemented but were not fully verified on the device; the phone went back to the home screen mid-test.
- Landscape layout is implemented (shorter rows, side cutout padding) but was **not** tested on the device, because rotating requires changing a system setting.
- On light themes Android 16 draws its own faint contrast tint behind the navigation buttons. Disabling it made the IME window extend under the nav bar, so it's left on.
- Georgian is offered inside Dotboard rather than as separate system "subtypes", so Android's language settings show Dotboard without languages.
- Sounds follow the ringer: silent or vibrate mode mutes clicks. The system "touch sounds" switch is not used, matching Gboard's behaviour.
- `minSdk` 26. On Android 8.x (API 26–27) the Tactile theme renders without its soft cast shadow.
