# Kaizenly

> **Kaizenly — better every day.**

Kaizenly is a free, local-first Android app that blocks distracting apps behind a timed
session (called a *bag*) and helps you build a daily focus streak. Quitting early costs
parachutes, so ending a session is a deliberate choice.

**Everything is free.** No premium tier, no ads, no account, no server — sounds, bags,
routines, parachutes, do-not-disturb/silence, custom celebration cards and sessions up to
900 minutes are all included.

## Download

**[Download the APK from GitHub Releases](https://github.com/nadeemdevapps/blockit-kaizenly/releases/latest)**
— pick `kaizenly-release.apk`. Free, no account; Android may warn about installing
outside the Play Store, which is normal for a direct APK.

Website: https://nadeem-dev-apps.pages.dev/products/kaizenly/

## The story

Kaizenly was rebuilt from scratch in Kotlin + Jetpack Compose after studying how the
original app (BlockIt) behaves — its design, behaviour and animations were
reverse-engineered with AI assistance, the architecture was understood, and then all of
the code was written fresh. No BlockIt code, assets or trademarks are used.

One feature is Kaizenly's own: the **30-minute session break** with a time-scaled exit
cost, designed from a real user problem (a routine session could only be cancelled,
never paused). See [`SESSION_BREAK_FEATURE.md`](SESSION_BREAK_FEATURE.md).

## What it does

1. **Pick a duration** — presets or a custom value, using a square preset grid and ruler
   wheel. The pixel countdown shifts colour as the duration grows.
2. **Pick a bag** — a bag is a named set of apps (3 ready-made bags + 6 slots of your
   own). When a session starts, every app in the active bag is blocked.
3. **Start the session** — slide to start; a floating pill overlay stays on screen.
   Blocked apps show the block screen with a countdown, +15 min extend (hold, costs a
   parachute), a soundscape pager and slide-to-exit (costs parachutes).
4. **Take a break without losing the session** — with more than 30 minutes left,
   slide-to-exit asks what you mean: a 30-minute break for 1 parachute (the clock
   freezes, the block returns by itself) or ending the session for
   `1 + ceil(hours left)` parachutes.
5. **Earn parachutes** — a separate streak counter rewards qualifying days (a session of
   30 minutes or more); miss a day and that counter resets. The in-app
   "How to get parachutes" page explains the full schedule.
6. **Routines** — three routines that start themselves on schedule, on the days you
   choose, each with its own bag.
7. **Keep the streak** — the Tower grows a block for every day you show up; stats cover
   day, week and month.

Blocking is enforced with an accessibility service (window/app detection), a foreground
service with overlay, a device-admin receiver and a watchdog alarm, so sessions survive
restarts and cannot be swiped away by accident.

## Design

Bright green identity, verified on a real phone:

| Token | Value |
|---|---|
| Accent | `#27F24C` |
| Deep green | `#1DBF3A` / `#17992F` |
| Pale green | `#CBE8C3` |
| Ink | `#1C2D28` |

Neutrals are green-tinted in both light and dark themes. The big countdown is drawn from
square tiles on a 3×5 grid per digit, not a font.

## Build

Requirements: JDK 17 and Android SDK 35.

```powershell
$env:JAVA_HOME="C:\Android\jdk-17"
cd kaizenly
.\gradlew.bat :app:assembleDebug --console=plain
```

APK output: `kaizenly/app/build/outputs/apk/debug/app-debug.apk`

Stack: Kotlin 2.0.21, Compose BOM 2024.12.01, AGP 8.8.2, Gradle 8.10.2, minSdk 28,
compileSdk/targetSdk 35, Room 2.6.1 (KSP), DataStore, Glance 1.1.1.

## Docs

- [`FEATURES.md`](FEATURES.md) — code-level inventory of everything the app does.
- [`COLORS.md`](COLORS.md) — every colour, its role and owning file.
- [`SESSION_BREAK_FEATURE.md`](SESSION_BREAK_FEATURE.md) — the Kaizenly-original break design.
- [`kaizenly/SPEC.md`](kaizenly/SPEC.md) — verified behaviour specification.

## License

Licensed under the MIT License — see the [LICENSE](LICENSE) file.

Kaizenly is an independent project. BlockIt is the product of another developer; no
BlockIt code, assets or trademarks are used in this app.
