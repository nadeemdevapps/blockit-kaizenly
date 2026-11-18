# Kaizenly — Verified Behaviour Spec (from blockit 2.2.7)

Source: full JADX decompile of `analysis/xapk/com.hypenet.focused.apk` (6,283 classes),
cross-checked with REA on the shipped APK. No native code exists in the APK.
Class names below are blockit's obfuscated names.

Legend: **V** = verified by reading shipped code, **R** = verified with REA.

---

## 1. Session model

| Behaviour | Evidence |
|---|---|
| A session is active iff `END_OF_LOCK_IN_MILLIS > now`. | V `j9.a.j()`, `a5.c.l()` |
| Prefs file: `LOCK_MANAGER_PREFERENCES`. | V `a5.c(Context,21)` |
| Session keys: `END_OF_LOCK_IN_MILLIS`, `SECONDS_TO_END`, `START_OF_LOCK_IN_MILLIS`, `LEG_END_IN_MILLIS`, `STATS_LOGGED_UNTIL`. | V `j9.a.t(int)`, `j9.a.s()` |
| Start ignores a request while a session is live (`setEndOfLock` returns early). | V `j9.a.t(int)` |
| Start sets `start = now`, `end = now + minutes`, `legEnd = end`, then stores `SECONDS_TO_END = round((end-now)/1000)`. | V `j9.a.t(int)` |
| Routine-aware extension: if any routine is enabled AND parachute count ≥ 1, the end may be pushed to the end of the next routine window, capped at `now + 15h` (blockit: 12 h). | V `j9.a.t(int)`, `j9.a.r(long,long)` |
| Add time (`+seconds`) moves `END_OF_LOCK_IN_MILLIS` and `SECONDS_TO_END` forward. | V `j9.a.c(int)` |
| Stats are flushed in whole minutes (max 1440) since `STATS_LOGGED_UNTIL`. | V `j9.a.d()` |
| End of session: flush stats, set `STATS_LOGGED_UNTIL=0`, tell the stats layer, stop `LockService`, release wake lock. | V `j9.a.b()` |
| Full reset (`q()`): cancel watchdog alarm (request 1003), open block screen, zero end/seconds and session keys. | V `j9.a.q()` |

## 2. Bags and app selection

| Behaviour | Evidence |
|---|---|
| 3 bags, index `active_bag` clamped 0..2. | V `d8.h.d()` |
| **Free users can only use bag 0**; bags 1 and 2 require `is_ad_remove` (premium). | V `d8.h.d()` |
| Bag list is stored under `whitelist_apps` (bag 0) / `whitelist_apps_<n>`, `#`-separated, padded to exactly 6 slots. | V `d8.h.u(int)` |
| **Free plan allows the first 3 entries of the bag; premium (`bag_six_owned`) allows all 6.** | V `b7.a.b(String)` |
| Match is exact/case-sensitive. | V `b7.a.b(String)` |

## 3. Allow predicate (`LockManager.h()` → `b7.a.b()`)

A package is allowed when any of the following is true:

1. It is in the **essential whitelist** (`m8.c`).
2. It is one of the first `bag_six_owned ? 6 : 3` bag entries.
3. **Assistant aliasing**: the package belongs to a group whose *other* member is in the bag:
   - `com.google.android.apps.bard` + the system assistant package
     (`Settings.Secure "assistant"`, fallback `"voice_interaction_service"`, part before `/`).
   - `com.google.ar.lens` + `com.google.android.googlequicksearchbox`.

### Essential whitelist (`m8.c`) — verified order

1. Kaizenly/blockit own package.
2. Default SMS app: `MAIN` + `CATEGORY_APP_MESSAGING`, resolved with `MATCH_DEFAULT_ONLY`.
3. Default dialer: `TelecomManager.getDefaultDialerPackage()`.
4. Default camera: `IMAGE_CAPTURE`.
5. Default input method: `Settings.Secure "default_input_method"`, part before `/`.
6. **Every enabled IME** (`InputMethodManager.getEnabledInputMethodList()`).
7. Default alarm app: `android.intent.action.SHOW_ALARMS`.
8. Hardcoded: `com.android.incallui`, `com.samsung.android.incallui`, `com.android.phone`.
9. All activities returned by `queryIntentActivities` **and** `resolveActivity` for:
   `DIAL`, `DIAL tel:123`, `VIEW tel:123`, `MAIN`+`APP_CONTACTS`.
