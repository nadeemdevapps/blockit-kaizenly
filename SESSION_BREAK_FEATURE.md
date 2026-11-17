# Session Break & Scaled Exit — Kaizenly original feature

> **This feature does not exist in blockit 2.2.7. It is Kaizenly's own product decision.**
>
> Everything else in this repository was reverse-engineered from blockit and is documented in
> [`kaizenly/SPEC.md`](kaizenly/SPEC.md) with source references. This document is the opposite:
> it describes a behaviour **we invented**, that we implemented on purpose, and that must **not**
> be removed or "corrected" during a future parity pass against blockit.
>
> If you are comparing Kaizenly with blockit and you find this sheet/pill with no counterpart in
> the reference app, that is expected. Read this file before changing it.

Status: **implemented** (engine + UI), unit-tested, device verification in progress.
Date: 2026-11-05.

---

## 1. The problem the user brought

Both session types in Kaizenly end the same way: slide the footer, spend one parachute, the block
is gone for good.

1. **Manual session** — home tab, pick 15 min … 12 h, slide to start.
2. **Routine session** — up to 3 routines; e.g. "every evening 20:00 → 08:00 the block starts by
   itself".

The real-life case that broke:

> A routine runs 20:00 → 08:00. At 23:40 the user needs 30 minutes of phone freedom.
> They slide to exit, spend a parachute, do their work — and never come back. The rest of the
> night (and the whole point of the routine) is lost, even though the user did not want to
> cancel the session, only to pause it.

So the exit gesture needed a choice: **step out for a while** or **give the session up**, with a
price that matches how much of the block is being thrown away.

---

## 2. What the feature does

When the user slides to exit and **more than 30 minutes remain**, a bottom sheet asks what they
actually want:

| Choice | Cost | What happens |
|---|---|---|
| **Take a 30-minute break** | 1 parachute | The block stops, the phone is free, the session stays alive. After 30 minutes the block comes back on its own. |
| **End the session** | `1 + ceil(remaining hours)` parachutes | The session is closed for good, exactly like the old exit. The celebration runs as SOS. |
| Dismiss the sheet (tap outside / drag down / "Keep going") | none | Nothing changes; the block keeps running. |

Rules:

- The sheet only appears when **remaining > 30 minutes**. With 30 minutes or less, slide-to-exit
  behaves exactly as before (1 parachute, immediate end) — asking there would be noise.
- A break is fixed at **30 minutes** and always costs **1 parachute**.
- Breaks can be repeated: every break costs 1 parachute, as long as parachutes remain.
- "End the session" is disabled (grey row, still readable) when the user cannot pay the cost.
- Blockit's own model — one parachute, session gone — is still the fallback path everywhere else
  (no parachutes → the slide stays disabled and the chute card shakes).

### Cost table (agreed with the user)

| Time left | Parachutes for a full exit |
|---|---|
| 31 – 60 min | 2 |
| 61 – 120 min | 3 |
| 3 h | 4 |
| 4 h | 5 |
| 12 h | 13 |
| 15 h (longest session) | 16 |

`cost = 1 + ceil(remaining / 60 min)`, minimum 2. The base 1 is the normal exit price; each
started hour that is being discarded adds one. The 30-minute break is a flat 1 because it keeps
the session (and therefore the block) alive.

---

## 3. Manual sessions vs routine sessions

The two session types do **not** share the same clock rule after a break:

