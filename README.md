# Kaizenly

> **Kaizenly — thoda behtar, har din.**

Kaizenly is an Android app that blocks distracting apps behind a timed "session" (called a *bag*)
and helps you build a daily focus streak. It is a clean-room reimplementation of the design,
behaviour and animations of **blockit 2.2.7** (`com.hypenet.focused`), built from scratch in
Kotlin + Jetpack Compose with our own code, branding and assets.

This repository contains two things:

| Folder | What it is |
|---|---|
| `kaizenly/` | The Android app (this is the product). |
| `analysis/` | The reverse-engineering workspace used to verify every behaviour of blockit 2.2.7 (JADX output, Apktool resources, reports). |

`blockit+_+stop+phone+addiction_2.2.7_APKPure.xapk` in the repository root is the reference
artifact. It is used **only** as evidence for behaviour, never shipped.

---

## 1. Status

| Area | State |
|---|---|
| Static reverse engineering of blockit 2.2.7 | **Done** — `analysis/REPORT.md` (JADX + Apktool, 6,283 classes, 131 layouts, no native `.so`) |
| Session model, timer, presets, wheel | **Done** — timer and wheel re-verified pixel-by-pixel on a 1080×2400 device |
| Block screen + accessibility enforcement | **Done** — overlay, admin, watchdog, boot restore, shade/recents guards |
| Bags, app picker, allow-list | **Done** |
| Routines (3 routines, scheduler, pre-alerts, widgets) | **Done** |
| Stats (day/week/month) | **Done** |
| Settings, profile sheet, premium screen | **Done** |
| Post-session celebration + share | **Done** |
| Session break + scaled exit (**Kaizenly original — not in blockit**) | **Done (engine + UI), unit-tested, device check in progress** — see [`SESSION_BREAK_FEATURE.md`](SESSION_BREAK_FEATURE.md) |
| Onboarding | **Done** |
| Glance widgets | **Scaffolded** (`RoutineWidgets.kt`), launcher wiring pending |
| Billing products / Play Integrity / Firebase | **Deliberately omitted in v1** (see §7) |

The full live evidence log lives in [`session-summary.md`](session-summary.md); the verified
behaviour specification lives in [`kaizenly/SPEC.md`](kaizenly/SPEC.md).

A complete, code-level inventory of everything the app does (cloned + Kaizenly-original) is in
[`FEATURES.md`](FEATURES.md), and every colour with its role and owning file is in
[`COLORS.md`](COLORS.md).

**One feature is not from blockit.** The 30-minute session break and the time-scaled exit cost
(§2, step 4) were designed by us from a real user problem. blockit 2.2.7 has no such flow — an
exit always costs exactly one parachute and kills the session. The full design, rules and code
map live in [`SESSION_BREAK_FEATURE.md`](SESSION_BREAK_FEATURE.md); do not remove it during a
parity pass.

---

## 2. What the app does

1. **Pick a duration** — 15 min, 45 min, 3 hours or a custom value (3–12 h, premium) using the
   same square preset grid and ruler wheel as the reference app. The pixel countdown fades from
   cream to orange as the duration grows (0 → 180 min).
2. **Pick a bag** — a bag is a named set of apps. When a session starts, every app inside the
   active bag is blocked.
3. **Start the session** — slide the footer to start; a floating pill overlay stays on screen.
   Blocked apps show the block screen with a countdown, +15 min extend (hold, costs a parachute),
   a soundscape pager and slide-to-exit (costs a parachute).
4. **Leave without losing the session (Kaizenly original)** — with more than 30 minutes left,
   slide-to-exit asks what you mean: *take a 30-minute break* for 1 parachute (the clock freezes,
   the block returns by itself; a routine session keeps its fixed window instead) or *end the
   session* for `1 + ceil(hours left)` parachutes. During a break the routine tab shows a small
   accent `BREAK mm:ss` pill that opens a read-only status sheet.