10. Hardcoded: `com.android.server.telecom`, `com.android.dialer`, `com.google.android.dialer`,
    `com.android.contacts`, `com.miui.contacts`, `com.samsung.android.dialer`,
    `com.samsung.android.contacts`, `com.oneplus.dialer`, `com.coloros.contacts`,
    `com.oppo.contacts`, `com.vivo.contacts`, `com.hihonor.contacts`, `com.huawei.contacts`.

Notably **not** in the essential list: launcher, Settings, SystemUI, `android`.
Those are handled by the accessibility engine's separate guards.

## 4. Block screen

| Behaviour | Evidence |
|---|---|
| The block screen is the app's own **HomeActivity**, not a full-screen overlay. | V `j9.a.p()` |
| It is launched with flags `872480768` = `NEW_TASK | SINGLE_TOP | CLEAR_TOP | NO_ANIMATION`. | V `j9.a.p()` |
| The floating pill is a separate `WindowManager` overlay (`Settings.canDrawOverlays`). | V `j9.a.a(h)`, `j9.e/h` |
| Bounce procedure: if not launcher and overlay permission is missing → `GLOBAL_ACTION_HOME` first and log `overlay_lost_in_session`; then open HomeActivity; re-check after 700 ms. | V `BlockAccessibilityService.b(a,String)` |
| Home press during a session therefore lands on the block screen, not the launcher. | V `b()` + `u()` |

## 5. Accessibility enforcement (`it.mirko.system.BlockAccessibilityService`)

Config: `typeWindowStateChanged|typeWindowsChanged`, `flagDefault|flagRetrieveInteractiveWindows`,
`canRetrieveWindowContent=true`, `notificationTimeout=100`.

### 5.1 Helpers

| Helper | Meaning | Evidence |
|---|---|---|
| `B(pkg)` | null, own package, `android`, `com.android.systemui` → ignore | V |
| `A(pkg)` | DocumentsUI / PhotoPicker / media module / Downloads UI **and system app** → allow | V |
| `y(pkg)` | system app: `ApplicationInfo.flags & 129 != 0` | V |
| `o(pkg)` | Settings-ish: resolved Settings app, uninstaller, `*settings*`, `*installer*`, Play Store, MIUI security center, Samsung `lool`/`sm_cn` | V |
| `u(pkg)` | launcher (HOME resolve) | V |
| `s(pkg)` | IME: enabled + all installed + default IME (cached 60 s) | V |
| `m(pkg,cls)` | keyguard / confirm-credential / biometric / Iris / face unlock / Samsung security / app-lock packages (system apps only) | V |
| `k(pkg,cls)` | resolver / chooser / xspace / dual-app packages (system apps only) | V |
| `n(cls)` | class contains `customtab` | V |
| `p(pkg,cls)` | class or package contains `emergency` and package is a system app | V |
| `l(z)` | auth prompt on screen: walks focused window nodes (≤5 deep) for view-ids containing biometric/fingerprint/credential/`auth_`/`_auth`/`confirm_device`/`fod_`/`udfps`/`finger`/`fp_`/`_fp`/face/iris/lock pattern/password/pin entry. Cached 300 ms (fast) / 1500 ms (slow). | V |
| `h(lock)` | focused application window belongs to an allowed app → do not bounce (it is a panel over an allowed app) | V |
| `I(lock,pkg)` | a system surface is displayed while an allowed app window is still present → do not bounce | V |
| `j(pkg)` | system surface right after returning from the bag: ≤15 s since allowed app foreground, package is a system app and not Settings-ish → hold back | V |
| `M(event)` | window type of the event's window | V |

### 5.2 `TYPE_WINDOWS_CHANGED` (0x400000)

1. If session active, keyguard not locked, IME not visible, and ≥400 ms since last attempt →
   `GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE` (API 31+) / `GLOBAL_ACTION_BACK`.
