# Kaizenly — Colour Reference

Documentation snapshot of every colour the app renders, where it comes from, and which file
owns it. **No colour values were changed while writing this file.**

> 2026-11-09: the orange accent family was replaced with Kaizenly's own yellow-green
> (sampled from a reference screenshot: pale green `#CBE8C3`, action green `#589E47`,
> deep `#3C732E`, dark green `#1C2D28`). Neutrals (backgrounds, surfaces, text) are
> unchanged from blockit. The removed orange values are kept in §9 for history.
>
> 2026-11-09 (bright revision): the first green (`#589E47`) read too dull next to
> orange's punch, so the accent was brightened to user-picked `#27F24C`, with deeper
> cuts `#1DBF3A` / `#17992F` in the same hue. History in §9c.

---

## 1. How colour is managed

| Layer | File | What it does |
|---|---|---|
| Palette + tokens | `kaizenly/app/src/main/java/com/kaizenly/app/ui/theme/Theme.kt` | Defines `KaizenColors` (19 semantic fields), two palettes (`Dark`, `Light`), `OnAccent`, easings and typography. |
| Composition local | same file | `LocalKaizenColors` (defaults to `Dark`) is read by every screen as `val c = LocalKaizenColors.current`. |
| Mode switch | same file → `KaizenlyTheme(themeMode)` | `0` follow system, `1` light, `2` dark. Fresh install defaults to `1` (Light). |
| Material 3 bridge | same file | `darkColorScheme` / `lightColorScheme` are filled from the same palette so Material components (dialogs, buttons) inherit it. |
| Entry points | `MainActivity.kt` line 274, `widget/WidgetWheelActivity.kt` line 85 | Both call `com.kaizenly.app.ui.theme.KaizenlyTheme(themeMode = prefs.themeMode)`. |
| Haptics flag | `ui/theme/Theme.kt` / `MainActivity.kt` | `LocalKaizenHaptics` (not a colour, but provided at the same level). |

Rule of thumb: **change a palette value in `ui/theme/Theme.kt` and every screen follows.**
Only the screen-local constants in §5 are outside that file.

> Legacy: the old `com/kaizenly/app/Theme.kt` (Mint/Clay/Moss) was deleted on 2026-11-09 after
> confirming nothing imported it. Its values are kept in §9 for history only.

---

## 2. Semantic tokens — dark palette

`ui/theme/Theme.kt` → `private val Dark`. This is the default/primary look of the app.

| Token | Hex | What it is | Main consumers |
|---|---|---|---|
| `background` | `#201D1A` | Page canvas, warm near-black | Root backgrounds, Session starting overlay (0.97), chevron card fill, bag slot fill, Stats selected-tab text, buttons on cream |
| `surfaceBright` | `#332A27` | Raised "glass" surface, warm brown | Timer glass, bag suitcase, routine glass, Stats glass, header streak badge / parachute pill, Tower pill + help button, sheet art cards, break rows |
| `surfaceVariant` | `#272320` | Recessed/secondary surface | Preset cards, bag body + buy tiles, routine week card + sled, Stats mode cards + wheel card, Settings cards, Info cards, Tower empty blocks |
| `sheet` | `#2E2A26` | Sheet / dialog surface (slightly lighter) | All AlertDialogs, `KaizenBottomSheet`, App Picker, Profile sheet, widget editor |
| `accent` | `#27F24C` | **Primary vivid green** | Selected bag/dot, day toggles, slider arm + active track, +15 card tint, break pill, Tower reference/today/reserve fill, chart selection, purchase price, stat values |
| `accentDeep` | `#1DBF3A` | **Deep vivid green** | SOS wordmark, live sound bars (with 200/255 alpha), deeper green in gradients |
| `cream` | `#FBECE1` | **Primary text / warm white** | Body text, icons, nav/unselected glyphs, Tower day blocks, chute token fill, selected Stats tab fill, "Activate" button fill, avatar circle |
| `creamVariant` | `#FAE4D3` | Secondary text, warm beige | Subtitles, inactive bag labels, routine labels, sheet body text, Tower labels, reserve icon, bag hint text |
| `peach` | `#CBE8C3` | Tertiary / unselected nav tint | Bottom-nav unselected icon colour (and Material `secondary`) |
| `onPeach` | `#1C2D28` | Ink on peach | Material `onSecondary` only |
| `selectedPill` | `#CBE8C3` | Bottom-nav selected pill | Nav pill background at animated alpha |
| `onSelectedPill` | `#1C2D28` | Ink on selected pill | Selected nav icon tint |
| `outline` | `#807A7A` | Hairlines and borders | Chevron card border, `ThinDivider`, Stats grid lines, Onboarding card borders, Info divider squares (55 %) |
| `muted` | `#9C908A` | Tertiary text | Bag prices, inactive bag tab labels, informed hints, Info tagline/version, App Picker placeholder |
| `presetSelected` | `#B4A9A0` | Nearest-light preset tint (currently unused) | Defined only; the preset grid uses `lerp(surfaceVariant, cream, frac)` instead |
| `presetSelectedText` | `#3B332E` | Preset label ink candidate | `SessionScreen` contrast picker for preset labels + custom card |
| `navBackground` | `#2E2724` | Bottom-nav card fill | Nav card behind the pill |
| `danger` | `#FF6B57` | Error | Material `error` (reserved; no direct screen uses it) |

