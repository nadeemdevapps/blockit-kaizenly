# Kaizenly — Complete Feature Inventory

This is the "everything the app does" reference. It is a documentation snapshot only: it
describes the code as it exists **right now** (2026-11-09) and does not change behaviour.

Related documents:

| Document | Purpose |
|---|---|
| [`README.md`](README.md) | Project overview and architecture |
| [`session-summary.md`](session-summary.md) | Live progress / verification log |
| [`kaizenly/SPEC.md`](kaizenly/SPEC.md) | Verified blockit 2.2.7 behaviour (§1–§13) + Kaizenly-only §14 |
| [`SESSION_BREAK_FEATURE.md`](SESSION_BREAK_FEATURE.md) | Design of the Kaizenly-original 30-minute break + scaled exit |
| [`TINY_ANIMATIONS_PARITY.md`](TINY_ANIMATIONS_PARITY.md) | Small-animation parity checklist |
| [`COLORS.md`](COLORS.md) | Every colour, its role and where it is managed |

Legend: **[B]** = behaviour cloned from blockit 2.2.7 · **[K]** = Kaizenly original (not in blockit).

---

## 1. App shape

- Package `com.kaizenly.app`, single activity (`MainActivity`), one Compose tree.
- 4 pager tabs: **Session · Bag · Routines · Stats**, plus bottom navigation.
- Full-screen states outside the tabs: **Onboarding**, **Block screen**, **Celebration**,
  **Settings**, **Profile sheet**, **Premium**, **Info / Credits**, **Tower**.
- Widgets on the launcher: **Preset** and **Streak**.
- The bottom navigation is a 64 dp / 32 dp-radius card (`navBackground`) with four 56×64 dp
  slots, a 48×40 dp selected pill, 6 dp side margin, 340 ms `EaseA` pill fade + tint animation,
  a 640 ms keyframe rotation on the Session glyph, and per-tab glyph morphs
  (bag 570 ms, grid 440 ms, stats 540 ms). `HomeShell.kt` → `BottomNav`, `NavGlyph`.

---

## 2. Header / top bar

Present on all four tabs (`HomeShell.kt` → `TopBar`), 60 dp tall under the status bar:

| Element | Detail |
|---|---|
| Streak badge (left) | 40 dp high, 20 dp radius, `surfaceBright` fill, 10 dp cream square + bold streak count. Tapping opens the Tower. |
| Break pill (left, Routines tab only) | Appears in the streak badge's slot while a session is paused: `accent` fill, 10 dp dark dot + `mm:ss`, 40 dp high / 20 dp radius / 12 dp padding. Tapping opens a read-only "On a break" sheet. **[K]** |
| Wordmark (centre) | KAIZENLY pixel wordmark, 124 dp wide × 20 dp, 0.9-cell letter gap, cream ink with accent notch. |
| Parachute pill (right) | 40 dp high, 20 dp radius; chute token 24 dp + bold count; tap jumps to the Bag tab. Background pulses when parachutes > 0: 3400 ms linear from `surfaceBright` to `blend(surfaceBright, accent, 0.55)`, cosine curve `pow(0.5 − cos·0.5, 0.55)`, 2000 ms rest, restart. |
| Profile (right) | 34 dp glyph in a 40 dp tap target; opens the Profile sheet. |

---

## 3. Session tab (home)

`SessionScreen.kt`