2. `enforceNoFloatingWindows()` (throttled ≥1200 ms):
   - walk application windows; ignore own/system/SystemUI; skip allowed apps and IMEs;
   - compute window bounds vs. screen: PiP, or min side < 85 % / max side < 60 % of screen = floating;
   - if the focused window is still an allowed app → treat as a panel, skip;
   - if an auth prompt is visible → skip;
   - otherwise try `ACTION_DISMISS` on the node tree (≤30 nodes); if impossible →
     open block screen + `GLOBAL_ACTION_LOCK_SCREEN`.
   - counter: floating window + at least one other app window, twice within >5 s →
     block screen + lock screen.
3. Track the IME top edge (used by the pill).

### 5.3 `TYPE_WINDOW_STATE_CHANGED`

1. Power menu: class contains `globalaction|actionsdialog|powermenu|power_menu|poweroff|powerdialog|shutdown|rebootdialog`,
   or the window title equals a localized power-menu string → close it (`GLOBAL_ACTION_BACK`,
   repeated at 150/400/800 ms).
2. `com.android.systemui` → `enforceShadeClosed()` + `enforceNoRecents()`; return.
3. IME package → return.
4. Own package → return (pill update).
5. `B(pkg)` → return.
6. GMS/GSF: sign-in/credential classes and system-app check; Play billing classes
   (`billing|acquire|uibuilderhost|purchase`) and system app → exempt for 4 minutes.
7. `com.android.vending` → purchase-flow window logic, otherwise normal.
8. Normal:
   - `m(pkg,cls)` keyguard/auth surface → return
   - `A(pkg)` DocumentsUI → return
   - `p(pkg,cls)` emergency → return
   - `k(pkg,cls)` resolver → return
   - `n(cls)` custom tab → return
   - `lock.h(pkg)` allowed app → remember allowed-foreground time, update pill, return
   - event window type == IME → register keyboard, return
   - `h(lock)` focused window still allowed → re-check in 900 ms, return
   - `j(pkg)` post-bag grace → return
   - `l(true)` auth prompt → remember and return
   - `I(lock,pkg)` system surface over allowed app → return
   - keyguard locked → return
   - otherwise → clear pill, **bounce**.

### 5.4 `enforceShadeClosed()`

During a session, if keyguard is not locked, IME is not visible, no auth prompt and no
recently-opened allowed app: `GLOBAL_ACTION_BACK` (or dismiss-shade on API 31+).
On a locked screen it instead closes task-manager / FGS-manager dialogs.

### 5.5 `enforceNoRecents()`

If class contains `recent|overview|taskview|taskswitcher|multiwindow|multitask|splitscreen|freeform|smallwindow`,
or the event's window is a fullscreen SystemUI application window, while a session is active,
not keyguard/biometric/emergency, and the event comes from the active/focused window →
bounce to the block screen.

## 6. Guardian / fallback enforcer (`j9.a.o()`)

Runs from the 1-second ticker of `LockService`.

1. If the accessibility service is connected (`BlockAccessibilityService.w()`), nothing to do.
2. If not connected and session active:
   - find the foreground package via `UsageStatsManager.queryEvents(now-1000, now+1000)`
     taking the last `ACTIVITY_RESUMED` (event type 1);
   - if it is not allowed → open block screen; if the session is still active and the app is
     not launcher/Settings-ish → force lock (`performGlobalAction(8)` via a11y if alive,
     else `DevicePolicyManager.lockNow()`).
3. Call-mode exemption: `AudioManager.mode` 1/2/3 (ringing/in-call) → do not re-propose.
4. `protection_broke` is set after N consecutive failures (`N` depends on overlay/accessibility
   state; 1/2/5 in the three branches). Lock screen is shown every 3rd threshold tick.
5. Revokes an outstanding settings pass as soon as the guardian is back
   (`SETTINGS_PASS_UNTIL = 0`).

## 7. Settings pass (`j9.a.g()`, `k()`, `s()`)

- Only when a session is active.
- Valid pass: `SETTINGS_PASS_FOR == sessionStart` and `now < SETTINGS_PASS_UNTIL`.
- Otherwise at most **3 passes per session**, each valid for **60 s**:
  `count = 4 - remaining`, `until = now + 60_000`, `for = sessionStart`.
- Used by the "guardian down" dialog to let the user reopen Accessibility settings.
- When the guardian reconnects the pass is cleared.

## 8. Watchdog (`it.mirko.timer.LockWatchdogReceiver`)