5. **Earn the celebration** — when the session ends, the timer glass shows DONE (or SOS if you
   used a parachute), stats and the week streak animate in, and the footer grows into a white
   done pill. A share button exports the celebration card as a PNG.
6. **Keep the streak** — the daily target is 1 minute (5 on the very first day); the week always
   starts on Monday; streak days render as a white tile with an orange inset.

Blocking is enforced by an `AccessibilityService` (window/app detection + back/home), a
foreground service + overlay, a device-admin receiver and a watchdog alarm, mirroring the
enforcement order verified in blockit (`SPEC.md` §5–§9).

---

## 3. Architecture

```
com.kaizenly.app
├── KaizenlyApp.kt / MainActivity.kt      app entry, block-screen + celebration routing
├── core/                                 Prefs, permissions, time helpers
├── data/                                 Room: sessions (day, planned, actual seconds)
├── engine/
│   ├── LockManager / LockService         session lifecycle, foreground lock service
│   ├── BlockAccessibilityService         app detection, shade + recents guards
│   ├── OverlayController                 floating pill window
│   ├── AllowedPackages                   allow-list + essential whitelist
│   ├── RoutineScheduler, Reminders       routine alarms, pre-alerts, streak reminder
│   ├── AdminReceiver, BootReceiver, WatchdogReceiver, Silence, Soundscape
├── ui/
│   ├── HomeShell                         header, tab bar, navigation
│   ├── components/                       PixelText (+ SquareTimer), Controls, Glyphs
│   ├── screens/                          Session, Bags, Routines, Stats, Settings,
│   │                                     ProfileSheet, Premium, BlockScreen,
│   │                                     CelebrationScreen, Onboarding, RoutineWidgets
│   └── graphics/                         app-icon loading
└── theme/                                dark/light palettes, haptics composition local
```

**Design tokens** (verified from blockit resources and live colour sampling):

| Token | Value |
|---|---|
| Side margin | 12 dp |
| Large corner | 24 dp |
| Small corner | 12 dp |
| Rail gap | 12 dp |
| Grid ratio (session middle) | `0.86 × width` |
| Dark palette | background `#201D1A`, surfaceBright `#332A27`, surfaceVariant `#272320`, accent `#F47442`, deep orange `#F55314`, cream `#FBECE1`, outline `#807A7A` |
| Light palette | background `#E0E0E0`, surfaceBright `#FFFFFF`, surfaceVariant `#DBDBDB`, accent `#F55314`, text `#2C2A29`, outline `#615B5A` |

---

## 4. The countdown (verified)

The big timer is not a font. blockit draws it with `it.mirko.widget.numbers.SquareNumber`:
thirteen square `View`s per digit, moved onto a 3×5 grid. Kaizenly reproduces the same geometry
in Compose (`SquareTimer` in `ui/components/PixelText.kt`).

- Cell size: `floor(min((w − 28 dp) / 17, (h − 8 dp) / 5))` dp, then `round(cell × density)` px
  (`HomeActivity.a1()` → `F(int)` → `SquareNumber.setSizeMultiplier`). On a 1080×2400 / 480 dpi
  device this is **15 dp = 45 px**.
- Layout: `digit | 1-cell gap | digit | colon | digit | 1-cell gap | digit` = **17 cells = 765 px**,
  centred in the timer container.
- The colon is the same 3-cell-wide slot, but only its middle-column cells on rows 1 and 3 are
  drawn (`SquareNumber.e()`), at **alpha 0.7**.
- Digits are solid squares with **no gaps**.
- Colour: `lerp(colorOnSurface, colorPrimaryContainer, min(minutes, 180) / 180)` (`HomeActivity.E2`),
  so 34 minutes on the dark theme renders exactly `#F9D5C2`.
- Geometry: glass margins 16 dp top / 12 dp bottom / 12 dp sides, corner 24 dp, 12 dp inner
  padding, `timerContainer` 12 dp margins → the glass-to-grid gap is 24 dp on screen.

