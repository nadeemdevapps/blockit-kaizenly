# Tiny Animations Parity — Kaizenly vs Blockit 2.2.7

Read-only analysis. No source code changes. Evidence from decompiled target (`analysis/jadx`, `analysis/apktool2`) compared against Kaizenly (`kaizenly/`).

## Scope
- Only **tiny/small** animations: toasts, pop-ups, icons, sliders, nav bars, buttons, press feedback, haptics, micro-motions.
- Major/large animations are already reverse-engineered and out of scope here.

## Method
- For each candidate: locate target evidence (file + method/resource), record exact values, then check Kaizenly equivalent.
- Update this file after every analysed item (small loops).
- Status legend: `MATCHED`, `PARTIAL`, `MISSING`, `N/A` (not applicable to Kaizenly).

## Summary table
| # | Item | Target evidence | Kaizenly status |
|---|------|-----------------|-----------------|
| 1 | Custom toast (MaterialCardView) | HomeActivity.i2 | MISSING (uses system Toast) |
| 2 | Nav bar icon AVD morphs + session icon rotation | o9.b.setMenuItemSelectedAnim | MISSING (static glyphs) |
| 3 | Press haptics timing | HapticCard/Button/FAB | PARTIAL (KaizenHaptics values differ) |
| 4 | Splash logo (BlockLogoSplash) | StartActivity.onResume | MISSING (no splash screen) |
| 5 | Parachute count flip | HomeActivity parachute update | MISSING (no rotationX flip) |
| 6 | Sound box nudge | HomeActivity sound switch | MATCHED |
| 7 | Disabled tile shrink | HomeActivity tile disable | MISSING/unclear |
| 8 | Tower back-arrow rotation | n2 tower container | MISSING |
| 9 | Bottom-nav icon morphs | o9.b.setMenuItemSelectedAnim | PARTIAL |
| 10 | Routine timer tile assembly | TileDisplay/TileWord | MATCHED |
| 11 | Toolbar chute pill glow pulse | HomeActivity toolbarChutePill | MISSING |
| 12 | Profile chip enter | z8.e3.g | PARTIAL/MISSING |
| 13 | Onboarding transition set | BoardingActivity | MISSING (most) |

## Detailed findings

### 1. Custom toast (MaterialCardView)
- **Target evidence:** `it.mirko.activities.HomeActivity.i2(String, boolean)` (line ~5067).
  - Container: `MaterialCardView`, radius `19dp * density`, cardElevation `6dp*density` (or 0 if error/red variant `z6`).
  - Colors: bg `colorOnSurface` (normal) / `-855828` (error), text `colorSurface` / `-15066598`.
  - Text: 13sp, padding 12dp x / 6dp y.
  - Layout: `FrameLayout.LayoutParams(-2,-2, Gravity.BOTTOM_CENTER)`, bottomMargin `24dp*density + V`.
  - Enter: alpha 0→1 + translationY `12dp*density`→0, 240ms, interpolator `a9.a.f168b`.
  - Auto-dismiss: 2600ms delayed runnable.
  - Exit: alpha→0 + translationY `10dp*density`, 220ms, interpolator `a9.a.f169c`, then remove view.
  - Duplicate message handling: if same text shown again, cancel anim, reset alpha/translation, reset 2600ms timer.
- **Kaizenly:** Uses `android.widget.Toast.makeText(...).show()` in `ProfileSheet`, `RoutinesScreen`, `SettingsScreen`. No custom animated toast.
- **Status:** MISSING.
- **Notes:** Porting would require a composable overlay toast with the above timings. Not blocking core function.

### 2. Navigation bar icon AVD morphs + session icon rotation
- **Target evidence:** `o9.b.setMenuItemSelectedAnim(boolean)` (nav item).
  - Selector pill alpha: ValueAnimator 0→1 over 340ms, interpolator `a9.a.f167a`.
  - Icon tint: `colorOnSecondaryContainer` (selected) vs `colorSecondaryContainer` (unselected).
  - `nav_bag`: switches to `R.drawable.avd_bag_handle` (animated-vector: pocketLeft/right + body) and `start()`.
  - `nav_stats`: `avd_stats_bars` (barLeft/right/mid) + maskStats alpha cleared.
  - `nav_control`: `avd_control_tiles` (8 targets: tiles + p*).
  - `nav_session`: `ObjectAnimator` rotation 0→-22→16→-9→4→0, 640ms, interpolator `a9.a.f167a`.
  - Badge scale starts at 0 (scaleX/Y 0).
  - Haptic: `Vibrator` available in AltNavigationBar (item-level not shown here).