| Block | Detail |
|---|---|
| Timer glass | `surfaceBright` card, 24 dp corners, 12 dp sides / 16 dp top / 12 dp bottom, 24 dp inner padding. Inside: `SquareTimer` pixel digits (17 columns, middle-row colon, 15 dp cells at 3×, one-cell gaps). Ink colour interpolates **cream → accent over 0–180 minutes**. |
| Preset grid | Square block = `0.86 × width`. Four cards, 6 dp gaps, mixed 24/12 dp corners: **15 / 45 / 3 hours / Custom (15:00)**. Cards highlight continuously by distance from the wheel value (per-preset `fMax` curve, 180 ms colour animation) and text switches to whichever of creamVariant / `presetSelectedText` has the higher WCAG contrast. Top row weight 2, bottom row weight 5. |
| Custom card | Premium only (lock glyph + 50 % alpha when not owned; tap opens Premium). Tapping sets the wheel to 900 and clamps the wheel range to 180..900. The "i" badge is decorative (blockit's `starInfo` had no action either). Accent band blinks while armed. |
| Wheel column | 96 dp wide. `MinuteWheel` range 1..900 — 60 marks, pitch `height/30`, 2 dp round stroke, 24 dp inset, 6 dp accent band at `shift ± height/2`, drag = 60 min per wheel height, 1–2 ms haptic per changed minute. Below it a 92 dp chevron card (top 12 / bottom 24 corners, 1 dp `outline`): tap ±1 min, hold repeats every 85 ms, then 30 ms after 900 ms. |
| Slide footer | 72 dp `SlideToAction`, label "SLIDE TO START". If Accessibility is off it opens the permission sheet instead of starting. On commit: heavy haptic, 1050 ms "YOUR SESSION / is about to begin / N minutes · Bag N" overlay (0.97 background), then the session starts. |
| Length gates | Free max 180 min, Premium max 900 min = 15 h (`LockManager.start`). > 180 min **requires ≥ 1 parachute**, otherwise a "Parachute required" dialog offers to open the Bag tab. |
| Preset animation | Tapping a preset animates the wheel from the current value to the target: duration `max(1000, Δ%900×10)` ms with `EaseFast`, one 1–2 ms haptic per minute crossed. |

---

## 4. Bag tab

`BagsScreen.kt`, `AppPicker.kt`

| Block | Detail |
|---|---|
| Suitcase card | 174 dp `surfaceBright` card. Three bag glyphs (80 dp) with three 5 dp dots each; active bag accent, others `creamVariant` 55 % alpha. All three bags are free in the initial version. |
| Bag body | 187 dp `surfaceVariant` card, 24 dp corners, 12 dp inner padding. Three 40 dp "Bag N" tabs; then a 2×3 grid of 55 dp slots. |
| Slots | All 6 slots are free. Filled slot shows a 30 dp app icon (9 dp corners); empty shows a 12 dp cream square at 25 %. Tapping a slot opens **App Picker**. |
| App picker **[B]** | Full-screen sheet: search field "Search apps", installed-app list with icons, selected count vs. limit (6), Save. Helper line: "Only these apps will open while the session is running." |
| Supply row | 183 dp row. Chute card 81 dp wide: 52 dp chute token, count at 30 sp, accent badge dot when count = 0. Count pops 1×→1.35× over 130 ms then back over 240 ms overshoot when it increases. Buy tiles **+1 Rs 460 · +3 Rs 920 · +10 Rs 2,200** are kept as-is visually, but tapping one opens a "Totally free" bottom sheet instead of a purchase — parachutes are never sold, they are earned free by the parachute streak (see §10). The sheet and the help sheet are hosted in `HomeShell` above the pager (not inside the Bag page), so the sheet renders as a proper overlay on the Bag tab and never appears on another tab; leaving the Bag tab dismisses it. |
| Parachute storage | `parachute_count` + HMAC-SHA256 signature; tampering resets to 0. Range 0..120; a fresh install starts at 2 (§10). The parachute streak counter (`parachute_streak` + last qualifying day) is signed the same way. See §10. |

---

## 5. Routines tab

`RoutinesScreen.kt`, `RoutineWidgets.kt`, `RoutineScheduler.kt`

| Block | Detail |
|---|---|
| Routine glass | Height `iZ` = 20–25.5 % of display height (clamped by available space). `surfaceBright`, 24 dp corners. Two pixel `TileDigits` start/end clocks (accent when armed, cream 45 % alpha when off) + `ControlTimeline` bar + arrow. |
| Routine tabs | Three 128 dp cards (name default "Routine N", long-press opens the rename dialog, max 10 chars). Each shows its start time, a duration/day-range line and a power line. Selected tab persists in `lastRoutineTab`. |
| Sled switch | 72×128 dp vertical `SledSwitch` ("I"/"O" labels, padlock when locked). Drag > 15 % of the half height to commit; a tap is a no-op (blockit behaviour). |
| Week card | `surfaceVariant`, bottom corners 16 dp. Seven day faders (tap or drag to toggle), haptics `faderOn` / `faderOff`. Empty day set turns the routine off. |
| Facts row | Next-start label, number of active days, and the duration. |
| START / END knobs | Two `RombiKnob` cards. Start knob changes start time (duration must stay 5..900 min); end knob changes duration (5..900 min). Knob step 5 ms haptic, wall 16 ms, release waveform. |
| Enable gates | ≥ 1 parachute → overlap check → exact-alarm permission → on. (Routines are free in the initial version — the Premium gate was removed.) Overlap dialog: "These routines overlap … Turn on anyway / Not now". Exact-alarm sheet: "Automatic routine" rationale, Activate → `ACTION_REQUEST_SCHEDULE_EXACT_ALARM`, auto-enables on `ON_RESUME` when granted. Disable is always allowed. |
| Scheduling **[B]** | Per routine: a start alarm and a 5-minute pre-alert notification ("Bag N ka routine 5 minute me shuru hoga."). Runs on the chosen weekdays only. Changes reschedule after a 500 ms debounce. |
| Routine-aware end **[B]** | If a routine is enabled and ≥ 1 parachute exists, a manually started session may be extended to the end of the next routine window, capped at `now + 15 h`. |
| Own-bag setting | Free: "Each routine, its own bag": routine *i* uses bag *i*; the bag in hand is restored when the routine session ends. |
| Break pill | While breaking, the streak badge is hidden here and the accent `mm:ss` pill occupies the same slot (see §8). **[K]** |

---

## 6. Stats tab (the "analysis" page)

`StatsScreen.kt`

| Element | Detail |
|---|---|
| Graph glass | 174.7 dp `surfaceBright` card, 24 dp corners, 24 dp padding. Pixel-column chart: `columns = values × 2 − 1`, `rows = clamp(height / (width/columns), 6, 30)`; bars in cream, selected bar accent, future bars dim. |
| Readout | 13 sp bold, 0.18 em tracking, `"<period> · N MIN"` (60 dp band under the card). |
| Period stepper | 80 dp row with chevrons and the period label. **Default = MONTH**. Navigation only goes into the past (next is disabled at offset 0). |
| Mode column | 96 dp column: **Day / Month / Year** cards with 24/12 dp corner shapes; selected = cream fill with background-coloured text. |
| Rotary wheel | Large `surfaceVariant` card (top-right 24 dp, bottom-right 24 dp). Rotary marker follows the drag fraction directly with a decelerating settle curve; direct tap selects; 8 ms default-amplitude haptic per step; drag sensitivity is 25 % of blockit's angle mapping (4× slower, user feedback). |
| Data | Sessions from Room grouped per day/month/year; the selection defaults to the current period (or the latest available). Break minutes are excluded because `actualSeconds` excludes them. |

---

## 7. Tower (streak page)

`TowerScreen.kt` — opened from the streak badge, `EXTRA_OPEN_TOWER` from the widget.

| Area | Detail |
|---|---|
| Transition | Home badge morphs into the Tower pill; the Tower rises 90 dp and fades in. Opening 520 ms, closing 480 ms, `EaseA`. Pill background stays transparent until progress ≥ 0.999; pill content fades in over `(p − 0.72)/0.28`. |
| Empty state | "Place your first block". |
| Streak count | Pixel digit display, 130 dp tall, max 24 dp cells, accent when today is met. Label "DAYS IN A ROW". |
| Tower body | Seven 28 dp blocks per row = one floor, 3 dp padding, 3 dp corner radius. Today's block accent, other recorded days cream, empty blocks `surfaceVariant` 40 %. Floor labels every 6th floor; dot ticks otherwise. Long-press a block → day sheet (date, sessions · minutes, or "Repaired day · the tower held up"; the first block adds "« This is where it all began »"). |
| Stats footer | 1 dp divider at 12 % cream, then a 2×2 grid: **BEST DAY** (tap scrolls to that floor), **TOTAL TIME**, **AVG MIN/DAY**, **TALLEST TOWER** (accent). Footer is fill-viewport anchored. |
| Reserve indicator | In the top pill: `#1F000000` 24 dp-radius box, 16 dp reserve icon + three 12 dp two-tone blocks (white outer / accent inner when filled; variant blended 62 %/30 % toward white when empty; 1.0/0.4 alpha). Tapping opens the reserve sheet. |
| Reserve sheet | "Every 10 days in a row you earn a reserve block (up to 3)… a reserve block repairs the tower on its own… when they run out only a parachute can save the fall… if the tower falls completely, reserves start over." |
| Help sheet | 46×68 dp "?" button opens brick-art sheet: "Every day with at least five minutes of session lays a block. Seven blocks make a floor… Reach day one hundred and you will find a surprise." |
| Qualification | A day qualifies at **5 minutes** (legacy **1 minute** for days before `streak5_since`). Repaired days count. |
| Repair | On Tower load **and** on `MainActivity.onResume()` the app silently repairs missed days while reserves remain (blockit parity). |
| Scrubber | Right-edge scrubber appears when more than 7 days exist; drag scrolls proportionally. |

---

## 8. Block screen (the session itself)

`BlockScreen.kt`, `OverlayController.kt`, `LockService.kt`

| Element | Detail |
|---|---|
| Frame | Pure black canvas; white KAIZENLY wordmark (114 dp); timer glass `#1E1C1A` 24 dp; footer on the same measured pixels as the celebration (glass y335–858, footer y1860–2075 on 1080×2400). |
| Timer | HH:MM pixel digits in white; left column **SEC** (seconds), **ENDS** (clock time), parachute count. |
| +15 card | Hold 3 s → +15 min, 12 haptic ticks, card tints to accent, digit flash. Requires ≥ 1 parachute and `extendedMinutes < 60`. Tap < 160 ms shows the orange "HOLD" label with a 0.4→1 overshoot and reverts after ~1.5 s. |
| Sound pager | Four pages in blockit order **RAIN · WAVES · WHITE NOISE · CITY**, 3-bar `SoundBars` animation. Nothing auto-plays; tapping a page starts/stops that sound (`session_sound_on`). Non-premium can only pick rain. |
| Slide to exit | 76×56 dp handle, 12 dp radius, 12 sp bold label, 12 haptic thresholds. Arm at 82 %, disarm below 77 %; release snaps back at ≤ 18 % or settles in 300 ms. Without a parachute the handle is 0.4 alpha and shakes (5/8 dp). |
| Exit sheet **[K]** | Only when **> 30 min remain**. Slide opens a bottom sheet: "Take a 30-minute break · 1 parachute · session resumes automatically" and "End the session · N parachutes" (N = `1 + ceil(hours left)`, min 2). Tap outside = keep going. |
| Break **[K]** | Fixed 30 min, 1 parachute. Manual session: clock freezes, `endAt += 30 min` on resume. Routine session: window is fixed, so a break that would pass the routine end ends the session there instead. Unlimited breaks per session. Enforcement, overlay, DND and sound are all off during a break; `LockService`'s 1 s tick (plus watchdog and `restore()`) brings the block back even if the process died. |
| Rest mode | 3 s after the last touch: chrome fades 600 ms, window brightness 0.02, system bars hidden, timer/seconds drift on a 9 s loop (9 dp radius, 1.5 s start delay, 1.3 s ramp). Any touch restores chrome in 280 ms. |
| Bag hint | "valigiaInfo" card enters 320 ms, stays 6 s, exits 240 ms `EaseIn`. |
| Bottom bar | 64 dp pill, three 48 dp slots and a 56 dp phone circle; empty slots are 28 dp dashed squares. Empty slot tap opens the App Picker (user decision). |
| Notification | Ongoing notification "Kaizenly session active / mm:ss remaining · tap to open"; during a break "Kaizenly break / Block returns in mm:ss". |
| Enforcement | Accessibility service window guards (blocked apps bounce back, shade closed, recents closed, floating windows rejected, power menu closed), a floating pill overlay, a guardian fallback that force-locks via admin, a 15 s watchdog alarm, boot restore, and up to 3 × 60 s settings passes. Full rules in `kaizenly/SPEC.md` §4–§9. |

---

## 9. Celebration

`CelebrationScreen.kt`

| Element | Detail |
|---|---|
| Layout | Same frame as the block screen: wordmark, `#1E1C1A` glass, stat row (weight 5), 6 dp gap, week card (weight 3), done pill, footer band. Card stack slides down 340 ms. |
| DONE / SOS | `TileWord` inside the glass: DONE white, SOS `accentDeep`. Tiles pop in 330 ms after landing (250 ms). SOS hides the share button. |
| Stats | "MIN · SESSION" and "MIN · TODAY" (today = max of stored today and the session's minutes capped by minutes since midnight). |
| Week card | Monday-first. Tile states: streak / completed / today / missed / future. Today flashes on a new streak (440 + 1100 ms, ends ringed) or on SOS (430 + 1600 ms). Target: **5 min on the very first day, 1 min afterwards**. |
| Done pill | Morphs to a white pill over 340 ms; the only way out (Back does not dismiss a block or celebration). |
| Share | Captures the middle card to PNG and opens the share chooser. |

---

## 10. Parachutes

| Rule | Detail |
|---|---|
| What they are | Emergency exits that end a block early. Stored as a signed integer (`parachute_count` + HMAC), 0..120. |
| Starting balance | A fresh install starts with **2** parachutes (`Prefs.DEFAULT_PARACHUTES`, written once on the first read) so a session over 3 h and a +15 hold already work. blockit's own rule granted 1, and only when an e-mail was set — Kaizenly has no account, so the grant is unconditional. |
| Where they are spent | +15 extension needs one on board (not consumed), exiting early consumes them, a break consumes 1. |
| Exit cost **[K]** | `1 + ceil(remaining hours)`, minimum 2. 31–60 min → 2, 61–120 → 3, 3 h → 4, 4 h → 5. |
| Break cost **[K]** | Flat 1 per 30-minute break. |
| Routine requirement | A routine cannot be enabled without ≥ 1 parachute. |
| Long sessions | Starting > 180 min requires ≥ 1 parachute. |
| Supply | Parachutes are never sold in the free initial version. The buy tiles stay on the Bag tab but open a "Totally free" sheet; parachutes are earned by the parachute streak. |
| Parachute streak **[K]** | A separate counter from the Tower streak. A qualifying day = one session with ≥ 30 min of actual focus (`actualSeconds ≥ 1800`); at most one qualifying day per calendar day. Evaluated on session end (`LockManager.finish`). Awards when the streak reaches N: day 3 → +2, days 4–10 → +2/day, day 10 → +6 that day (+2 daily + 4 bonus), days 11–19 → +1/day, day 20 → +6 that day (+1 daily + 5 bonus), day 21+ → +1/day. Cumulative totals: 3→2, 6→8, 10→20, 15→25, 20→35, 30→45. A missed day resets the counter to 0 — even if a Tower reserve/reversal saves the Tower. The counter and its last qualifying day are HMAC-signed like the balance. |
| "How to get parachutes" **[K]** | Explainer sheet (`ParachuteHelpSheet.kt`), written as documentation in sections — what parachutes are, the full earn rule (≥ 30 min of actual focus, consecutive days, the first 10 days pay double, a missed day resets the streak to 0, Tower reserves do not save it, the one-time 100-day gift of 10, bigger rain + banner for later centuries (no extra parachutes), cap 120), the reward table, how they are spent, and why it is fair (the balance and streak are HMAC-signed, so editing the backup cannot mint parachutes) — plus the live streak and the next reward. A copy button in the sheet's top-right corner copies the full explanation as plain text (`parachuteHelpDocument` in `core/ParachuteStreak.kt`, guarded by `ParachuteHelpDocTest`) so it can be pasted into an AI chat; tapping it briefly shows a check with "Copied". The body scrolls; the header and the "Got it" button stay fixed. Opened from a row in the Profile sheet and from the Bag tab's "Totally free" sheet. |
| UI | Parachute pill in the header (pulsing when > 0), count on the Bag tab, count in the block screen's SEC/ENDS column. |

---

## 11. Settings

`SettingsScreen.kt` — scrollable, 44 dp header, fixed 231 dp theme box, 12 dp side padding, 6 dp row gaps.

| Row | Behaviour |
|---|---|
| **Theme** | Three cards — Light · Automatic · Dark (`themeMode` 1 · 0 · 2), 12 dp radius, sun/half/moon drawn at 2 dp. Fresh install defaults to Light (blockit parity). |
| **Haptic Feedback** | Global switch; when off, `LocalKaizenHaptics` is false and every call site skips vibration. Turning it on fires `success()`. |
| **Streak reminders** | Evening nudge at **20:30** if today has < 5 minutes and no session: "Time to build / Five minutes of session lay today's block." |
| **Each routine, its own bag** | Free. See §5. |
| **Silence during sessions** | Premium + DND policy access. Enabling without access shows the bell-off rationale sheet → opens policy access → enables on `ON_RESUME` when granted. Stale `true` without access is reset. |
| **Backup** | **Export** (`kaizenly-backup-yyyyMMdd-HHmmss.json`) and **Import** with a "Restore this backup?" confirm. See §14. |
| Footer | Two side-by-side cards: "Go Premium / You are a Premium User" and "Info — Developer and credits". |

---

## 12. Profile, Premium, Info, Onboarding

### Profile sheet (`ProfileSheet.kt`)
Top-anchored sheet, no scrim, bottom 24 dp corners, drag handle. "PASSENGER" eyebrow, 64 dp avatar and name (or a 6-dot mask when signed out), then rows: **Settings and theme · Share App · Take the tour again · How to get parachutes · Premium** (hidden when owned) · **Add-on**. Account block: signed in → Exit / Delete account; there is no sign-in button (the app has no account). Legal line: Privacy Policy · Terms of Service. Row press 0.955×/90 ms → 1.0/240 ms overshoot.

> Current gaps (marked TODO in code): Delete account shows a toast placeholder, Privacy Policy / Terms of Service open a toast instead of a browser. Google sign-in and "Leave a review" were removed in the free version (2026-11-10).

### Premium (`PremiumScreen.kt`)
Two animated tabs: **Premium** and **Add-on**. Premium feature cards: sessions beyond 3 hours (up to 12 h, with silence/DND) — still Premium — plus routines and bags, both marked "Free in this version". "SLIDE TO UNLOCK" at **Rs 1,450 one-time** (simulated), "RESTORE PURCHASES", and an owned state ("You're already Premium"). Add-on page: **The big suitcase** (6 apps per bag) and **The sounds** (all four soundscapes), both shown as "Included free" with no price and no unlock slider. Billing/Firebase are deliberately not wired in v1.

### Info / Credits (`InfoScreen.kt`)
"CREDITS" header. Identity row: 96 dp pixel "K" monogram, 25 sp "Kaizenly", 13 sp tagline "Better every day." Four 120 dp link cards in blockit's grid: **Instagram · X · GitHub · Website** (Instagram `arain.offi`, GitHub `nadeemdevapps`; X and Website URLs are placeholders pending user input). Nine 6 dp divider squares, then "kaizenly <version>" pinned at the bottom.

### Onboarding (`OnboardingScreen.kt`)
Six steps with square step numbers and a draggable lever (96 dp, 12 ticks, 65 % commit):
1. **ANALOG CONTROLS** — lever, haptic note.
2. **THE BLOCK** — bag concept, leaving early takes a parachute, calls always work.
3. **BEFORE BOARDING** — permissions intro.
4. **ACCESSIBILITY** — guardian rationale, GRANT / GRANTED pill.
5. **DISPLAY OVER OTHER APPS** — overlay permission.
6. **BATTERY** — battery-optimisation exemption.
Last step / all granted → `SlideToAction` "SLIDE TO START". Footer: Privacy policy · Terms of use. Re-runnable from Profile → "Take the tour again".

---

## 13. Themes

`ui/theme/Theme.kt`

- Modes: `0` follow system, `1` light, `2` dark; default `1` (Light) on a fresh install.
- Two hand-built palettes (`Dark`, `Light`) exposed as `LocalKaizenColors`; Material 3 scheme is derived from them.
- `LocalKaizenHaptics` is provided by `MainActivity` from `prefs.haptics`.
- Typography: bundled DM Sans variable font, 15 type styles (display 42 → label 10 sp).
- Full colour list: [`COLORS.md`](COLORS.md).
- Note: the old `com/kaizenly/app/Theme.kt` (Mint/Clay/Moss) was **deleted on 2026-11-09** —
  nothing referenced it; both entry points import `ui.theme.KaizenlyTheme`.

---

## 14. Backup — Export / Import **[K]**

`core/BackupManager.kt`, UI in `SettingsScreen.kt`

| Aspect | Detail |
|---|---|
| Format | Single JSON object: `format: "kaizenly-backup"`, `version: 1`, `exportedAt`, `appVersion`, `sessions[]`, `appUsage[]`, `prefs{}`. |
| Included | Sessions (start/end, planned, actual seconds, bag, completed, parachute, day), app-usage rows, display name, onboarding flag, active bag + all 6 slots × 3 bags, all 3 routines (enabled, name, days, minutes, hour, minute), streak state (`streakSince`, `bestStreak`, `streak5_since`, repaired days), purchases (premium, sounds, sixth slot, parachutes + `parachutesSig`), parachute streak (`parachuteStreak`, `parachuteStreakLastDay`, `parachuteStreakSig`), settings (theme, haptics, keep-screen-on, DND, streak reminders, routine-own-bag, sound index/on). |
| Excluded | Active-session timer state, settings-pass / protection flags, celebration pending, widget presets (keyed per AppWidget id). |
| Import | **Validate-then-write**: `parse()` is pure and validates format/version/types; nothing is mutated until the whole file is understood. Then DB is cleared and rewritten, prefs are applied, session/celebration flags reset, reserve repair runs, routines/reminders/widgets are refreshed. Parachute currency is verified against its HMAC signature on import: a tampered or unsigned count/streak resets to 0 (fail-closed) — only the currency and its streak reset; sessions, bags, routines and settings still import normally. A backup with no parachute key keeps the current balance; a pre-signature backup (no `parachutesSig`) resets the balance to 0. |
| Tests | `core/BackupParseTest` (10 rejection/acceptance paths) + `core/ParachuteStreakTest` (award curve, streak reset, signature resolution) + a device round-trip (9 sessions, 25 pref keys). |

---

## 15. Haptics & vibration

`ui/components/Controls.kt` → `KaizenHaptics`. All calls are gated by `LocalKaizenHaptics`
(the Settings switch). One-shots use `VibrationEffect.createOneShot`; patterns use
`createWaveform`; pre-API 26 falls back to the deprecated API. Failures are swallowed
(some devices/ColorOS refuse).

| Call | Duration / amplitude | Used for |
|---|---|---|
| `tap()` | 10 ms / 90 | every ordinary tap (tabs, cards, buttons) |
| `press()` | 8 ms / default | long-press feedback (routine rename) |
| `tick()` | 6 ms / 60 | small confirmations |
| `rotaryStep()` | 8 ms / default | one Stats rotary selection step |
| `minuteStep(ms)` | 1–2 ms / default | each minute crossed by the preset animation |
| `success()` | 24 ms / 180 | purchase / backup / toggle-on success |
| `heavy()` | 30 ms / 240 | session start commit |
| `faderOn()` | `{0,10,70,22}` / `{0,110,0,255}` | routine day fader on |
| `faderOff()` | `{0,30}` / `{0,90}` | routine day fader off |
| `knobStep()` | 5 ms / default | RombiKnob one notch |
| `knobWall()` | 16 ms / default | RombiKnob at a limit |
| `knobRelease()` | `{0,18,80,18}` / `{0,220,0,220}` | RombiKnob release |
| +15 hold | 12 ticks over the 3 s hold | Block screen extension |
| slide-to-exit | 12 thresholds | Block screen slider |

Widget editor (`WidgetWheelActivity`) uses the platform `performHapticFeedback(LongPress)`.

---

## 16. Sliders, wheels and drag controls

| Control | Behaviour |
|---|---|
| `SlideToAction` | 72 dp footer. Handle follows the finger, arms at ~82 %, 12 haptics, disabled state nudges without following. Used for "SLIDE TO START", block-screen exit, premium unlock, onboarding finish. |
| `SledSwitch` | Vertical I/O two-position switch; knob = width−10 × height/2−10; 1.2 dp `#33000000` outline on the empty half; commit after 15 % travel; tap = no-op; lock fades in over 260 ms. |
| `MinuteWheel` | 60 rallies, 1..900, drag 60 min per height, end-stop wobble (`0 → -1/8 → +1/8 → -1/6 → +1/6 → 0` over 300 ms) + 3-pulse buzz once per limit approach; accent band blinks in custom mode. |
| `RotaryWheel` (Stats) | Marker angle follows the drag fraction (25 % sensitivity), decelerating settle, direct tap, 8 ms haptics. |
| `RombiKnob` (Routines) | Rotating start/end knobs with step/wall/release haptics and settle animation. |
| `RoutineDayFaders` | Seven day bars; tap/drag toggles; distinct on/off waveforms. |
| `ThemeSelector` | Three cards, underline indicator, 220 ms overshoot release. |
| `PressScale` | Shared press feel: 0.955×/90 ms down, 1.0×/240 ms `Overshoot25` up; haptic tap. |
| `KaizenSheet` | Bottom sheets: 220 ms fade scrim (black 50 %), 320 ms slide up / 220 ms down, draggable handle (32×4 dp, `#7C756D`), dismiss at 96 dp or velocity 900; handle press 0.8×/120 ms → 1.0×/150 ms. |

---

## 17. Sounds

`engine/Soundscape.kt` (port of blockit `h9.c`/`h9.b`)

- Four sounds in order: **RAIN · WAVES · WHITE NOISE · CITY** (`soundIndex` 0–3).
- 44.1 kHz `AudioTrack`, 2048-sample mono blocks written as interleaved stereo; per-sound synthesis, crossfade between picks, audio-focus duck with retry, session fade window 15–90 s (`total × 1 %` clamped), "air" factor 0.25–1.0.
- Output chain: successive DC blockers → peak follower (0.99993 decay, 0.22 ceiling) → `tanh` knee at 0.35 → ×32000. Speaker pole 0.969150, other routes 0.988666.
- Never auto-plays. `LockManager.start/finish` set `soundOn = false` and stop the engine. All four sounds are free in the initial version (the sounds add-on gate was removed).
- `SoundSynthTest` asserts finite / audible / bounded output and crossfade behaviour.

---

## 18. Reminders & notifications

| Notification | When | Channel |
|---|---|---|
| Session countdown | Every second while enforcing; "mm:ss remaining · tap to open" | `notif_channel_session` |
| Break countdown | While paused; "Block returns in mm:ss · tap to open" | same channel |
| Routine pre-alert | 5 minutes before a routine start, per routine | `notif_channel_routine` |
| Streak nudge | 20:30 daily if today < 5 min and no session | `notif_channel_streak` |

Exact alarms are used when permitted; the app falls back to inexact `setAndAllowWhileIdle`.
The routine toggle asks for "Alarms & reminders" access when it is missing.

---

## 19. Launcher widgets

`widget/` — `PresetWidgetProvider`, `StreakWidgetProvider`, `WidgetArt`, `WidgetPrefs`,
`WidgetWheelActivity`.

| Widget | Detail |
|---|---|
| Preset | Idle: chevron, up to 3 preset boxes and an add slot, plus a play button. Tapping a preset opens the app with that timer; play starts a session; add opens the wheel editor. When a session runs it becomes a countdown with the remaining time. Text clamps 6–24 sp using box height and `(contentWidth − 8)/2.2`; API 31+ gaps clamp 3–8 dp. |
| Wheel editor | Full-screen outline-free wheel to add/edit up to 3 presets (1–900 min); trash press 0.88×/110 ms, release 1.0×/160 ms + tick. |
| Streak | 28-day grid (today = index 27), weekly columns at `(cell + gap)`, integer-cell digit bitmaps, repaired cells clear an inset and add a 40 % accent core, overflow row + `DST_OUT` fade. Quiet cells are 40 % alpha on light theme. Pulses alternately every 1100 ms after 20:00 when today is unmet and no session runs; click opens the Tower. |
| Preferences | `presets_from_widget_<id>`, `selected_preset_widget_<id>`; streak target 5 min from `streak5_since`, else 1 min; repaired days count. |
| Tests | `WidgetArtTest` for sizing/bitmap rules. |

---

## 20. Data model

- Room `kaizen_sessions` (`data/db/Entities.kt`): `startedAt`, `endedAt`, `plannedMinutes`,
  `actualSeconds`, `bag`, `completed`, `usedParachute`, `day` (local `yyyy-MM-dd`).
- `kaizen_app_usage`: `day`, `packageName`, `seconds` (exported/imported; not surfaced in UI yet).
- `SessionRepository.record()` ignores sessions shorter than 5 s and subtracts break seconds.
- Prefs: one `SharedPreferences` file `kaizenly` (`core/Prefs.kt`) — bags, routines, session
  state, break state, settings pass, purchases/parachutes, streak state, settings.

---

## 21. Known gaps / current limitations

These are honest open items, not hidden behaviour:

1. **Delete account**, **Privacy Policy** and **Terms of Service** in the
   Profile sheet are placeholders (toast / TODO). (Google sign-in and "Leave a
   review" were removed in the free version, 2026-11-10.)
2. X and Website URLs in Info are placeholders pending user input.
3. Streak-widget overflow: the widget used to cap its number at 28 even with a 366-day tower;
   fixed 2026-11-17 by taking the number from the home badge's full-history streak source.
   **Device-verified**: the launcher widget reads 366 and the 3-digit label + extra-row/DST_OUT
   fade render correctly. Tower multi-floor scrubber was live-verified with 366 days / 53 floors,
   and the Tower pill reads 366 at scroll 0 (matches Blockit).
4. Final motion QA pass (slide/celebration transitions) still pending.
5. Bottom-nav bag badge: **DONE 2026-11-17** — the Bag nav item now shows the same 6dp
   accent square as Blockit's `nav_bag` badge (2dp rounded corners, 200ms scale) whenever the
   parachute count hits 0; device-verified on both sides (0 → dot, 98 → dot gone).
6. Billing / Play Integrity / Firebase are intentionally absent; purchases and premium are
   local flags (documented in `kaizenly/SPEC.md` §10–§11).
7. App-usage table is stored and backed up but no UI reads it yet.
8. Blockit's "protection off" / "protection stuck" notifications (fired from `j9.a.onTimeTick`
   via `x.M()` / `x.N()`) are deliberately absent — Kaizenly's watchdog + block-screen re-show is
   the safety net. See `kaizenly/SPEC.md` §14.4.

---

## 22. blockit-cloned vs Kaizenly-original

| Feature | Origin |
|---|---|
| Session model, timer, presets, wheel, block screen, enforcement, celebration, bags, picker, routines, stats, tower, settings, onboarding, profile layout, premium flow, sounds, widgets, haptics timings, theme palettes | **[B]** blockit 2.2.7 |
| 30-minute break + scaled full-exit cost, break pill/read-only sheet | **[K]** Kaizenly (2026-11-05) |
| Backup export/import (JSON format v1) | **[K]** Kaizenly |
| Parachute streak rewards + backup signature verification (anti-tamper) | **[K]** Kaizenly (2026-11-10) |
| Custom in-app toast (`ToastManager` / `KaizenToast`) | **[K]** Kaizenly polish |
| Kaizenly branding, pixel wordmark, DM Sans, Info/Credits page, app icon | **[K]** Kaizenly |
| Session “exit” sheet copy, break notification strings | **[K]** Kaizenly |

> The break feature and backup must survive any future blockit parity pass — they are
> documented in `SESSION_BREAK_FEATURE.md` and `kaizenly/SPEC.md` §14.