The ruler wheel matches `it.mirko.widget.HapticSlider.onDraw`: 60 lines at a `height/30` pitch,
2 dp round stroke of `colorOnSurfaceVariant` at alpha `30/255`, inset `24 dp + half stroke`; the
orange band is 6 dp, inset 2 dp further, drawn at `shift ± height/2`; in custom mode it blinks
between alpha 1.0 and 0.12 on a 920 ms linear repeat.

---

## 5. Build

Requirements:

- JDK 17 (`C:\Android\jdk-17` in this workspace)
- Android SDK 35, build-tools + platform-tools
- Windows PowerShell (commands below), or any shell with the same Gradle tasks

```powershell
$env:JAVA_HOME="C:\Android\jdk-17"
cd kaizenly
.\gradlew.bat :app:assembleDebug --console=plain
```

APK output: `kaizenly/app/build/outputs/apk/debug/app-debug.apk`

Install on a connected device:

```powershell
adb install -r kaizenly\app\build\outputs\apk\debug\app-debug.apk
adb shell am start -n com.kaizenly.app/.MainActivity
```

Stack: Kotlin 2.0.21, Compose BOM 2024.12.01, AGP 8.8.2, Gradle 8.10.2, minSdk 28,
compileSdk/targetSdk 35, Room 2.6.1 (KSP), DataStore, Glance 1.1.1, Billing 7.1.1.

---

## 6. Verifying against blockit

The reference app is decompiled in `analysis/`:

- `analysis/jadx/sources/` — Java sources (R8-obfuscated packages, readable app classes).
- `analysis/apktool2/res/` — all resources: layouts, dimens, styles, colours, drawables.
- `analysis/apktool2/smali/` — smali when JADX output is ambiguous.
- `analysis/REPORT.md` — package facts, obfuscation notes, difficulty assessment.

Rules used for every feature:

1. Read the blockit layout + the activity/widget code that drives it.
2. Write the behaviour down in `SPEC.md` (or `session-summary.md` for work-in-progress).
3. Implement it in Kaizenly.
4. Install on the phone, screenshot, and compare pixel measurements (bounds, colours, radii,
   font sizes) against the decompiled values and the live blockit screenshots.

Nothing in the UI is guessed: if a value cannot be found in the resources or the code, it is
recorded as an open question instead of being invented.

---

## 7. Known deviations (v1)

| Area | Deviation | Reason |
|---|---|---|
| Billing / premium | Premium and parachutes unlock locally in debug builds; no Play Billing products | Keeps the app testable without a Play Console |
| Firebase / analytics / Play Integrity | Omitted | Not needed for the blocking feature set |
| Give-back / cloud | Device-local only | Same core behaviour, no account dependency |
| Week grid inversion | blockit's `z16/z13` inversion is treated as a decompiler artifact; streak ring > today > future > past-completed | Matches the intended visual order in the celebration spec |
| Branding / assets | Own `KAIZENLY` wordmark, own icons, own strings | No blockit assets are copied |
| Session break + scaled exit | **Added by design, not present in blockit** | A real user problem: a routine session could only be cancelled, never paused. Full design in [`SESSION_BREAK_FEATURE.md`](SESSION_BREAK_FEATURE.md) |

---

## 8. Roadmap

- [ ] Finish the Glance widget wiring (bag + routine widgets).
- [ ] Play Billing product wiring for premium / parachutes (behind a flag).
- [ ] Settings "Info" / About screen.
- [ ] Countdown digit slide animation (`SquareNumber.setNumberAnimate`).
- [ ] Wheel overshoot shake at the min/max limits.
- [ ] Optional "resume now" action on the break status sheet (left out of v1 on purpose).
- [ ] Automated screenshot diff harness for CI (device + `screencap` + PIL bounds check).

---

## 9. License / attribution

Kaizenly is an independent project. blockit 2.2.7 is the reference product of another developer;
its APK is included in this workspace only as reverse-engineering evidence. No blockit code,
assets or trademarks are used in the shipped app. The `ic_chevron_left` vector uses the geometry
of the standard Material `navigate_before` icon (Apache 2.0).