- **Kaizenly:** `HomeShell.BottomNav` uses `animateFloatAsState` pill alpha (tween 220) and glyph scale (0.9→1.0, tween 220). Icons are static `NavGlyph` composables; no AVD morphs or session rotation.
- **Status:** PARTIAL (pill alpha + glyph scale present; AVD morphs and 640ms session rotation MISSING).
- **Notes:** Kaizenly durations differ (220ms vs 340ms). Consider aligning pill alpha to 340ms + `a9.a.f167a` if visual parity desired.

### 3. Press haptics timing
- **Target evidence:**
  - `it.mirko.widget.HapticCard`: touch-down 1ms amplitude -1; click 10ms amplitude -1 (if haptics enabled via `d8.h.w()`).
  - `HapticButton`: touch-down 3ms.
  - `HapticFAB`: touch-down 20ms.
  - `SledSwitch.c(boolean)`: waveform on/off (10ms@110 + 22ms@255 vs 30ms@90).
- **Kaizenly:** `KaizenHaptics`: tap 10ms@90, press 8ms@default, tick 6ms@60, knobStep 5ms@default, knobWall 16ms@default; `PressScale` calls `haptics.tap()` (10ms@90).
- **Status:** PARTIAL (values close but not identical; amplitude defaults differ).
- **Notes:** Exact parity not required for function; haptic feel differs slightly.

### 4. Splash logo (BlockLogoSplash)
- **Target evidence:** `StartActivity.onResume()` (onboarding_done path): resets logo alpha/scale to 1, then `postDelayed(..., 60ms)` and `animate().alpha(0).scaleX(0).scaleY(0).setStartDelay(2300ms).setDuration(300ms).setInterpolator(a9.a.f169c)`.
- **Kaizenly:** No splash screen; `MainActivity` goes straight to `KaizenlyRoot`.
- **Status:** MISSING (not implemented at all).
- **Notes:** Optional; app currently skips splash. If desired, implement a 2.3s hold + 300ms shrink/fade.

### 5. Parachute count flip
- **Target evidence:** `HomeActivity` parachutes update: `TextView` cameraDistance `density*8000`, `animate().rotationX(-90).translationY(o0(10)).setDuration(220).setInterpolator(a9.a.f169c)` with end action; posts next update after 700ms.
- **Kaizenly:** `BlockScreen` has `ChuteContent(count = prefs.parachutes)` but no rotationX flip found (grep `rotationX` = 0).
- **Status:** MISSING (minor micro-animation).

### 6. Sound box nudge (soundscape switch)
- **Target evidence:** `HomeActivity`: `soundBox.animate().cancel(); setTranslationX(0); translateX(-o0(4))` for 45ms then `n9.a` (returns to +4dp over 55ms then 0 over 60ms, EaseFast) — comment in Kaizenly already documents it.
- **Kaizenly:** `BlockScreen` documents and implements equivalent nudge (EaseFast cubic bezier).
- **Status:** MATCHED.

### 7. Disabled tile shrink
- **Target evidence:** `HomeActivity`: when a child view is not visible (`visibility != GONE`? condition `!= 8`), `child.animate().alpha(0).scaleX(0.7).scaleY(0.7).setDuration(100).setInterpolator(a9.a.f169c)`.
- **Kaizenly:** No equivalent 0.7 scale + alpha fade found (only pressScale 0.94).
- **Status:** MISSING/unclear (needs context on when tiles get disabled).

### 8. Tower back-arrow rotation
- **Target evidence:** `it.mirko.widget.n2` (Tower container): when scroll threshold crosses 24dp, `findViewById(R.id.towerBack).animate().rotation(z10?0:90).setDuration(260).setInterpolator(a9.a.f167a)`.
- **Kaizenly:** `TowerScreen` has a back button but no rotation animation found (`rotation(` grep = 0).
- **Status:** MISSING (minor).


- SoundBars — matched in `BlockScreen.kt` (4 cols, 4 dp squares, 2 dp gaps, sine heights).
- SledSwitch — ported in `Controls.kt` (260ms tween, FastOutSlowInEasing).
- DayFaders / Tower scrubber — ported (`TowerScrollScrubber`, `RoutineDayFaders`).
- AdvanceLever — ported in `OnboardingScreen.kt`.
- RombiKnob — ported (`RoutineWidgets.kt`).
- ThemeSelector — ported (`Controls.kt` / Settings).
- TimelineBar — ported (`RoutineWidgets.kt`).
- SwipePager — replaced by Compose `HorizontalPager` (BlockScreen sound selection).
- PressScale — ported (`Controls.kt`, downScale 0.955, 90ms down / 240ms overshoot).