| | Manual session (home tab) | Routine session |
|---|---|---|
| Clock during the break | frozen | keeps running (the routine has a fixed window) |
| On resume | `endAt += 30 min`, so the remaining time is preserved | `endAt` unchanged, so the break eats into the window |
| If the routine window ends during the break | n/a | the session simply ends at the routine end; the block never returns (user's decision: the 20:00–08:00 window must be honoured) |

Because the break time is spent outside the block, it is **not** part of the session:

- `session_break_total_ms` accumulates the paused time,
- `SessionRepository.record(breakSeconds = …)` subtracts it from `actualSeconds`,
- the celebration minutes also subtract it.

A routine session is recognised through `session_routine_bag` (set by `AutoSessionReceiver`
through `LockManager.markRoutine(bag)`), because the routine/bag mapping alone is not reliable
when `routineOwnBag` is off.

---

## 4. UI

### 4.1 Exit sheet (block screen)

- Trigger: `SlideToExit.onComplete` in `ui/screens/BlockScreen.kt`, only when
  `remaining > LockManager.BREAK_SHEET_THRESHOLD_MS`.
- Presentation: `KaizenBottomSheet` — the same chrome as the permission sheet and the tower
  detail sheet (scrim 50 %, 24 dp top corners, drag handle, slide up 320 ms / down 220 ms).
- Rows: `ExitChoice` (18 dp corner, accent tint for the break row, 0.45 alpha when disabled),
  plus a `SheetSecondaryButton("Keep going")`.
- While the sheet is open the 3-second "rest mode" idle timer is suppressed, otherwise the block
  chrome would fade behind the sheet.
- Choosing the break calls `LockManager.startBreak()`: parachute consumed, break stored, sound
  stopped, overlay hidden, DND released, and the block screen disappears because `MainActivity`
  routes to the home UI while `lockState.onBreak(now)` is true.

### 4.2 Break indicator (header, routine tab only)

- The routine tab **hides the streak badge** and the accent break pill takes its place in the
  header's top-left slot — same 40 dp height, 20 dp radius and 12 dp side padding as the streak
  badge, so the header does not shift. The slot is empty when no break is running.
- The pill shows a square dot plus the countdown (`14:03`). It sizes to its content, so it can
  grow to the right when the text needs room, but it never reaches the `K` of the `KAIZENLY`
  wordmark (measured: the pill ends ~87 px before the wordmark starts at 1080 px width).
- Tapping it opens a **read-only** sheet: "On a break", the time the block returns, the session
  time left and the parachutes used. There is deliberately **no "resume now" action**; the user
  said the break is the break. A future version may add a resume button, but it must be an
  explicit product decision.
- The pill counts down once per second, disappears when the break ends, and closes its sheet if
  the break ends while it is open. It is not shown on the session, bags or stats tabs.

### 4.3 Notification

While paused the ongoing notification switches to `Kaizenly break · Block returns in 29:58`
(`notif_session_break_title` / `notif_session_break_text`) instead of the session countdown.

---

## 5. Engine design

Chosen to reuse the existing session architecture instead of adding a second scheduler:

```
Prefs (SharedPreferences)
  session_break_until          epoch ms when the break ends (0 = no break)
  session_break_remaining_ms   frozen remainder at break start
  session_break_total_ms       accumulated paused time (stats)
  session_routine_bag          routine that started the session (-1 = manual)

LockState
  breakUntil, breakRemainingMs, routine
  onBreak(now), breakSecondsLeft(now)
  remainingSeconds(now)        frozen while a break is active
```

- `LockManager.startBreak()` — validates the session, consumes 1 parachute, clamps the break to
  the routine end when needed, writes prefs, updates the flow, releases DND/sound/overlay.
- `LockManager.tick()` (already called every second by `LockService`) resumes the break when
  `now >= breakUntil`, then either extends `endAt` (manual) or closes the session (routine).
- `LockManager.restore()` closes an elapsed break even if the process was dead, so opening the app
  (or a boot / package-replace broadcast) cannot leave a frozen clock behind.
- `LockManager.isEnforcing()` = `active && !onBreak()`. Every enforcement path uses it instead of
  `isActive()`: the guardian in `LockService`, the `OverlayController` pill and 7 guards in
  `BlockAccessibilityService` (shade, recents, floating windows, bounce re-check, blocked app).
  `isActive()` still governs *liveness* (the service must keep ticking through the break, and the
  watchdog keeps it alive).
- On resume the block screen is brought back with `showBlockScreen()` unless the user is already
  inside one of their allowed apps.

Nothing new was added to the routine scheduler: a routine alarm that fires during a break sees
`LockManager.isActive() == true` and skips, exactly as it already did for a live session.

---

## 6. Edge cases handled

| Case | Behaviour |
|---|---|
| Remaining ≤ 30 min | no sheet; old 1-parachute exit |
| Parachutes = 0 | the slide is disabled and shakes the chute card (unchanged) |
| Break cost affordable, full exit not | full-exit row disabled with "Needs N parachutes · you have M" |
| Break overlaps the routine end | break is clamped, the session ends at the routine end, block never returns |
| Break ends while the process is dead | `restore()` applies the elapsed break before the session is read |
| Break ends while the user is in an allowed app | no block screen is forced on top of them |
| Break ends while the user is in a blocked app | `showBlockScreen()` is fired, then the accessibility service bounces as usual |
| Tap around the session break | the app opened from the notification/launcher shows the normal home UI, no block |
| Session ends during the open sheet | the sheet's composable leaves with the block screen |
| Backup import | break fields and the routine marker are reset with the other transient session state |

---

## 7. Files

| File | Change |
|---|---|
| `core/Prefs.kt` | break fields, `sessionRoutineBag`, keys |
| `engine/LockManager.kt` | `breakUntil`/`breakRemainingMs`/`routine` on `LockState`, `startBreak()`, `fullExitCost()`, `isEnforcing()`, `markRoutine()`, `closeBreak()`, `resumeFromBreak()`, break-aware `tick()`/`restore()`/`finish()` |
| `data/SessionRepository.kt` | `record(..., breakSeconds)` |
| `engine/LockService.kt` | guardian uses `isEnforcing()`, break notification |
| `engine/OverlayController.kt` | pill uses `isEnforcing()` |
| `engine/BlockAccessibilityService.kt` | enforcement guards use `isEnforcing()` |
| `engine/RoutineScheduler.kt` | `markRoutine(bag)` after an auto-start |
| `core/BackupManager.kt` | reset break state on import |
| `ui/screens/BlockScreen.kt` | exit sheet, `ExitChoice`, `onBreakStarted` |
| `ui/HomeShell.kt` | break pill in the header slot (routine tab only), break status sheet, per-second tick |
| `ui/screens/RoutinesScreen.kt` | streak badge hidden while the routine tab is selected |
| `MainActivity.kt` | routes home while `lockState.onBreak(now)` |
| `res/values/strings.xml` | two break notification strings |
| `app/src/test/.../engine/SessionBreakTest.kt` | cost tiers, frozen remainder, break expiry |

---

## 8. Tests

`SessionBreakTest` (JVM, no Android runtime):

- `fullExitCost_followsUserTiers` — 31/60 → 2, 61/120 → 3, 180 → 4, 240 → 5, 720 → 13.
- `breakFreezesRemainingTime` — the remainder does not shrink mid-break; the break itself counts down.
- `breakIsOverOnceUntilPasses` — `onBreak` is false and the break countdown is 0 after the deadline.
- `inactiveSessionIsNeverOnBreak` — an idle `LockState` reports no break and no remaining time.

Run: `.\gradlew.bat :app:testDebugUnitTest --tests "com.kaizenly.app.engine.SessionBreakTest"`

---

## 9. device verification checklist

Executed after the documentation pass on CPH2159 (1080×2400, density 3.0):

1. Start a 45-minute manual session with ≥ 2 parachutes → slide to exit → sheet appears.
2. Check the two rows: break = 1 parachute, full exit = 2 parachutes (45 min remaining).
3. "Keep going" / tap outside → the block is untouched.
4. Break → block disappears, home is usable, notification switches to the break text.
5. Routine tab → the streak badge is replaced by the accent countdown pill in the same header
   slot; tap → read-only sheet (block returns / session left / parachutes used).
6. Open a normally blocked app during the break → it opens (enforcement off).
7. Break end → the block screen returns, `ENDS` is 30 minutes later (manual session).
8. Stats after the session → the break minutes are not counted.
9. Routine session → break near the routine end → the session ends at the routine end.

Result: **pending on device** at the time this document was written (unit tests and
`:app:assembleDebug` pass).

---

## 10. Deliberately not built

- A "resume the session now" button inside the break sheet (the user asked for read-only info).
- A configurable break length (15 / 30 / 60); the user chose a fixed 30 minutes.
- A separate "session queue" for paused sessions — the break lives inside the existing
  `LockManager` state, which keeps the routine scheduler untouched.
- Break reminders / widgets: the pill on the routine tab plus the ongoing notification is enough
  for v1.