Additional constant in the same file:

| Constant | Hex | Use |
|---|---|---|
| `OnAccent` | `#1C2D28` | Dark-green ink on accent-filled pills/cards (custom card `i` badge, session info chip) |

Material 3 mapping (dark): `primary=accent`, `onPrimary=cream`, `primaryContainer=surfaceBright`,
`onPrimaryContainer=cream`, `secondary=peach`, `onSecondary=onPeach`,
`secondaryContainer=selectedPill`, `onSecondaryContainer=onSelectedPill`,
`background=background`, `onBackground=cream`, `surface=surfaceBright`, `onSurface=cream`,
`surfaceVariant=surfaceVariant`, `onSurfaceVariant=creamVariant`, `outline=outline`,
`error=danger`.

---

## 3. Semantic tokens — light palette

`ui/theme/Theme.kt` → `private val Light`. Fresh-install default.

| Token | Hex | What it is |
|---|---|---|
| `background` | `#E0E0E0` | Page canvas (neutral grey) |
| `surfaceBright` | `#FFFFFF` | Raised glass / cards |
| `surfaceVariant` | `#DBDBDB` | Recessed cards, preset cards, tiles |
| `sheet` | `#E0E0E0` | Sheets / dialogs |
| `accent` | `#1DBF3A` | Primary vivid green (same deep green as dark `accentDeep`) |
| `accentDeep` | `#17992F` | Deeper vivid green (SOS, live bars) |
| `cream` | `#2C2A29` | Primary text / ink (note: "cream" is the ink in light mode) |
| `creamVariant` | `#787170` | Secondary text |
| `peach` | `#615B5A` | Unselected nav tint |
| `onPeach` | `#F4EFEE` | Ink on peach |
| `selectedPill` | `#CBE8C3` | Nav pill |
| `onSelectedPill` | `#1C2D28` | Selected nav ink |
| `outline` | `#615B5A` | Borders / hairlines |
| `muted` | `#787170` | Tertiary text |
| `presetSelected` | `#615B5A` | Unused (see above) |
| `presetSelectedText` | `#F4EFEE` | Preset label ink candidate |
| `navBackground` | `#FFFFFF` | Nav card (verified blockit `colorSurfaceBright`) |
| `danger` | `#B3261E` | Material error |

Light Material mapping differs slightly: `onPrimary=creamVariant`,
`secondaryContainer=creamVariant`, `onSecondaryContainer=surfaceBright`,
`onSurfaceVariant=muted` — see `Theme.kt` lines 146–165.

---

## 4. The green family (all shades, in one place)

| Shade | Hex | Name / role | Where |
|---|---|---|---|
| Vivid green | `#27F24C` | `accent` (dark mode) | Everything accent-coloured in dark mode |
| Deep vivid green | `#1DBF3A` | `accentDeep` (dark) / `accent` (light) | SOS, live bars, light-mode accent |
| Darker vivid green | `#17992F` | `accentDeep` (light mode) | Light-mode SOS + live bars |
| Pale green | `#CBE8C3` | `peach`, `selectedPill` (dark) | Unselected / selected nav tints |
| Dark green | `#1C2D28` | `OnAccent` | Ink on accent fills |
| Mint tile | `#C4F1CD` | Reference tile shade | Sampled from the reference screenshot (not used as a token) |
| Bright green tile | `#C0FFB1` | Reference tile shade | Sampled from the reference screenshot (not used as a token) |
| Red-orange | `#FF6B57` | `danger` (dark) | Material error (unchanged — functional red, not a brand colour) |
| Brick | `#B3261E` | `danger` (light) | Material error (unchanged) |
| Pale beige | `#FAE4D3` | `creamVariant` (dark) | The "warm" secondary ink that sits next to green |
| Blush white | `#FBECE1` | `cream` (dark) | Warm white that pairs with green |
| Dim beige | `#B4A9A0` | `presetSelected` (dark) | Unused preset tint |
| Deep preset ink | `#3B332E` | `presetSelectedText` (dark) | Preset label ink |
| Muted orange-grey | `#9C908A` | `muted` (dark) | Tertiary text (warm grey) |