- One-shot `AlarmManager` alarm with request code **1003**, re-armed every **15 s** while a
  session is active (`setExactAndAllowWhileIdle` / `setAndAllowWhileIdle` fallbacks).
- On receive: if session active → restart `LockService` (foreground, `systemExempted`),
  re-arm the alarm.
- Cancelled when the session ends.

## 9. Processes and services

| Component | Behaviour |
|---|---|
| `LockService` | foreground service, `foregroundServiceType="systemExempted"`, 1 s ticker, wake lock, countdown notification, pill overlay |
| `BlockAccessibilityService` | enforcement engine above; `onServiceConnected` stores a weak static reference |
| `BootCompletedReceiver` | listens `USER_PRESENT`, `BOOT_COMPLETED`, `USER_UNLOCKED`, `LOCKED_BOOT_COMPLETED`, `QUICKBOOT_POWERON`, `REBOOT`, `TIME_SET`, `TIMEZONE_CHANGED`, `MY_PACKAGE_REPLACED`; restores session + routines |
| `ActiveAdminBroadcast` (`AdminReceiver`) | device admin, `force-lock` policy only |
| `AutoSessionReceiver` / `RoutinePreAlertReceiver` | routine start + pre-alert |
| `LockWatchdogReceiver` | 15 s watchdog |

## 10. Premium

- Premium local flag: `is_ad_remove` (Play product `remove_ads`).
- `bag_six_owned` (product `addon`/`bag_six`) unlocks slots 4–6 of a bag.
- `sounds_owned` (product `sounds_pack`).
- Parachutes: `parachute_x1/x3/x10`, count protected by an HMAC signature
  (`parachute_count` + `parachute_sig`), default 1 when an e-mail is set.
- Free max session length 180 min, premium 900 min = 15 h (enforced by the duration
  wheel; blockit capped premium at 720 min — see §14.3).
- Free users are pinned to bag 0.

## 11. Known deviations for Kaizenly v1 (documented)

| Area | blockit | Kaizenly v1 |
|---|---|---|
| Package names / class names | `com.hypenet.focused`, `it.mirko.*` | own code, `com.kaizenly.app` |
| Branding, strings, artwork | blockit | original Kaizenly branding |
| Settings pass clearing | cleared on guardian reconnect | same |
| Firebase / analytics / Play Integrity | present | omitted (no backend) |
| Pill visuals | blockit's pill | original pill |

Everything in sections 1–8 is implemented 1:1 in behaviour.

## 12. Verified sound + extend details (source-cited)

