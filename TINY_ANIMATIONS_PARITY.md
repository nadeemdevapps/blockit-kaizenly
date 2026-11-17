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
| 1 | Custom toast (MaterialCardView) | HomeActivity.i2 | **MATCHED** (custom Compose card; routine ON/OFF notices verified on device, lifted clear of nav) |
| 2 | Nav bar icon AVD morphs + session icon rotation | o9.b.setMenuItemSelectedAnim | **MATCHED** (pill/tint, bag/grid/stats morphs, session rotation; device-verified) |
| 3 | Press haptics timing | HapticCard/Button/FAB | PARTIAL (KaizenHaptics values differ) |
| 4 | Splash logo (BlockLogoSplash) | StartActivity.onResume | MISSING (no splash screen) |
| 5 | Parachute count flip | HomeActivity parachute update | MISSING (no rotationX flip) |
| 6 | Sound box nudge | HomeActivity sound switch | MATCHED |
| 7 | Disabled tile shrink (valigia pill collapse) | HomeActivity.e1 via Q() | **N/A-flow** (Kaizenly home has no valigia pill) |
| 8 | Tower back-arrow rotation | n2 tower container | MISSING |
| 9 | Bottom-nav icon morphs | o9.b.setMenuItemSelectedAnim | **MATCHED** (bag/grid/stats morphs and session rotation; device-verified) |
| 10 | Routine timer tile assembly | TileDisplay/TileWord | MATCHED |
| 11 | Toolbar chute pill glow pulse | HomeActivity toolbarChutePill | MISSING |
| 12 | Profile chip enter | z8.e3.g | **MISSING** (confirmed — no ProfileSheet entrance anim) |
| 13 | Onboarding transition set | BoardingActivity | MISSING (most) |
| 14 | Chute count pop (1.35× scale) | HomeActivity.u ~6543 (controlChuteCount) | **MATCHED** (BagsScreen count pops 1.35×/130ms → Overshoot 240ms on increase) |
| 15 | controlChuteBadge dot scale-in 200ms | HomeActivity.u ~6624 + nav_bag badge | **MATCHED** — supply-box dot + BottomNav bag badge both scale 0↔1 200ms at 0 chutes (device-verified 2026-11-17) |
| 16 | warning_parachutes icon scale toggle | HomeActivity.u 6604–6619 | **N/A** (dead in target — id never in any layout) |
| 17 | Top-sheet window slide (profile dialog) | res/anim/top_sheet_in·out + z8.c3 | MISSING (Kaizenly ProfileSheet has no enter/exit anim) |
| 18 | Profile chip/avatar press (0.8/120ms) | z8.c3.dispatchTouchEvent | PARTIAL (rows use PressScale 0.955/90) |
| 19 | Wheel end-stop wobble + waveform haptic | HapticSlider 209–215 | **MATCHED** (MinuteWheel wobble keyframes 300ms + 3-pulse waveform at min/max) |
| 20 | Alarm icon rotate-in −24°→0° 900ms | HomeActivity 5937–5938 | **N/A-flow** (Kaizenly has no routine-off notice at all — flow MISSING) |
| 21 | Top pill slide ±280ms (streakBadge/chutePill) | HomeActivity.q2 6145–6172 | **N/A-flow** (session start covered by BlockScreen; only tower-toggle alpha, instant) |
| 22 | SquareNumber cell pop out 170ms / in 240ms (hash delay) | SquareNumber.a()/c() 439–461 | **MISSING** (session timer page-switch choreography; Kaizenly SquareTimer static) |
| 23 | TickerView digit roll 300ms (robinhood ticker) | z8.i2 185–193; onboarding `passengerTicker` | **N/A** (both dead in target — null-guard / never wired) |
| 24 | Widget-wheel button press/pop | d9.k 46–66 (delete) + 68+ (extendBox) | **MATCHED** — extend card + wheel delete press (0.88/110ms, 10/6ms haptic); delete-swipe row not ported |
| 25 | Stats graph draw-in + stepper button toggle | StatisticsGraph.k()/j() | **MISSING** (verified static in Kaizenly) |
| 26 | Best-card shape tumble + enter/exit | HomeActivity.b1 / z8.f0 (bestCard) | **MISSING** (StatsScreen has no bestCard) |
| 27 | 100-day gift rain + spinning dialog | q1 case1 via n2.b (≥100 days) | **MISSING** (help text promises it) |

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
- **Kaizenly:** `ToastManager` drives a root-level Compose card; all toast calls in `ProfileSheet`, `RoutinesScreen`, and `SettingsScreen` use it. It keeps the duplicate-message timer reset, 19dp radius, 6dp elevation, 13sp text, and 240/220ms enter/exit with the 2600ms timeout. The card now grows from 0.9 scale while rising from below; it shrinks to 0.9 while dropping on exit.
- **Overlay fix (2026-11-02):** Only compose the card while a message is present; `Card` clips its background to the rounded shape. The toast stays bottom-center but is lifted above the 64dp bottom nav plus breathing room (96dp overlay inset in addition to its 24dp toast margin), so it no longer covers the nav icons.
- **Device verification (2026-11-02):** Routine ON and OFF each trigger the custom dark `surfaceBright` card (`Routine on · 10h from 23:30` / `Routine off`) and it appears above, not over, the nav bar. Confirmed by screenshot after real vertical-drag toggle. No system cream toast is shown.
- **Status:** **MATCHED** (all toast entry points use the custom overlay; routine ON/OFF GUI-verified).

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
- **Kaizenly:** `HomeShell.BottomNav` pill alpha + tint use `tween(340, EaseA)` (= `a9.a.f167a`); glyphs remain at their normal 24dp size. `BagGlyph`, `GridGlyph`, and `StatsGlyph` now reproduce the AVD motions with Canvas. Grid cells reveal at 0/90/180/270ms with their verified 140ms fillAlpha and 170ms translateY; stats bars reveal at 0/110/220ms with their verified 320ms overshoot scaleY; bag side panels travel 70/960 of the viewport over 190ms and return over 380ms while its body scales to 0.9 after a 150ms delay. The session glyph retains its 640ms rotation keyframes.
- **Item / pill width animation (2026-11-02, DONE + device-verified):** `o9.b.a(float)` grows the selected item 48→72dp and its selector 40→64dp on the same 340ms `f167a` ValueAnimator. Kaizenly now animates both with `animateDpAsState(..., tween(340, EaseA))` (`navItemW` / `navPillW`), so the bar re-flows and the glyph slides. Resting bar = 6+48×3+72+6 = **228dp** (target 228dp) and stays constant while switching.
- **Geometry fix (2026-11-02):** item row is wrap-content + `padding(horizontal = 6.dp)` inside the 64dp / 32dp-radius card; pill is 48×40dp / 20dp radius → **10dp** inset from card edge, same as target. Device-measured: card x198–881 = 684px = 228dp; stats pill bbox 660–851 × 2160–2279 = 192×120px = **64×40dp**, right inset 30px = 10dp; burst frame caught tab 0's pill still 64dp wide while tab 1 expanded.
- **Light-theme contrast fix (2026-11-02):** `_activity_home.xml` sets `altNavigation` card to `colorSurfaceBright` (light `#FFFFFF`); Kaizenly's light `navBackground` now uses that same verified value instead of matching the page background (`#E0E0E0`). Geometry and dark-theme color are unchanged.
- **Size decision (rejected 2026-11-02):** do NOT adopt Blockit's runtime override `HomeActivity.f1()` (card 64dp→56dp, pill 40dp→~30.8dp, row margins 6dp→4dp). Keep current **64dp card / 32dp radius / 40dp pill / 20dp radius / 6dp margins** — bar will not be made smaller.
- **Status:** **MATCHED** (pill alpha/tint and geometry, Canvas AVD-equivalent icon morphs, and session rotation device-verified on CPH2159; card/pill size decision preserved).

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