Green is also **mixed at runtime**, never stored as new hex values:

- Timer ink: `lerp(cream, accent, minutes / 180)` — `SessionScreen.kt` line 113.
- Preset highlight: `lerp(surfaceVariant, cream, frac)` — `SessionScreen.kt` line 391.
- Slider fill while armed: `accent`; while dragging: `lerp(surfaceVariant, cream, frac)` — `SessionScreen.kt` line 434.
- Chute card tint: `lerp(#1E1C1A, accent, tint)` — `BlockScreen.kt` line 920.
- Parachute pill glow: `blend(surfaceBright, accent, 0.55)` at pulse peak — `HomeShell.kt` lines 407–419.
- Tower reserve blocks: `Color.White` + `accent`, empty = `creamVariant` blended 62 % / 30 % toward white — `TowerScreen.kt` lines 756–757.
- Celebration normalisation: `lerp(CelebCard, Color.White, progress)` — `CelebrationScreen.kt` line 505.

---

## 5. Screen-local constants (not in the palette)

These live beside the screen that uses them. They are deliberate blockit-sampled values
(the block/celebration screens are pixel-locked to the reference), so edit them carefully.

### Block screen — `ui/screens/BlockScreen.kt` (lines 108–115)

| Constant | Hex | Use |
|---|---|---|
| `BlockCardColor` | `#1E1C1A` | Timer glass card, +15 card, chute card, sound card base |
| `BlockLabelColor` | `#6E6862` | SEC / ENDS / labels, sound labels |
| `BlockSegmentEmpty` | `#3A3530` | Empty +15 segments |
| `BlockBarSurface` | `#2E2A26` | Bottom block bar pill |
| `BlockBarPhone` | `#332A27` | Phone circle in the bottom bar |
| `BlockHandleCream` | `#F3F3F3` | Slide handle base |
| `BlockHintColor` | `#FAE4D3` | Bag hint card text (creamVariant equivalent) |
| inline | `#591E1C1A` | +15 card when no parachute (35 % black over card) |
| inline | `#E8E3DF` | Bag hint card surface |
| inline | `#FBECE1` | Hint card icon tint |
| inline | `#66FFFFFF` | Hint card secondary text / icon |
| `Color.White` | `#FFFFFF` | Wordmark, timer digits, ENDS/chute text, sound-card text, handle |
| `Color.Black` | `#000000` | Full-screen block canvas |

### Celebration — `ui/screens/CelebrationScreen.kt` (lines 84–88)

| Constant | Hex | Use |
|---|---|---|
| `CelebCard` | `#1E1C1A` | DONE/SOS glass, stat cards |
| `CelebLabel` | `#6E6862` | Stat labels, non-today weekday labels |
| `CelebAccent` | `#1DBF3A` | Streak flash target (matches deep green) |
| `CelebFuture` | `#2A2723` | Future day tiles |
| `CelebMissed` | `#3A3733` | Missed day tiles (start of flash) |
| `Color.White` | `#FFFFFF` | DONE tiles, week labels, done pill, stat values |
| `Color.Black` | `#000000` | Canvas |

### Other screens / components

| Location | Colour | Use |
|---|---|---|
| `TowerScreen.kt:653` | `#1F000000` (12 % black) | Reserve indicator box behind the three blocks |
| `TowerScreen.kt:756` | `Color.White` | Filled reserve outer square |
| `KaizenSheet.kt:158` | `#7C756D` | Sheet drag handle |
| `KaizenSheet.kt:94` | `Color.Black` @ 50 % | Sheet scrim |
| `AppPicker.kt:132` | `Color.Black` @ 55 % | Picker scrim |
| `SettingsScreen.kt:634` | `Color.Black` @ 50 % | DND sheet scrim |
| `WidgetWheelActivity.kt:177` | `Color.Black` @ 50 % | Editor scrim |
| `Controls.kt:351` | `#33000000` (20 % black) | SledSwitch empty-half outline |
| `Glyphs.kt:277` | `#33000000` | Pixel glyph drop shadow |
| `SessionScreen.kt:486` | `#331C2D28` | Custom card "i" badge (OnAccent at 20 % × alpha) |
| `ProfileSheet.kt:274/284/290` | `Color.Red` `#FF0000` | Delete-account outline 50 % + icon/text |
| `BlockScreen.kt:309`, `CelebrationScreen.kt:166` | `Color.Black` | Full-screen canvas |
| `PixelText.kt:191` | `Color.Unspecified` | Base typography colour (inherits) |

