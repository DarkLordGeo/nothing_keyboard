# Research notes

## Environment (inspected 2026-11-30)

| Item | Finding |
|---|---|
| Host | Ubuntu 26.04, x86_64, 16 cores, 14 GiB RAM, 267 GB free |
| JDK | Temurin 17.0.21 at `~/Android/jdk` (no system Java on PATH) |
| Android SDK | `~/Android/Sdk`: cmdline-tools 19, platform-tools. **Installed for this project:** platforms 35 and 36, build-tools 35.0.0 and 36.0.0 |
| Gradle / Kotlin / Studio | No system Gradle, Kotlin or Android Studio. Gradle 8.14.3 is fetched by the wrapper; Kotlin comes from the Gradle plugin |
| ADB devices | Nothing phone A001T, Android 16 (API 36), arm64-v8a, 1080×2392 @ 420 dpi, 3-button navigation. Gboard was the default keyboard. System touch sounds were off and touch haptics on |
| Emulators | None |
| Claude Code skills | No Android, Kotlin, Gradle, mobile-design or UI-testing skills are installed. `frontend-design`, `mobile-android-design`, `ui-ux-pro-max` and `design-engineering` were requested but are not available. Testing used ADB, `uiautomator dump` and `screencap` directly |

## Repositories investigated

- **AOSP LatinIME.** The `aosp-mirror` GitHub organisation no longer serves this repo (HTTP 404), so it was cloned sparsely from `android.googlesource.com/platform/packages/inputmethods/LatinIME`, last commit Feb 2025, Apache-2.0. Files studied:
  - `latin/AudioAndHapticFeedbackManager.java`: clicks only when `RINGER_MODE_NORMAL`; haptics via `performHapticFeedback(KEYBOARD_TAP)`. **Adopted.**
  - `latin/utils/InputTypeUtils.getImeOptionsActionIdFromEditorInfo`: `IME_FLAG_NO_ENTER_ACTION` wins, then `actionLabel`, then the action mask. **Adopted** in `EditorMode`.
  - `latin/inputlogic/InputLogic.handleBackspaceEvent`: delete the selection if present; `TYPE_NULL` or an unknown cursor sends a DEL key event; deletes surrogate pairs whole; sends DEL when there is no text before the cursor (for apps that expect it). **Adopted**, with grapheme-aware deletion.
  - `latin/LatinIME.java` lifecycle: `onStartInputView` / `onFinishInputView` / `onUpdateSelection` responsibilities. **Followed.**
  - `keyboard/PointerTracker.java`: a new pointer commits the previous key, sliding retargets to the key under the finger, and backspace repeats on a timer. **Re-implemented** in a much smaller form.
  - Not copied: the dictionary/suggestion engine, gesture typing, or the XML keyboard-definition system (too heavy for v1). LatinIME code was not vendored.
- **AndroidX** (`androidx/androidx`): DataStore Preferences (a single instance per process via `preferencesDataStore`), core-ktx (`WindowInsetsCompat`, `ViewCompat`), customview (`ExploreByTouchHelper` for accessibility of custom key views), Compose Material 3 and lifecycle-runtime-compose.

## Official documentation used

- [Creating an input method](https://developer.android.com/develop/ui/views/touch-and-input/creating-input-method): manifest service with `BIND_INPUT_METHOD`, `android.view.im` metadata, `supportsSwitchingToNextInputMethod`, and the `onCreateInputView` / `onStartInputView` lifecycle.
- `InputConnection` (`commitText`, `deleteSurroundingText`, `performEditorAction`, `getCursorCapsMode`, batch edits) and `EditorInfo` (`inputType` class / variation / flags, `imeOptions`, `actionLabel`, `initialCapsMode`, `initialSel*`).
- `ClipboardManager`: since Android 10 only the focused app or the **default IME** can read the clipboard. `ClipDescription.EXTRA_IS_SENSITIVE` (`android.content.extra.IS_SENSITIVE`) and `getTimestamp()`.
- `SoundPool` with `AudioAttributes.USAGE_ASSISTANCE_SONIFICATION`.
- `HapticFeedbackConstants.KEYBOARD_TAP`. It needs no `VIBRATE` permission, follows system settings, and is a no-op without a vibrator. `VibratorManager` was rejected as unnecessary.
- Window insets / edge-to-edge (Android 15+). See the inset finding below.

## Stack and exact versions

| Component | Version | Why |
|---|---|---|
| Android Gradle Plugin | 8.13.2 | Latest 8.x. AGP 9.x is available but changes the Kotlin integration, and nothing needed it |
| Gradle | 8.14.3 | Required by AGP 8.13 |
| Kotlin (+ Compose compiler plugin) | 2.2.21 | |
| compileSdk / targetSdk / minSdk | 36 / 36 / 26 | Target matches the phone (Android 16); 26 gives adaptive icons and variable fonts |
| androidx.core:core-ktx | 1.17.0 | Newer versions need AGP 9 or compileSdk 37 |
| androidx.customview | 1.2.0 | ExploreByTouchHelper |
| androidx.datastore:datastore-preferences | 1.1.7 | |
| androidx.activity:activity-compose | 1.11.0 | |
| androidx.lifecycle:lifecycle-runtime-compose | 2.9.4 | |
| Compose BOM | 2025.10.01 (Material 3 1.4.0) | |
| JUnit | 4.13.2 | Local unit tests |

Lint flags newer versions; staying on the AGP 8 line is deliberate.

## Licensing

- App code: original.
- Click sounds: synthesized from scratch by `tools/generate_sounds.py`; no samples, no Apple assets.
- Doto font: SIL Open Font License 1.1 (google/fonts, `ofl/doto`), bundled in `assets/fonts` with its licence in `tools/DOTO_OFL.txt`. Nothing's own NDot font was not used because it is proprietary.
- Icons: hand-drawn stroke paths in `Icons.kt`; no third-party icon sets.
- Fluent Emoji 3D (optional emoji style): © Microsoft, MIT licence (`tools/FLUENT_EMOJI_LICENSE.txt`). The 64 px WebP files are fetched by `tools/fetch_fluent_emoji.py`. Apple's emoji were not used: they are licensed only for Apple platforms, and third-party "community" packs don't change that.
- LatinIME (Apache-2.0) was a reference only; no code was copied.

## Rejected options

- **Compose for the IME surface.** Rejected for a single custom `View`: zero per-frame allocation, no recomposition on every key, and simpler handling of IME windows and insets. Compose is used for the settings app.
- **Oboe / AAudio for clicks.** Needs the NDK and native code. SoundPool latency is fine for ~40 ms clicks and keeps the APK simple.
- **Third-party keyboard libraries (AnySoftKeyboard, FlorisBoard).** Large, and opinionated about the architecture. Studied only as background.
- **Dependency injection, Room, navigation libraries.** Unnecessary at this size.

## Notable platform finding: Android 16 IME insets

The IME window is `EDGE_TO_EDGE_ENFORCED` and its frame reaches the bottom of the screen. The navigation-bar inset can reach the input view already consumed (0), and disabling `isNavigationBarContrastEnforced` made the frame extend behind the 3-button nav bar. The fix (`DotboardIme.applySystemBarPadding`) reads `navigationBars()` from the decor's root insets, ignores visibility, and reapplies it on every `onStartInputView`. Verified on the device with `dumpsys window` (IME frame bottom 2392, keys above the nav buttons) and screenshots.