### 7. Disabled tile shrink — RESOLVED: valigia pill collapse (2026-11-02)
- **Target evidence:** `HomeActivity.e1(...)` (line 4137, called from `Q(boolean)` line 2920): the home **`valigiaPill`** (bag pill in `_activity_home.xml:109` with `valigiaCells`/`valigiaBagIcon`/`valigiaPhoneSlot`). On collapse (`!z6`, z6 = expanded flag `f4022m2`): each visible child of `valigiaCells` → `alpha 0, scaleX/Y 0.7, 100ms, f169c`. Toggle path: `s.java` case 11 flips `f4022m2` → 8ms haptic (`P0()`) → `Q(true)` expand/collapse. Also `t1.onAnimationEnd` → `Q(false)`.
- **Kaizenly:** no home valigia pill at all (HomeShell grep = only tower pill + nav pill). `BlockScreen.BlockBar` is a static 48dp-cell pill (tap → bag info card, no expand/collapse, no shrink).
- **Status:** N/A-flow (pill expand feature absent; shrink animation has no host). Not worth porting alone.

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
- BagTiles fill animations — assessed 2026-11-02 → section 8b (fill progress on page switch; MISSING in Kaizenly, low priority).

### 11. User-observed: toolbar chute pill glow pulse
- **Target evidence:** `HomeActivity` (when `i3==0` / session just completed): `toolbarChutePill` card background animates from `colorSurfaceBright` to `blend(colorSurfaceBright, colorPrimaryContainer, 0.55)` over 3400ms, linear, with update listener `pow(0.5 - cos(value*2π)*0.5, 0.55)` (cosine pulse). On animation end, if still active, restarts after 2000ms delay (`H1` flag).
- **Kaizenly:** `HomeShell.kt TopBar` parachute pill (right side of top bar, next to `KAIZENLY` wordmark) now pulses: `Animatable` + `LaunchedEffect` animates pill background from `surfaceBright` to `blend(surfaceBright, accent, 0.55)` over 3400ms `LinearEasing`, cosine pulse curve `pow(0.5 - cos(value*2π)*0.5, 0.55)`, restarts after 2000ms delay while `parachutes > 0`. Streak pill (left side) stays static, matching target.
- **Color fix (2026-11-02):** Peak target color is `blend(surfaceBright, accent, 0.55)` (#9d5336 dark theme / #f9a07d light theme), NOT pure accent (#f47442). Glow stays muted at extreme instead of going too dark/bright — matches Blockit's `colorPrimaryContainer` blend at 0.55 factor.
- **Device-verified:** pill color moves smoothly on CPH2159 (burst: RGB(139,76,51)→(66,48,41)→(50,41,38)→(60,45,40)). Screenshots: `blockit-shots\glow-burst-s-1` through `4`.
- **Cold-start fix (2026-11-02):** `snapTo(0f)` moved to AFTER the 2000ms delay (when pulse is dark), so first cycle starts smoothly from 0f — no direct color jumps on app cold start.
- **Status:** MISSING → **IMPLEMENTED (2026-11-02, device-verified)**.

### 12. Profile chip enter (account capsule)
- **Target evidence:** `z8.e3.g`: view alpha 0→1, translationY 16dp→0, scale 0.9→1.0, startDelay per item (120ms/235ms), duration 360ms, `OvershootInterpolator(1.7)`.
- **Kaizenly:** `ProfileSheet` has **no entrance animation at all** (confirmed via items 17/18 — composed instantly in a Box, no slide, no per-item stagger).
- **Status:** MISSING (confirmed 2026-11-02 — pair with item 17 when porting).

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

## Detailed findings (new — exploration round 2, tracked before context runs out)

### 14. Chute count pop (1.35× scale) — RESOLVED LOCATION (2026-11-02)
- **Target:** `HomeActivity.u(int)` ~6543: `toolbarChuteCount` + `controlChuteCount` setText; pop fires only on **`controlChuteCount`** when count increases (`i3 > x1`): `scale 1.35, 130ms, f168b`, end → back to 1.0 (240ms Overshoot(3.0), `z8.x` case 0). `g0` TickerView also updated (dead — see 23). Note: Blockit's **control tab** (`_include_bag.xml` = control page: chute info card + buy tiles) doesn't exist in Kaizenly — buy-chutes UI lives in **BagsScreen supply row**.
- **Kaizenly:** `BagsScreen` chute count now pops: `Animatable` snap 1.0 → 1.35 (`tween(130, EaseFast)` = `f168b`) → 1.0 (`tween(240, Overshoot30)` = Overshoot(3.0)), fired **only when `parachutes` increases** (`LaunchedEffect` + `prevParachutes`). HomeShell TopBar count stays static (target's toolbar count is static too).
- **Status:** IMPLEMENTED 2026-11-02 (device: count 0→1 observed, pop code path live).

### 15. controlChuteBadge dot scale-in — RESOLVED LOCATION (2026-11-02)
- **Target:** `_include_bag.xml:64` — 8dp square `controlChuteBadge` (end|top of chute info card, initial `scaleX/Y=0`, `colorPrimaryContainer`). `HomeActivity.u(int)` ~6624: `animate().scaleX(count==0 ? 1 : 0)...setDuration(200ms)` — dot appears when chute count hits 0. **Same method also toggles the nav_bag badge:** count==0 → `nav.setBadge(R.id.nav_bag)` + `warning_parachutes` scale 1; count>0 → nav_bag card `scale 0` + warning icon `scale→0`.
- **Kaizenly:** `BagsScreen` supply-box badge animates its `Modifier.scale` 0↔1 (`tween(200)`) with the count. `HomeShell.BottomNav` now also overlays a 6dp square badge (2dp rounded corners, `tween(200)`) on the Bag item, driven by the same `parachutes == 0` signal.
- **Status:** **MATCHED (2026-11-17)** — both halves done and device-verified: 0 chutes → dot visible on the Bag nav item and the supply box; restored to 98 → both gone.

### 16. warning_parachutes icon scale toggle — RESOLVED: dead in target (2026-11-02)
- **Target:** `HomeActivity.u(int)` ~6604–6619: `f4012k0 = findViewById(R.id.warning_parachutes)` (z8.i2:184) — but `warning_parachutes` exists **only in `ids.xml`/`public.xml`, no layout references it** → `findViewById` returns **null** → all scale toggles are null-guarded no-ops. Dead code (icon was planned but never placed in a layout).
- **Kaizenly:** BlockScreen dims the chute row to 0.4 when empty (functional equivalent of "warn when out of chutes").
- **Status:** N/A (dead in target — nothing to port; the nav_bag badge toggle in the same method IS live, counted under item 15).

### 17. Top-sheet window slide (profile dialog)
- **Target:** `res/anim/top_sheet_in.xml`: translate Y −100%→0, **340ms**, `decelerate_quint`. `top_sheet_out.xml`: 0→−100%, **260ms**, `accelerate_quint`. Wired via `Anim.BLOCKIT.TopSheet` → `Theme.BLOCKIT.TopSheet` used by `z8.c3` (profile top-sheet Dialog).
- **Kaizenly:** `ProfileSheet` is composed inside a plain `Box` in `MainActivity` — no enter/exit animation at all (grep `AnimatedVisibility|slideIn` in ProfileSheet/Settings = 0). `KaizenSheet` has 320/220ms EaseFast slide but Profile doesn't use it.
- **Status:** MISSING (profile sheet pops in/out instantly).

### 18. Profile chip/avatar press (0.8 × 120ms)
- **Target:** `z8.c3.dispatchTouchEvent`: touch-down on chip → scale 0.8, 120ms, `a9.a.f168b` + **12ms haptic**; release → scale 1.0, 220ms.
- **Kaizenly:** ProfileSheet rows have PressScale 0.955/90ms→240ms Overshoot(2.4), but the top avatar/account chip itself has no 0.8 press.
- **Status:** PARTIAL.

### 19. Wheel end-stop wobble + waveform haptic — **IMPLEMENTED (2026-11-02)**
- **Target:** `it.mirko.widget.HapticSlider` (used as `@id/wheel` in `_include_session2.xml`): at min/max limit, `ValueAnimator.ofFloat(0, −f/8, f/8, −f/6, f/6, 0)` — a **decelerating side-to-side wobble** of the knob + waveform vibration `{0,10,60,15,60,20}ms / {0,255,0,255,0,255}` (three buzz pulses). Normal ticks: 1–2ms one-shots.
- **Kaizenly:** `MinuteWheel` now has `wobble: Animatable`, fired once per approach to a limit (`wobbleArmed` guard, re-armed when the value moves back inside the range) with `keyframes { 300ms; 0 → −1/8 → +1/8 → −1/6 → +1/6 → 0 }` and `VibrationEffect.createWaveform({0,10,60,15,60,20}, {0,255,0,255,0,255}, -1)`. The accent band is drawn with `wobble.value * 24.dp` horizontal offset.
- **Status:** IMPLEMENTED + **device-verified 2026-11-02** — with the value clamped at min, the accent band's x-range moved 125→134px across a burst capture while `y` stayed fixed; no wobble while mid-range.

### User-requested: Stats rotary tracking + Session preset haptics (2026-11-02)
- **Target evidence:** `it.mirko.widget.RotaryWheel` updates its angle continuously during drag and emits an 8ms default-amplitude haptic when the selected column changes. `it.mirko.widget.HapticSlider` and its animator listener (`k0.java`) animate preset values with `EaseFast`; each changed minute produces a 1–2ms default-amplitude haptic.
- **Kaizenly:** `StatsScreen.RotaryWheel` updates its fractional angle directly while dragging (instead of animating the marker after each selected-index change), then settles with the verified `DecelerateInterpolator(1.6f)` curve; selection changes use an 8ms default-amplitude haptic. Per user feedback, drag sensitivity is now 25% of the source mapping (4× slower); direct taps still select the tapped position. `HomeShell` animates preset duration with the verified `EaseFast` and duration rule, emitting a 1–2ms default-amplitude haptic per changed minute. `KaizenHaptics` preserves Android's `DEFAULT_AMPLITUDE` sentinel instead of clamping it to amplitude 1.
- **Verification:** debug build and 24 unit tests passed; the installed CPH2159 build visibly interpolated the preset countdown (45→15, intermediate 00:20). On-device taps and a vertical swipe on the rotary changed the selected period while the app remained foregrounded. ADB input confirms responsiveness, but cannot verify perceived thumb comfort or physical haptic feel; `dumpsys vibrator` is unavailable on this ColorOS build.
- **Custom duration “i” explanation (no code change):** Blockit's separate `starInfo` control opens custom-duration help. Kaizenly's “i” is currently decorative; the custom tile itself opens the duration editor. Its code was intentionally left unchanged per the approved scope.

### 20. Alarm icon rotate-in (routine alarm-off notice) — **RESOLVED: flow-level gap (2026-11-02)**
- **Target:** `HomeActivity` 5916–5944: pref flag `routine_off_no_exact_alarm` → `showRoutineNoticeIfNeeded` builds a dialog with `ic_alarm` at `rotation −24°` → `animate().rotation(0)` **900ms** `f167a`, alpha 0.45, 56dp, `colorPrimaryContainer`; plus title/body TextViews.
- **Kaizenly:** no `routine_off_no_exact_alarm`, no routine notice flow anywhere (grep = 0). The whole "routine turned off (no exact alarm)" notice is absent — animation can't be ported alone.
- **Status:** N/A-flow — record as **flow gap** for SPEC (Blockit shows a notice when a routine auto-disables; Kaizenly doesn't).

### 25. Stats graph draw-in + stepper button toggle — **VERIFIED MISSING (2026-11-02)**
- **Target:** `it.mirko.widget.stats.StatisticsGraph` (home stats tab, `_include_stats.xml:57`):
  - `k()` line 470–474: each `SparkView` gets a `SparkAnimator` = `ValueAnimator.ofFloat(0,1)`, **200ms** — the line chart **draws in** on data/period change.
  - `j()` line 450–455: period prev/next button `animate().scaleY/X(f).alpha(f)` (f = 0 or 1, default 300ms, `f167a`) — buttons **scale/alpha out** when at the past limit, back in when navigable.
  - Scrub listener enabled (touch scrub on the spark line).
- **Kaizenly (verified):** `StatsGraph` (StatsScreen 259–308) = static tile Canvas, recompose only — **no draw-in**. `PeriodStepper`/`Chevron` (312–377) = static alpha `1f / 0.28f` on enabled — **no scale/alpha animation**. RotaryWheel has 280ms fraction tween (dial selector — separate, already animated).
- **Status:** MISSING (both micro-anims). Note: Kaizenly graph is tile-styled (E1-style) vs Blockit SparkView line — renderer difference already accepted in SPEC/device checks; only the animations are logged here.

### 21. Top pill slide ±280ms (streakBadge / toolbarChutePill) — RESOLVED CONTEXT (2026-11-02)
- **Target:** `HomeActivity.q2(boolean hide, boolean animate)` 6145–6172: streakBadge and toolbarChutePill translate X by ±(140dp + max(Y,Z)) with alpha 0↔1, **280ms**, `f169c` (hide) / `f168b` (show); `animate=false` → instant set.
- **Callers:** `t0(true)` (session start, line 6449 `q2(true, z6)`) → pills **slide out** when a session begins; `v0()` (session exit / celebration → home, line 7383 `q2(false, true)`) → pills **slide back in**. Also `z8.t` 148/285 path.
- **Kaizenly:** session start = `LockManager.start` → fullscreen `BlockScreen` (home underneath, not visible); TopBar pills only toggle `streakBadgeAlpha` for the **tower morph** (instant graphicsLayer alpha — no 280ms slide). During active session the BlockScreen covers the top bar entirely, so the "slide pills out" moment is never seen.
- **Status:** N/A-flow in Kaizenly (BlockScreen covers top bar); the only visible pill alpha change (tower open) is instant — optional micro-polish: animate `streakBadgeAlpha` 280ms. Low priority.

### 10b. Reserve-repair dialog (q1 case 0) — RESOLVED: flow gap (2026-11-02)
- **Target:** `n2.b()` line 187 → `towerRain.postDelayed(q1(case0), 700ms)` on Tower load. Dialog (`q1` case 0, lines 63–130): only when exactly **1 parachute** left + repair needed → `repair_title/body` + CTA. Icon animation: `it.mirko.widget.i2` case 0 — `ic_parachute` starts `translationY = 2.2×(−size)` (above frame), **falls to −0.4×size over 700ms `f167a`**, end action `c` default → icon `alpha 0 + scale 0.5` **240ms** while a block View fades `alpha 1` **240ms** (parachute lands → becomes a block); `handler.postDelayed(this, 3400ms)` → **loops every 3.4s**.
- **Kaizenly:** repair runs **silently** (`MainActivity.runReserveRepair` on home resume + `TowerScreen` LaunchedEffect — no dialog, no icon animation; grep `repair_title|RepairDialog` = 0).
- **Status:** flow gap (dialog itself missing). Animation only matters if the dialog is ported — defer until product decision.

### 22. SquareNumber cell pop — RESOLVED: session timer page-switch choreography (2026-11-02)
- **Mapping (z8.i2 361–367):** `W0→hourLeft, X0→hourRight, Y0→minuteLeft, Z0→minuteRight, f3983c1→timerSeparator, f3973a1→secLeft, f3978b1→secRight`. Layouts: `hourLeft`… in `_include_session2.xml:12–15` (timer glass, session page), `_overlay_content.xml:10`, `_widget_wheel_activity.xml:16`. So these are **the session countdown digits**, not presets.
- **Mechanism = page-switch content choreography** `HomeActivity.m0(page)` (exit) / `d0(page)` (enter), called at `w.java:229`, `HomeActivity:2692` (page transition), `:5736` (after home enter stagger), plus delayed runnables `z8.n1` case0 / `z8.z` default / `z8.g1 415–419`:
  - `m0(0)` → `W0/X0/Y0/Z0.a()` + separator `a()`: all cells **scale→0, 170ms**, per-cell hash delay `(i*2654435761 % 1000)*170/1000` (0–170ms), `f169c` (decel).
  - `d0(0)` → `c(false)`×4 + `c(true)` separator: cells **scale 0→1, 240ms**, hash delay 0–200ms, `f168b`; `c(true)` first sets cells at scattered offsets (`e()`) so they fly from random positions.
  - `m0(1)` → `BagTiles.a(0f, 220ms)`; `d0(1)` → `BagTiles.a(1f, 420ms)` (see below).
  - `m0(2)/d0(2)` → control start/end `TileDisplay.b()/.c()` + `TimelineBar.b(x,0/1)`.
  - `m0(3)/d0(3)` → stats `TileDisplay E0 .b()/.c()`.
- **Kaizenly:** `SquareTimer` (PixelText.kt 155–183) is a **static Canvas** redraw — no cell scale/fly at all. HomeShell uses `HorizontalPager` (pages slide with the pager), so there is no exit/enter content pop on tab switch. `secLeft/secRight` (overlay countdown) also static.
- **Status:** MISSING (cell pop/fly-in on session page enter; whole m0/d0 choreography absent — pager slide is the only motion).

### 8b. BagTiles fill + page-switch fade — RESOLVED (2026-11-02)
- **Target:** `BagTiles.a(float f, long dur)` (lines 86–99): cancels prior `ValueAnimator`, animates field `f4319d` from current→f with **DecelerateInterpolator**, update listener `it.mirko.widget.k` case1 sets `f4319d` + invalidate. Draw path (line 230): `iRound = f4319d * i10`; cells drawn while `f[i17] < iRound` → `f4319d` is a **fill-progress 0..1** (bags fill/empty tile-by-tile, not alpha).
  - Page exit `m0(1)`: `a(0f, 220ms)` — tiles empty out.
  - Page enter `d0(1)`: `a(1f, 420ms)` — tiles fill in.
- **Blink (dead?):** `setBlinkBags(int)` (338–358): `ValueAnimator 0→1, 1100ms, AccelerateDecelerate, repeat REVERSE infinite` → `f4327v`; draw (242) color-evaluates flagged bag indices alternating `surfaceVariant↔primaryContainer` by parity → **alternating blink of specific bags**. No external caller found (grep = definition only) → likely dead code; record but don't port unless a caller turns up.
- **Kaizenly:** `BagsScreen` has active-bag `animateColorAsState(220ms)` + `dotAlpha(220ms)` (selection feedback — fine) but **no fill-progress animation on page enter**; HorizontalPager slide is the only page motion. BagTiles fill = MISSING (minor, pager already moves).
- **Status:** fill progress MISSING (low priority); blink = likely N/A (dead in target).

### 23. TickerView digit roll 300ms (robinhood ticker) — RESOLVED: dead in target (2026-11-02)
- **Target:** `z8.i2` 185–193: `findViewById(R.id.parachuteCount)` → `setAnimationDuration(300)`, `setCharacterLists("0123456789")`, google_sans_bold — **but `parachuteCount` exists only in `_activity_login.xml`** → on home this is `null` (guarded) → dead. `passengerTicker` exists in `_activity_onboarding.xml` (line 12, `ticker_animateMeasurementChange=true`) but **zero code references** (grep across all sources = R.java only) → never wired → dead. Kaizenly has no login screen (N/A).
- **Kaizenly:** no TickerView; onboarding shows static 3x5 step counter ("01".."06") + progress dots — matches target's `counterLabel` static text.
- **Status:** N/A (dead code in Blockit too — nothing to port).

### 24. Widget-wheel button press/pop — RESOLVED (2026-11-02)
- **Target `d9.k` case 0** = `WidgetWheelActivity` **`deletePreset`** touch (WidgetWheelActivity.java:136): press → `scale 0.88, 110ms, f168b` + `vibrate(10ms)`; release → `scale 1.0, 160ms, f168b` + `vibrate(6ms)`. Also target delete-swipe: `H.animate().translationX(−14f, 50ms)` + waveform `{0,30,40,30}/{0,160,0,160}`.
- **Target `d9.k` case 1** = `extendBox` hold card (HomeActivity:6405) — **already fully ported** in Kaizenly `ExtendCard` (BlockScreen 682+): press `scale 0.96/120ms EaseFast`, release snap-back `220ms Overshoot25`, HOLD label `0.4→1.0 260ms Overshoot25` + 1.5s revert, 12-tick hold loop, digit flash 560ms — all present with source comments.
- **Kaizenly WidgetWheelActivity:** delete replaced `.clickable` with `detectTapGestures(onPress = …)` — press: `haptics.tap()` (10ms) + `scale → 0.88` `tween(110, EaseFast)`; release (`tryAwaitRelease()`): `haptics.tick()` (6ms) + `scale → 1.0` `tween(160, EaseFast)`; `onTap` still calls `deleteCurrent()`. Save = `PressScale` (0.955/90).
- **Status:** **MATCHED 2026-11-02, device-verified** (trash icon bbox 42×54 → 36×48 px on press ≈ 0.88×). Delete-swipe (`translationX −14f` + `{0,30,40,30}` waveform) still not ported — Kaizenly deletes by tap, no swipe-to-delete row.

### 25. Stats graph line draw-in
- **Superseded** — resolved version above (2026-11-02): MISSING confirmed (draw-in + stepper toggle).

### 26/27 (old TBD stubs)
- **Superseded** — resolved versions above (2026-11-02): best-card tumble = MISSING; 100-day gift = MISSING.

### 26. Best-card decorative shape tumble + enter/exit — RESOLVED CONTEXT (2026-11-02)
- **Resolved:** `f4025n1` = `R.id.bestCard` (Stats page `_include_stats.xml` line 15 — home stats tab "best day" card). Card contains **3 decorative MaterialCardViews** (80dp diamond rotation 45°/translationY 80; 80×40 pill top-end; 50dp circle rotation 56° start-center) — intentionally scattered per layout.
- **b1() = infinite idle tumble:** children animate to random translation (±W/4, ±H/4), random rotation 0–180, scale 0.5–1.5, duration 300–3300ms, per-index 300ms stagger, `f167a`; end listener `a5.a case 24` **calls b1() again → continuous loop**. Called at home startup (`z8.i2` 799). Effect: the3 floating shapes inside best-card drift/tumble randomly forever.
- **Best-card enter/exit (z8/f0 214–224):** sessions>0 → bestCard `scale 1, alpha 1, translationY 0, rotation 0`, 210ms `f167a` (+ emptyState fades out); sessions==0 → bestCard `scale = (whiteCard+bestCard)/whiteCard + 1`, alpha 0.2, rotation 90°, translateY up, 210ms (card spins away), emptyState fades in. Also `TransitionManager.beginDelayedTransition(whiteCard)`.
- **Kaizenly:** StatsScreen has **no bestCard at all** (grep `best|Best` = 0). Tower help text *mentions* "Reach day one hundred and you will find a surprise" but no gift code exists.
- **Status:** MISSING (whole feature — card + tumble + enter/exit).

### 27. 100-day gift: parachute rain + spinning-chute dialog — RESOLVED CONTEXT (2026-11-02)
- **Resolved:** `q1` runs on Tower (`n2`): case 0 = **reserve-repair dialog** (postDelayed 700ms on tower load; animated repair icon via `i2` handler loop); case 1 = **100-day gift** — trigger `n2.b()` line 271: `days >= 100 && !hundred_gift_given` → sets flag, **+1 parachute** (`hVar.L(o()+1)`), stats refresh, then `towerRain.postDelayed(q1(case1), 900ms)`.
- **Gift animation:** (a) **16 falling parachutes** in `towerRain` FrameLayout — each `ic_parachute` 20–42dp random, alpha 0.35–0.85, random tint (accent/surface), start X random, start Y = −size −random(240), initial rotation ±12°; animate `translationY → screenH` + `rotationBy ±20°`, startDelay random 0–1200ms, duration random 2600–4800ms, LinearInterpolator, end action re-adds (loops). (b) **Dialog**: 64dp chute icon **spins continuously** (ValueAnimator 0→2π, 2600ms, repeat −1, linear); "+1" text pops `scale 0→1`, startDelay **650ms**, duration **380ms**, `f168b`; title "100 days in a row!" + body + CTA button (`hundred_title/body/cta`).
- **Kaizenly:** help copy references the surprise (TowerScreen 913) but NO gift trigger, rain, or dialog exists (grep `hundred|100 days` = help text only).
- **Status:** MISSING (trigger + rain + dialog). High-value: user-facing promise already written in help text.

### 9b. Bottom-sheet drag-handle press (0.8×) — **IMPLEMENTED (2026-11-02)**
- **Target:** `it.mirko.widget.q` line 41 / `x0` line 43: handle `scaleX/Y → 0.8, 120ms` on grab; line 50/52: `→ 1.0, 150ms` on release.
- **Kaizenly:** `KaizenBottomSheet` owns `handleScale: Animatable(1f)` + `handlePressed` state; `SheetHandle` reports pointer state from `awaitPointerEvent(PointerEventPass.Initial)` (whole handle strip = grab area) and the 32×4dp pill is drawn with `Modifier.scale(handleScale.value)` — 0.8 in 120ms, 1.0 in 150ms.
- **Status:** IMPLEMENTED + **device-verified 2026-11-02** (Tower help sheet: handle pill 96px → 76px while held = 0.79×, back to 96px on release).

## Additional evidence inventory (round 2 — for future loops, not yet statused)

- **Overshoot usages beyond file:** `d9.k` 260ms/2.5 + 180ms/2.0; `z8.x` 240ms/3.0 (chute pop) + 260ms/2.5 (extend label re-enter); `z8.w1` 220ms/2.5; `z8.g0`, `z8/b` ×3 = 240ms/2.4 generic; `z8.e3` 360ms/1.7 (profile enter, = item 12); `SlideToStart` 220ms/2.2 ×2; `RotaryWheel` 220ms/2.2 ×2; `RombiKnob` 240ms/3.2; `AdvanceLever` 240ms/1.6; `ThemeSelector` 220ms Overshoot(2.2) (ported — Controls.kt ThemeOvershoot); `LoginActivity` AnticipateOvershoot (N/A).
- **Kaizenly overshoot equivalents found:** ThemeOvershoot (220ms), OvershootEase (240ms/2.4), BlockScreen Overshoot25/30, ProfileSheet row press (matches), RoutineWidgets KnobOvershoot.
- **SlideToStart press:** scale 0.94→120ms down / 180ms up + 0.97/110ms variants + snap 420ms `f167a` (item covered under onboarding/lever port; PressScale 0.94 exists per summary).
- **Bottom-sheet drag handle:** `it.mirko.widget.q` + `x0`: handle scale→0.8 120ms on grab, →1.0 150ms on release (KaizenSheet `SheetHandle()` = static 32×4dp — MISSING small press feedback).
- **Home enter stagger (target):** `z8.g1` 247–253: three views translate→0, startDelay 120/260/360ms, 520ms, pathInterpolator (home chrome entrance choreography — big-ish; summary may already cover parts).
- **HomeActivity misc micro:** 2443/2449 slide-ins 300/280ms (`a.f168b`); 2714 page settle 300ms `f167a`; 6156/6159 = q2 pill slide (item 21); 6547 chute pop (item 14); 6624 badge dot (item 15); 8057/8060 drag-reset 260ms; 4624/5054 nudge 45–50ms chains = sound-box nudge family (item 6, `n9.a` confirmed: 50/55/60ms ±f steps).
- **Boarding extra (beyond item 13):** `c0/n` 390: `translationY(0), startDelay 120, 560ms f168b` (passenger ticker row?); `z8/e` 55: press scale 1.04 110ms; 80: logo morph 720ms pathInterpolator; 184/194/240: 460ms slide-ins.
- **Routines/alarm:** HomeActivity 5938 alarm icon 900ms rotate (item 20).
- **TickerView ids:** `parachuteCount` only in `_activity_login.xml`; `passengerTicker` in `_activity_onboarding.xml` (line 12, `ticker_animateMeasurementChange=true`).
- **HapticSlider = session wheel** confirmed (`@id/wheel` in `_include_session2.xml` line 77). Kaizenly MinuteWheel blink 920ms matched; wobble unverified.
- **BagTiles ValueAnimators** (91, 353) — **ASSESSED 2026-11-02** → see section 8b (fill progress on page switch; blink likely dead).
- **StatisticsGraph / SparkView** (robinhood spark in `_include_stats.xml`) — stats line/area draw still unassessed (item 25).
- **ConsentCheck, password AVDs, FlashViews, FallingSquares/TileNumber/TearDashes** — already marked N/A/unused in file (unchanged).
- **Kaizenly sheet systems:** `KaizenSheet` has 320ms in / 220ms out EaseFast slide (used by bottom sheets); Profile/Settings/Info/Premium are Box-composed with **no** window animation → any Blockit top-sheet/window anim parity = MISSING (item 17).
- **Kaizenly has NO:** chute count pop (14), badge dot (15), profile slide (17), chip 0.8 press (18), wheel wobble (19), alarm rotate (20 — flow absent), stats draw-in (25), session-timer cell pop (22), wheel delete press (24), sheet-handle press (9b), best-card (26), 100-day gift (27), custom toast (1). ~~warning icon (16)~~ = dead in target.
- **Still open from round 1:** item 7 disabled-tile shrink context; item 2 pill duration alignment (220 vs 340ms) — user decision.

## Implementation plan (draft — 2026-11-02, after exploration round)

Priority = user visibility × effort. Each = own small loop: implement → `assembleDebug` → install → screenshot → commit.

**Tier 1 — quick wins (high visibility, <1h each):**
1. **ProfileSheet enter/exit slide (item 17/18):** 340ms decel-quint in / 260ms accel-quint out (`top_sheet_in/out`), + per-item 360ms Overshoot(1.7) stagger enter (item 12), + avatar chip 0.8/120ms press. Files: `ProfileSheet.kt`, `MainActivity.kt`. — **SKIPPED by user (2026-11-02).**
2. **Chute count pop (item 14) + badge dot (item 15):** 1.35× 130ms → Overshoot(3.0) 240ms back; 200ms scale-in dot at 0 chutes. Files: `BagsScreen.kt` supply row. — **DONE 2026-11-02 (pop + supply-box badge; nav_bag badge still open).**
3. **KaizenSheet handle press (item 9b):** scale 0.8/120ms grab → 1.0/150ms release. File: `KaizenSheet.kt`. — **DONE 2026-11-02.**
4. **Wheel delete-button press (item 24):** 0.88/110ms down + 10ms haptic, 1.0/160ms up + 6ms. File: `WidgetWheelActivity.kt`. — **DONE 2026-11-02.**
5. **MinuteWheel end-stop wobble + waveform (item 19):** `ofFloat(0,−f/8,f/8,−f/6,f/6,0)` + 3-pulse buzz at min/max. File: `Controls.kt`. — **DONE 2026-11-02.**
6. **Nav pill alpha 220→340ms align (item 2 note)** — **DONE 2026-11-02** (pill + tint `tween(340, EaseA)`).

**Tier 2 — medium (visible, need care):**
7. **Toolbar chute pill glow pulse (item 11):** 3400ms cosine pulse blend → restart 2000ms. File: `HomeShell.kt` TopBar.
8. **Stats graph draw-in + stepper toggle (item 25):** 200ms progress tween on data change; chevrons scale/alpha 300ms at limits. File: `StatsScreen.kt`.
9. **Parachute count rotationX flip (item 5):** 220ms −90° + 700ms cadence. File: `BlockScreen.kt`.
10. **BottomNav bag badge (item 15 remainder):** 200ms scale-in dot when chutes hit 0 on the Bags nav item — the supply-box dot is done, this is the nav half.

**Tier 3 — feature-level (product decision first):**
11. **100-day gift (item 27):** rain + spinning dialog — help text already promises it. Needs dialog design.
12. **Best-card tumble (item 26):** needs the card itself first (feature gap).
13. **Custom toast (item 1):** composable overlay toast, 240/220ms.
14. **Reserve-repair dialog (item 10b)** — flow gap; silent repair works today.
15. **Onboarding transition set (item 13)** — large; Kaizenly onboarding is intentionally simpler.

**Won't do (N/A):** items 4 (splash), 7, 16, 20, 21, 23 (dead/absent flows), BagTiles blink (dead in target).

**Open user decisions:** custom toast; ProfileSheet slide (skipped for now).

## Next loops

1–13. ~~All exploration~~ **COMPLETE 2026-11-02 — every row 1–27 has a final status; no candidate/TBD/unclear left.**
14. ~~Implementation plan drafted~~ **DONE — see "Implementation plan" above (Tier 1/2/3 + won't-do + open decisions).**
15. ~~Tier 1 items 2–6~~ **DONE + device-verified 2026-11-02** (item 1 skipped). Remaining Tier 1 tail: BottomNav bag badge (item 15 half).
16. Next loop = Tier 2: toolbar chute pill glow pulse (item 11) → stats graph draw-in (item 25) → parachute rotationX flip (item 5).