---

## 6. Widget colours

`widget/PresetWidgetProvider.kt` (lines 341–345) and `widget/StreakWidgetProvider.kt` (lines 225–230).
Widgets cannot use Compose, so they duplicate the palette as ARGB ints.

| Constant | Hex | Role |
|---|---|---|
| `INK_DARK` | `#FBECE1` | Text ink on dark widgets (= dark `cream`) |
| `INK_LIGHT` | `#2C2A29` | Text ink on light widgets (= light `cream`) |
| `ON_ACCENT` | `#1C2D28` | Play/add icon on accent boxes |
| `LOCK_DARK` | `#9A8E86` | Locked dim text, dark theme |
| `LOCK_LIGHT` | `#787170` | Locked dim text, light theme |
| `QUIET_DARK` | `#29FBECE1` (16 %) | Streak quiet cells, dark |
| `QUIET_LIGHT` | `#662C2A29` (40 %) | Streak quiet cells, light |
| `ACCENT_DARK` | `#27F24C` | Streak accent / repaired core, dark |
| `ACCENT_LIGHT` | `#1DBF3A` | Same deep green, light |
| `WidgetArt` | `#FFFFFFFF` / `#FF000000` | Bitmap masks: white = ink layer, black = clear in gradients |

Widget accent fills also live in drawables: `res/drawable/widget_box_filled.xml`
(solid `#27F24C`); the two `widget_streak_preview` files use the same value for
their preview tint.

Widget theme choice: `themeMode` 1 → light, 2 → dark, 0 → `Configuration.UI_MODE_NIGHT_YES`
(`PresetWidgetProvider.darkTheme()`).

---

## 7. Launcher / XML

`kaizenly/app/src/main/res/values/colors.xml`

| Name | Hex | Use |
|---|---|---|
| `ic_launcher_background` | `#353535` | Adaptive-icon background behind the user-supplied Kaizenly artwork |

The launcher foreground is the raster `mipmap-*/ic_launcher_foreground.png`; no other colour
resources exist. Notification small icons use bundled vector drawables (`ic_stat_kaizenly`,
`ic_reserve`, `ic_chevron_left`) tinted at call sites.

---

## 8. Alpha and blending rules

Most secondary tones are **not** separate colours; they are palette tokens with alpha:

| Effect | Expression | Typical value |
|---|---|---|
| Hairline dividers | `outline.copy(alpha = 0.5f/0.6f)` | 50–60 % |
| Tower divider | `cream.copy(alpha = 0.12f)` | 12 % |
| Disabled / quiet UI | `creamVariant.copy(alpha = 0.25f–0.55f)` | 25–55 % |
| Inactive routine digits | `alpha = 0.45f` on the composable | 45 % |
| Nav pill | `selectedPill.copy(alpha = pill)` | animated 0→1 |
| Session starting overlay | `background.copy(alpha = 0.97f)` | 97 % |
| Info divider | `outline.copy(alpha = 0.55f)` | 55 % |
| Empty +15 segments | fixed `#3A3530` | 100 % |
| Scrims | `Color.Black.copy(alpha = 0.5f/0.55f)` | 50 / 55 % |
| Sled / glyph shadow | `#33000000` | 20 % |

---

## 9. Removed palettes (historical record)

### 9a. Legacy Mint palette

`com/kaizenly/app/Theme.kt` was **deleted on 2026-11-09** (verified unused). Its values are kept
here only so the history is not lost.

| Constant | Hex |
|---|---|
| `Ink` | `#0B0F0E` |
| `Moss` | `#1F2A26` |
| `Mint` | `#6FE7B7` |
| `Sand` | `#E9E4D8` |
| `Clay` | `#D97757` |
| surfaceVariant | `#243029` |
| onSurfaceVariant | `#B9C4BC` |
| outline | `#3A4A42` |
| error | `#FF6B6B` |

### 9b. Removed orange accent family

Replaced on **2026-11-09** with Kaizenly's own yellow-green (see the note at the top of
this file). Neutrals were untouched; only the accent family changed.

