# Dotboard design system

Direction: **Nothing OS × iPhone keyboard × industrial minimalism.** Monochrome surfaces, one restrained accent (Nothing red `#D71921`), dot-matrix type for small labels (Doto, OFL), and thin round-cap line icons.

## Tokens

- **Colour:** `theme/KeyboardTheme.kt`. Each theme defines background, key, pressed, function-key, action-key, text, hint, border, accent, strip, popup, and the optional lighting and keycap-style fields.
- **Size, type and motion:** `keyboard/KeyboardTokens.kt` holds the grid (6 dp horizontal gap, 10 dp vertical), the key radius (9 dp), row height (6.25 % of screen height, clamped 46–56 dp in portrait and 34–44 dp in landscape), label sizes, the toolbar (46 dp), and timings (140 ms release fade, 200 ms theme crossfade, 800 ms confirm flash).
- **Settings app:** layout tokens at the top of `settings/SettingsScreen.kt` (16 dp screen padding, 22 dp section gap, 16 dp card radius, 56 dp minimum row height). Colours are in `settings/AppTheme.kt`.

## Themes

| Theme | Character |
|---|---|
| Nothing Dark | Charcoal background, light-gray keys, white type, white return key |
| Nothing Light | Light background, soft-gray keys, black return key |
| OLED Black | True black, hairline borders, maximum contrast |
| Soft Gray | Muted, low-contrast, borderless |
| Tactile / Tactile Dark | Realistic keycaps: cast shadow, darker lip, top-lit face, 1.6 dp press travel |
| ThinkPad | Black sculpted keycaps plus a working red TrackPoint |
| RGB Wave / Spectrum / Neon | Lit legends and edges with glow; reactive press ripple |
| Christmas | Pine keys, warm-white type, red return key, gold accent, faint snow |

On top of any theme, the user can turn on **Realistic keys** and choose an **RGB lighting** mode (Off, Static, Spectrum, Wave, Breathing) with a colour, speed, brightness, and reactive ripple, in the spirit of AULA F75 Pro software. `theme/ThemeComposer.kt` builds the theme the keyboard actually draws.

## Keyboard components

- **Keys:** a single custom View. Letters are 22.5 dp; Georgian 21 dp; function labels 14.5 dp medium. Keys show a hint at the top right for their first long-press alternative.
- **Shift:** outline when off. When on, the key rises to a letter-key surface with a filled arrow. Caps lock inverts the key and adds an underline and a red dot.
- **Backspace and return:** line icons. Return shows the editor action's icon: ↵, →, search, send, ✓, or the app's custom label.
- **Space:** dot-matrix language label (ENGLISH / ქართული).
- **Toolbar:** a full-width clipboard chip with a leading glyph, an ellipsized one-line preview, a fresh-clip red dot and a × button, plus a separate **Paste** pill. When text is selected, the row becomes **Select all · Cut · Paste · Copy**, with Copy rightmost and emphasised.
- **Feedback:** every response starts on touch-down: colour, sound and haptic. Release fades over 140 ms, and nothing waits on an animation.

## Accessibility

- Keys and toolbar buttons are exposed to TalkBack as virtual views (`ExploreByTouchHelper`).
- The settings app has 48 dp or larger targets, follows system font scaling, and uses heading semantics.
- Key labels are sized in dp, like Gboard and iOS, so large font scales can't overflow the keys.
- Lighting animation stops when the system "Remove animations" setting is on.

## Verified on device

The Nothing phone A001T (Android 16) was checked with screenshots: all base themes, Tactile, RGB Wave, the clipboard and Paste visibility combinations, password-field behaviour, Georgian, long-press alternatives, and the settings app.

**Not yet screenshot-verified on the device:** the Tactile Dark, ThinkPad (TrackPoint), Spectrum and Neon visuals, the Lighting settings controls, the selection toolbar, and landscape.