| Rule | Source | Kaizenly |
|---|---|---|
| Pager order/labels | `HomeActivity.e2()` 4551: rain, wind(=WAVES), noise, city | same order, `Soundscape` 0..3 |
| Never auto-plays | sound starts only in `HomeActivity.u2(int)` (7221) | `prefs.soundOn` false until user picks |
| Sound turned off on reset/finish | `session_sound_on = false` (1240) + `c.b().h()` | `LockManager.start/finish` set `soundOn=false` + `Soundscape.stop()` |
| Non-premium can only pick index 0 | `S0(i3)` = `i3 >= 1 && !premium` | gate `soundsOwned`/`premium` in sound card |
| +15 segments | `L2()` 2465: `O1/15` filled of 4, filled `colorPrimaryContainer`, empty `-12962512` (#3A3530) | same colors |
| +15 progress tint | `d9.k` case 1 / `z8.w1`: card `#1E1C1A` -> `colorPrimaryContainer` | same |
| +15 hold | 3000 ms press, 12 ticks, adds 15 min, cap `extendedMinutes < 60` | same |
| +15 short tap (<160 ms) | orange `HOLD` label, scale 0.4 -> 1 overshoot 3.0f, revert ~1.5 s | same |


---

## 13. Release signing setup (completed 2026-10-31)

The app ships as **one updatable package** (``com.kaizenly.app``) because every release
— local or CI — is signed with the SAME keystore. Anything signed by a different key
installs as a separate app, so this rule is never broken.

### Where the key lives (LOCAL ONLY — never committed)

| Item | Value |
|---|---|
| Keystore file | ``E:\NAdeem projects\KaizenlyReleaseKey\kaizenly-release.jks`` |
| Backup notes | ``E:\NAdeem projects\KaizenlyReleaseKey\KEYSTORE-BACKUP.txt`` (passwords + metadata) |
| Gradle wiring | ``kaizenly/app/build.gradle.kts`` reads ``kaizenly/keystore.properties`` |
| keystore.properties | **gitignored** (.gitignore line 20) — passwords never leave the machine |
| Key alias | ``kaizenly-release`` |
| Key spec | RSA 4096-bit, SHA384withRSA, self-signed, valid 10,000 days (until 2053) |
| Owner | ``CN=Kaizenly, OU=Mobile, O=Nadeem Dev Apps, L=Karachi, ST=Sindh, C=PK`` |
| Passwords | store and key passwords are identical (PKCS12/.jks format requirement) |

> **The keystore lives OUTSIDE the git repo on purpose.** Losing it means no user
> can ever update the app again. Keep the whole ``KaizenlyReleaseKey`` folder backed
> up in two places (cloud + offline).

### Building a release locally

```powershell
cd 'E:\NAdeem projects\blockit\kaizenly'
.\gradlew.bat :app:assembleRelease          # or: .\build-release.ps1
# output: app\build\outputs\apk\release\app-release.apk (already signed)
```

``build-release.ps1`` builds, prints the signing fingerprint and opens the output folder.

### GitHub Actions secrets (DONE — set on ``nadeemdevapps/blockit-kaizenly``)

| Secret | Contents |
|---|---|
| ``SIGNING_KEYSTORE`` | base64 of ``kaizenly-release.jks`` |
| ``SIGNING_KEY_ALIAS`` | ``kaizenly-release`` |
| ``SIGNING_STORE_PASSWORD`` | store password |
| ``SIGNING_KEY_PASSWORD`` | key password (same value as store password) |

A future release workflow decodes ``SIGNING_KEYSTORE`` into a file, sets
``SIGNING_STORE_FILE`` / ``SIGNING_STORE_PASSWORD`` / ``SIGNING_KEY_ALIAS`` /
``SIGNING_KEY_PASSWORD`` as env vars and runs ``:app:assembleRelease`` — the
 Gradle config prefers env vars, so the produced APK carries the same package
+ key and installs as an update, never as a separate app.

### Versioning

``versionCode`` (integer, must increase) and ``versionName`` live in
``app/build.gradle.kts`` -> ``defaultConfig``. Bump both before every release
(local or CI); ``build-release.ps1`` accepts ``-Version 1.1.0`` and bumps them.

---

## 14. Kaizenly-only behaviour (deliberately NOT from blockit)

Everything above reproduces blockit 2.2.7. This section records behaviour that we designed
ourselves, so a future parity pass does not delete it for "having no source reference".

### 14.1 Session break + scaled exit

| Rule | Value |
|---|---|
| Sheet trigger | slide-to-exit while **> 30 min** remain |
| Break | fixed 30 min, costs **1** parachute, session survives |
| Break clock | manual session: frozen, `endAt += 30 min` on resume; routine session: keeps running, the break is clamped to the routine end |
| Full exit | costs `1 + ceil(remaining hours)` parachutes (min 2: 31–60 min → 2, 2 h → 3, 4 h → 5) |
| Break indicator | header slot on the **routine tab only** (streak badge hidden there, accent countdown pill in its place), read-only sheet, no resume action |
| Enforcement | off during a break (`LockManager.isEnforcing()`), on again when it ends |
| Stats | break minutes are excluded from `actualSeconds` and celebration minutes |

blockit's own model (one parachute, session gone) is unchanged wherever the sheet does not apply.

Full design, rationale, edge cases and file map: [`../SESSION_BREAK_FEATURE.md`](../SESSION_BREAK_FEATURE.md).

### 14.2 Parachute starter grant

| Rule | Value |
|---|---|
| Fresh install | **2** parachutes on board (`Prefs.DEFAULT_PARACHUTES = 2`) |
| Why | a session over 3 h needs 1 on board and a +15 hold needs 1 on board; blockit granted 1 default parachute only when an e-mail was set, and Kaizenly has no account |
| Written once | the grant is stored on the first read of `parachute_count`, so it cannot be collected twice; afterwards the normal signed earn/spend rules apply (0..99) |
| Copy | `parachuteHelpDocument` and the "What parachutes are" section of the in-app help state the starter grant (`ParachuteHelpDocTest` guards the line) |

### 14.3 Fifteen-hour ceiling

User decision (2026-11-17): a session may run up to **15 h (900 min)** instead of blockit's
12 h. One constant backs every entry point, so they cannot drift:

| Where | Value / source |
|---|---|
| Manual session | `LockManager.start` clamps to `Prefs.PREMIUM_MAX_MINUTES` (900) |
| Custom wheel | `SessionScreen` wheel range `180..900`; the Custom card reads 15:00 and opens custom mode at 900 |
| Preset animation | duration keyed to `Δ % 900` in `HomeShell` |
| Routine duration | `Prefs.setRoutineMinutes` and both `RoutinesScreen` knobs clamp 5..900; the overlap highlight spans up to 900 |
| Routine-aware end | `RoutineScheduler.MAX_EXTENSION_MS = PREMIUM_MAX_MINUTES` (was 12 h) |
| Widget presets | `WidgetPrefs.MAX_MINUTES = 900`, used by the preset wheel and the widget editor |
| Unchanged | the > 180 min gate still needs ≥ 1 parachute; the +15 hold still stops at 60 added minutes |

### 14.4 "Protection off" notification — deliberately skipped

Blockit's `j9.a.onTimeTick` calls `x.f.M()` (see `analysis/jadx/sources/j9/a.java` around line 728
and `androidx/emoji2/text/x.java` lines 341–360) when the accessibility guardian stays down for a
few ticks during a session. `M()` posts a persistent `NOTIFICATION_CHANNEL_V2` notification
(`notification_protection_off_title` / `_desc`) whose tap opens `GuardianPassActivity`; `N()` is
the "protection stuck" variant.