### 9. User-observed: bottom-nav tab switch icon morphs
- **Target evidence:** `o9.b.setMenuItemSelectedAnim` — selector pill alpha 340ms; `nav_bag`→`avd_bag_handle`, `nav_stats`→`avd_stats_bars`, `nav_control`→`avd_control_tiles`, `nav_session`→`ObjectAnimator` rotation 0/-22/16/-9/4/0 over 640ms.
- **Kaizenly:** `HomeShell.BottomNav` animates pill alpha (220ms) + glyph scale (0.9→1.0, 220ms); icons are static `NavGlyph`s (no AVD morphs / session rotation).
- **Status:** PARTIAL (pill + scale present; AVD morphs + session rotation MISSING).
- **User observation:** Correct — the bag icon morphs on tab select.

### 10. User-observed: routine tab upper timer assembling from scattered tiles
- **Target evidence:** `TileDisplay` / `TileWord` appear 0..1 over 250ms; each cell pops scale 0→1 over 150ms after a 0..100ms hash delay (`TileDisplay.d(x,y)`).
- **Kaizenly:** `PixelText.kt` `TileWord` implements appear 250ms, 150ms pop, 0..100ms `cellDelay` — matched.
- **Status:** MATCHED.
- **User observation:** Correct.

- FallingSquaresView, TileNumberView, TearDashesView — unused in target code (definitions only).
- FlashViewBlue/Yellow — only EasterEgg activity; not main flow.
- Password show/hide AVD (`avd_show_password`/`avd_hide_password`) — Kaizenly has no password fields.
- ConsentCheck — no consent UI in Kaizenly.
- BagTiles fill animations — not yet assessed in detail (Kaizenly BagsScreen uses different tile model).

### 11. User-observed: toolbar chute pill glow pulse
- **Target evidence:** `HomeActivity` (when `i3==0` / session just completed): `toolbarChutePill` card background animates from `colorSurfaceBright` to `blend(colorSurfaceBright, colorPrimaryContainer, 0.55)` over 3400ms, linear, with update listener `pow(0.5 - cos(value*2π)*0.5, 0.55)` (cosine pulse). On animation end, if still active, restarts after 2000ms delay (`H1` flag).
- **Kaizenly:** No `toolbarChutePill` glow/pulse found (`glow` grep = 0).
- **Status:** MISSING.
- **User observation:** Correct — the parachute capsule glows (pulses) repeatedly.

### 12. Profile chip enter (account capsule)
- **Target evidence:** `z8.e3.g`: view alpha 0→1, translationY 16dp→0, scale 0.9→1.0, startDelay per item (120ms/235ms), duration 360ms, `OvershootInterpolator(1.7)`.
- **Kaizenly:** `ProfileSheet` uses Compose; no equivalent overshoot scale-in found (grep `Overshoot` only in PressScale).
- **Status:** PARTIAL/MISSING (needs check if ProfileSheet has entrance animation).

### 13. BoardingActivity (onboarding) animation set (verified)
Raw `.animate()` calls from `it.mirko.activities.BoardingActivity`:
- Page swap: outgoing `translationX(-i)` 300ms; incoming `translationX(+i)` 300ms, interpolator pathInterpolator, end action.
- Permission icon/card reveal: `alpha 1, scaleX 1, scaleY 1` 300ms, `a.f168b`.
- Permission card exit: `translationX(J0 - width*0.75), alpha 0` 430ms, `a.f169c`.
- Text/icon row exit: `translationY(i8*f), alpha 0` 120ms, `a.f169c`; re-enter `translationY 0, alpha 1` after 90ms delay, 260ms, `a.f168b`.
- Header exit: `translationY(-70dp), alpha 0` 320ms, pathInterpolator.
- List item exit: `translationX(-f), alpha 0` 150ms, pathInterpolator; re-enter `translationX 0, alpha 1` after max(0,360) delay, 300ms, `a.f168b`.
- Secondary row exit: `translationY(18dp), alpha 0` 130/150ms; re-enter after delay+60ms, 300ms.
- SlideToStart handle: `translationX 0` 420ms, `a.f167a`.
- Title card exit: `translationX(-i), alpha 0` 130ms; re-enter 260ms.
- Final fade-out: children `alpha 0` 200ms; overlay `alpha 1` 380ms after 180ms; done card `alpha 1` after 260ms, 320ms.
- Status toast/row: `translationY(-f), alpha 0` 140ms; re-enter `translationY 0, alpha 1` 280ms.
- **Kaizenly:** `OnboardingScreen` has button color tween 200ms, dragY 140/200/240ms, AdvanceLever; none of the above enter/exit choreography.
- **Status:** MISSING (most onboarding transitions).
- **Notes:** Kaizenly onboarding is simpler; porting all choreography is large.

## Next loops