| Token | Old hex | New hex |
|---|---|---|
| `accent` (dark) | `#F47442` | `#589E47` |
| `accentDeep` (dark) | `#F55314` | `#3C732E` |
| `accent` (light) | `#F55314` | `#3C732E` |
| `accentDeep` (light) | `#E2460B` | `#2D5922` |
| `peach` / `selectedPill` (dark) | `#FFB38F` | `#CBE8C3` |
| `selectedPill` (light) | `#615B5A` | `#CBE8C3` |
| `OnAccent` | `#471602` | `#1C2D28` |
| `onPeach` (dark) | `#40352E` | `#1C2D28` |
| `onSelectedPill` (dark) | `#3B2A21` | `#1C2D28` |
| `onSelectedPill` (light) | `#F4EFEE` | `#1C2D28` |
| `CelebAccent` | `#F55314` | `#3C732E` |
| Widget `ACCENT_DARK` | `#F55314` | `#589E47` |
| Widget `ACCENT_LIGHT` | `#F55314` | `#3C732E` |
| Widget `ON_ACCENT` | `#1E1C1A` | `#1C2D28` |
| Widget box fill / preview tint | `#F47442` | `#589E47` |
| Custom card `i` badge | `#33471602` | `#331C2D28` |

### 9c. Bright green revision (2026-11-09)

The first green revision read too dull next to orange's punch, so the accent was
brightened to user-picked `#27F24C`, with deeper cuts in the same hue (`#1DBF3A`,
`#17992F` — derived, not sampled). Pale `#CBE8C3` and dark ink `#1C2D28` unchanged.

| Token | Old hex | New hex |
|---|---|---|
| `accent` (dark) | `#589E47` | `#27F24C` |
| `accentDeep` (dark) | `#3C732E` | `#1DBF3A` |
| `accent` (light) | `#3C732E` | `#1DBF3A` |
| `accentDeep` (light) | `#2D5922` | `#17992F` |
| `CelebAccent` | `#3C732E` | `#1DBF3A` |
| Widget `ACCENT_DARK` | `#589E47` | `#27F24C` |
| Widget `ACCENT_LIGHT` | `#3C732E` | `#1DBF3A` |
| Widget box fill / preview tint | `#589E47` | `#27F24C` |

---

## 10. "Where do I change X?"

| If you want to change… | Edit |
|---|---|
| Any global colour, light + dark | `kaizenly/app/src/main/java/com/kaizenly/app/ui/theme/Theme.kt` (`Dark` / `Light`) |
| Screen background only | `background` token |
| Cards / glass | `surfaceBright` |
| Recessed cards / tiles | `surfaceVariant` |
| Dialogs + bottom sheets | `sheet` |
| Green accents | `accent` / `accentDeep` / `OnAccent` |
| Text / ink | `cream` (primary), `creamVariant` (secondary), `muted` (tertiary) |
| Bottom navigation | `navBackground`, `peach`, `selectedPill`, `onSelectedPill` |
| Borders / dividers | `outline` |
| Block-screen pixel-locked greys | `BlockScreen.kt` constants (lines 108–115) |
| Celebration pixel-locked greys | `CelebrationScreen.kt` constants (lines 84–88) |
| Widget colours | `PresetWidgetProvider.kt` 341–345, `StreakWidgetProvider.kt` 225–230 |
| Launcher background | `res/values/colors.xml` |

---

## 11. Verified source notes

The dark/light **neutral** values were decoded from blockit 2.2.7 resources and live sampling, not guessed:

- Dark: background `#201D1A`, surfaceBright `#332A27`, surfaceVariant `#272320`,
  on-surface `#FBECE1`, variant text `#FAE4D3`,
  outline `#807A7A`, nav `#2E2724`.
- Light: bg/surface/sheet `#E0E0E0`, bright/nav `#FFFFFF`, variant `#DBDBDB`,
  text `#2C2A29`, muted `#787170`.
- `+15` working card `#1E1C1A`, empty segment `#3A3530`, reserve box `#1F000000`,
  sheet handle measured `#7C756D`.

The **accent family is Kaizenly's own** (2026-11-09): yellow-green sampled from a
reference screenshot — pale `#CBE8C3`, accent `#27F24C` (user-picked, bright revision;
first green `#589E47` was too dull), deep `#1DBF3A` / `#17992F`,
dark ink `#1C2D28` — replacing blockit's orange (`#F47442` / `#F55314` / `#E2460B` /
`#FFB38F`, kept in §9b). The deeper cuts `#1DBF3A` / `#17992F` are the same hue
darkened, not sampled values.

See `kaizenly/SPEC.md` and `README.md` §3 for the original evidence trail.