Kaizenly does **not** ship this notification (user decision 2026-11-17). Its watchdog plus
block-screen re-show is the safety net, and blockit's trigger has several hard-to-copy conditions
(call in progress, keyguard, leave-pass, 1/2/5-tick thresholds). If a real user reports that the
block silently failed after they switched accessibility off mid-session, add the simplest version
later — one non-ongoing notification that opens the accessibility settings — without reproducing
blockit's exact thresholds.

### 14.5 Century gift and the 120-parachute cap

User decision 2026-11-18. Two changes to the parachute economy (one constant backs each, so
no entry point can drift):

| Item | Value / source |
|---|---|
| Balance ceiling | `MAX_PARACHUTES = 120` (was 99). Used by `Prefs.parachutes` setter and `resolveImportedParachutes`, so on-device awards and signed backup imports agree. |
| Century gift | `HUNDRED_DAY_STREAK = 100`, `HUNDRED_DAY_GIFT = 10`. Only the **first** century pays: `Prefs.celebrateCentury` credits 10 parachutes once and `TowerScreen` shows original Kaizenly rain + a "100 DAYS / +10 parachutes" banner (blockit grants only +1; the 900 ms rain delay is kept). |
| Later centuries | `centuryMilestoneFor(streak)` = 100/200/300 … `parachuteGiftForMilestone` returns 10 only for 100, 0 afterwards. At 200/300 the screen shows a **bigger rain shower + "200/300 DAYS / Another century complete"** banner and pays **no parachutes** — the daily streak rewards have already hit the 120 cap by then, so coins would be invisible. |
| Anti re-mint | `centuryMilestone` (highest celebrated century, 0/100/200 …) is exported/imported by `BackupManager`, so a re-import cannot replay a celebration or re-mint the gift. The old boolean `hundred_gift_given` is migrated to 100 on first read and is still exported for older readers. |
| Help text | `parachuteHelpDocument` states the gift and the 120 cap; `ParachuteHelpDocTest` and `ParachuteStreakTest` guard both numbers. |

The continuous parachute streak itself is unchanged: ≥ 30 min of actual focus in one session
qualifies one calendar day; days 3–9 pay 2/day, day 10 pays 6, days 11–19 pay 1/day, day 20 pays
6, day 21+ pays 1/day with **no streak-day limit**; a missed day resets it to 0 even when a Tower
reserve saves the Tower. This counter is separate from the Tower streak used for the century gift.
