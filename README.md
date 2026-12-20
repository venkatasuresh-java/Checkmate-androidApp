# CheckMate

Local two-player chess for Android — offline, no account, no ads, no network permission.

---

## Overview / Description

**CheckMate** is a native Android reimplementation of the single-file web prototype
`checkmate_local_2_player_chess.html` that ships alongside this repository. The prototype's
placeholders are replaced with real behaviour: a pure-Kotlin chess rules engine, a Jetpack Compose
UI, Room-backed match history, DataStore-backed settings, timestamp-based clocks, and PGN export.

The project is split into two Gradle modules:

| Module | Type | Role |
|---|---|---|
| `:engine` | Pure Kotlin / JVM (no Android imports) | Board representation, move generation, legality, SAN/PGN, FEN, perft oracle |
| `:app`   | Android application                  | Compose screens, session state machine, clocks, persistence, audio/haptics |

Key facts:

| Item | Value |
|---|---|
| Application ID | `com.developersstop.checkmate` |
| Launcher label | CheckMate |
| Debug application ID | `com.developersstop.checkmate.debug` |
| Version | `versionCode 1`, `versionName 1.0.0` |
| `minSdk` | 24 (Android 7.0) |
| `targetSdk` / `compileSdk` | 35 (Android 15) |
| Orientation | Portrait-locked |
| Architecture | Single Activity + Navigation Compose |
| Network | Not used — `INTERNET` permission is absent |
| Only runtime permission | `android.permission.VIBRATE` |

> The **Human vs AI** card is intentionally visible but locked and labelled **COMING SOON**. The
> engine it would need exists; an opponent mode does not.

---

## Badges

No CI, badge service, or publishing pipeline is configured for this repository, so no shields are
included. If you add CI later, these are the checks worth badge-ing:

```
:app:assembleDebug  ·  :app:testDebugUnitTest  ·  :app:lintDebug  ·  :engine:test
```

---

## Demo / Screenshots

No screenshots, recordings, or demo assets are committed to the repository.

`app/src/main/res/` contains only launcher icon vectors (`ic_launcher_background.xml`,
`ic_launcher_foreground.xml`, adaptive `mipmap-anydpi` icons) — no image or video assets suitable
for a demo section.

To capture your own:

1. Run the app on a device or emulator (see [Installation](#installation)).
2. Screenshots land under `app/build/outputs/` … or capture directly from the emulator.
3. Place them in `docs/screenshots/` and reference them here.

The original interactive prototype, `checkmate_local_2_player_chess.html`, can be opened in a
desktop browser for a visual reference of the intended design.

---

## Table of Contents

- [Overview / Description](#overview--description)
- [Badges](#badges)
- [Demo / Screenshots](#demo--screenshots)
- [Features](#features)
- [Tech Stack](#tech-stack)
- [Prerequisites](#prerequisites)
- [Installation](#installation)
- [Configuration / Environment Variables](#configuration--environment-variables)
- [Usage](#usage)
- [Testing](#testing)
- [Project Structure](#project-structure)
- [Roadmap](#roadmap)
- [Contributing](#contributing)
- [License](#license)
- [Contact / Acknowledgments](#contact--acknowledgments)

---

## Features

### Chess rules (`:engine`)

- Full piece movement for pawn, knight, bishop, rook, queen, and king.
- Castling, with per-side kingside/queenside rights and every revocation case (king move, rook
  move, rook captured, king in check, attacked transit square, occupied path).
- En passant, including the target square published by a double pawn push.
- Promotion expanded to four candidate moves (queen, rook, bishop, knight) with an in-app picker.
- Check detection, checkmate, and stalemate.
- Draw detection: stalemate, mutual agreement, threefold repetition, 50-move rule, insufficient
  material (same-colour-complex bishops included), and flag-fall against a dead position.
- FEN parsing and generation, plus exact position round-tripping.
- SAN move labels and numbered PGN movetext.
- `AttackMap`: reverse "is this square attacked?" lookup rather than full-board move generation.
- `Perft`: move-count oracle with published expectations for six standard positions, including
  Kiwipete.

### Match play (`:app`)

- Home screen with player names, side swap, time control presets, and a **Resume** card.
- Unlimited time control plus 3 / 5 / 10 / 15 minute presets and a custom 1–180 minute value.
- Timestamp-based two-sided clocks that keep running across backgrounding and process death.
- Undo, which restores both position and clock values.
- Board flip, auto-flip-after-turn option, and optional move confirmation.
- Legal-move dots and capture-ring overlays; configurable on/off.
- Captured-material trays with a material-advantage badge.
- Resign and offer-draw with confirmation dialogs.
- Saved-game resume with real clock values; hidden when there is nothing to resume.
- In-game review mode (step through the finished match without leaving the game screen).

### History

- Room-backed record of finished matches; starts empty, no seeded fake games.
- Stats strip: total games, white wins, black wins, draws.
- Outcome filter cycling all → white → black → draw → all.
- Per-game replay screen opened by record id.
- Records capped to the most recent 30; clear-all with confirmation.

### Rules screen

- The prototype's rule cards grouped into Basics, Piece moves, Special rules, and Endgame.
- Bookmarkable (persisted).

### Settings

- Toggles: auto-flip, move confirmation, show legal moves, sound effects, haptic feedback.
- Four board palettes: Forest green, Classic wood, Dark slate, Midnight blue.
- Default time control, reset statistics, and the real `versionName`.
- Editable white/black player names.

### Extras beyond the prototype

- SAN move list panel and PGN export to clipboard/share sheet.
- TalkBack-readable board via a 64-node accessibility grid.
- Synthesized move/check/game-over sounds (no bundled audio assets) and haptics.
- Debug-only performance telemetry routed through `PerfTelemetry`.

---

## Tech Stack

### Language & build

| Tool | Version |
|---|---|
| Kotlin | 2.0.21 |
| Java / Kotlin JVM target | 21 |
| Android Gradle Plugin | 8.5.2 |
| Gradle wrapper | 8.7 (`gradle-8.7-bin`) |
| Build scripts | Gradle Kotlin DSL with a version catalog (`gradle/libs.versions.toml`) |
| KSP | 2.0.21-1.0.27 |

### UI

- Jetpack Compose (BOM `2024.10.01`) — Material 3, Foundation, Material Icons Extended
- `compose-compiler` supplied by the Kotlin Compose plugin (`org.jetbrains.kotlin.plugin.compose`)
- `androidx.activity:activity-compose` 1.9.3
- `androidx.navigation:navigation-compose` 2.8.3
- `androidx.lifecycle` 2.8.7 (ViewModel Compose, Runtime Compose, Runtime KTX)
- `androidx.core:core-splashscreen` 1.0.1
- `androidx.core:core-ktx` 1.13.1, `androidx.appcompat` 1.7.0

### Data & async

- Room 2.7.2 (runtime, ktx, KSP compiler) — database `checkmate.db`, exported schema JSON
- `androidx.datastore:datastore-preferences` 1.1.1
- `kotlinx-coroutines` 1.9.0

### Dependency injection

Manual: a single `AppContainer` constructed by `CheckmateApp` holds the app-scoped coroutine scope,
settings store, saved-game store, Room database, history repository, sound engine, haptics engine,
and telemetry. No Hilt, no annotation processing beyond Room's KSP compiler.

### Testing

- JUnit 4.13.2, Google Truth 1.4.4, Turbine 1.2.0
- Robolectric 4.13 (unit tests include Android resources)
- `androidx.arch.core:core-testing` 2.2.0, `room-testing` 2.7.2
- `androidx.test.ext:junit` 1.2.1, Espresso 3.6.1, `compose-ui-test-junit4`
- `kotlinx-coroutines-test` 1.9.0

---

## Prerequisites

1. **JDK 21** — the build sets `sourceCompatibility`/`targetCompatibility` to `VERSION_21` in `:app`
   and `jvmToolchain(21)` in `:engine`. Android Studio's bundled JetBrains Runtime must therefore be
   21 or newer.
2. **Android Studio** (current stable) — supplies the SDK manager, the emulator, and the Gradle
   integration.
3. **Android SDK Platform 35 (Android 15)** and **Platform-Tools**, installed via
   *SDK Manager → SDK Platforms / SDK Tools*.
4. **Gradle** — not needed separately; the wrapper (`gradlew` / `gradlew.bat`) resolves Gradle 8.7.
5. Roughly 10 GB of free disk space for the IDE, SDK, emulator image, and build caches.
6. Internet access for the first Gradle sync, which downloads the wrapper distribution and every
   dependency.

`minSdk 24` means the app installs on Android 7.0 and newer.

---

## Installation

1. **Get the source.** Clone or copy the repository. The project root is the folder that contains
   `settings.gradle.kts` — open *that* folder directly in Android Studio
   (*File ▸ Open*), not a nested subdirectory.

2. **Point the build at your SDK.** Studio writes `local.properties` automatically. If you build
   from a command line on a fresh clone, copy `local.properties.example` → `local.properties` and
   set `sdk.dir` to your SDK location.

3. **Sync Gradle.** *File ▸ Sync Project with Gradle Files*. The first sync downloads Gradle 8.7 and
   all dependencies.

4. **Build the debug APK.**

   ```bash
   # Windows
   gradlew.bat :app:assembleDebug

   # macOS / Linux
   ./gradlew :app:assembleDebug
   ```

   Output: `app/build/outputs/apk/debug/app-debug.apk`.

5. **Install and run.** Either press **Run ▸ app** in Android Studio and pick a device or emulator,
   or install the built APK:

   ```bash
   adb install -r app/build/outputs/apk/debug/app-debug.apk
   adb shell am start -n com.developersstop.checkmate.debug/com.developersstop.checkmate.MainActivity
   ```

   > The debug build appends `.debug` to the application ID, so it installs side by side with a
   > release build.

---

## Configuration / Environment Variables

| File | Committed? | Purpose |
|---|---|---|
| `local.properties` | No (git-ignored) | `sdk.dir=<absolute path to your Android SDK>` |
| `local.properties.example` | Yes | Template for the above |
| `gradle.properties` | Yes | Build-wide Gradle settings |
| `gradle/libs.versions.toml` | Yes | Single source of truth for every dependency and plugin version |
| `app/proguard-rules.pro` | Yes | R8 rules for Room, Kotlin metadata, engine shrinkage |

### Gradle properties (`gradle.properties`)

```properties
org.gradle.jvmargs=-Xmx2048m -Dfile.encoding=UTF-8
android.useAndroidX=true
kotlin.code.style=official
android.enableJetifier=false
android.defaults.buildfeatures.buildconfig=true
android.nonTransitiveRClass=true
```

### Release signing

The `release` build type deliberately declares **no** `signingConfig`, so `assembleRelease` produces
an unsigned (but minified) APK. To sign a release you must add your own keystore and reference it —
signing material is never committed.

Create a keystore:

```bash
keytool -genkeypair -v -keystore checkmate.keystore -alias checkmate \
        -keyalg RSA -keysize 2048 -validity 10000
```

Supply credentials from outside the repository (recommended: `~/.gradle/gradle.properties`):

```properties
CHECKMATE_STORE_FILE=/absolute/path/checkmate.keystore
CHECKMATE_STORE_PASSWORD=...
CHECKMATE_KEY_ALIAS=checkmate
CHECKMATE_KEY_PASSWORD=...
```

`.gitignore` already excludes `*.keystore` and `*.jks`. Adding the matching `signingConfigs.release`
block in `app/build.gradle.kts` is left to the maintainer on purpose.

### Version-catalog invariants

If you edit `gradle/libs.versions.toml`, these constraints must hold:

- `ksp` must share the exact Kotlin number: `<kotlin>-<ksp release>`.
- AGP must not exceed what the wrapper's Gradle supports (Gradle 8.7 → AGP 8.5.x).
- Compose artifacts must not be pinned individually below the BOM.
- `compileSdk` must be ≥ `targetSdk`.

### User-visible settings

Persisted in DataStore (`AppSettings`): auto-flip, move confirmation, show legal moves, sound,
haptics, board theme id, default minutes, rules bookmark, and both player names.

---

## Usage

### Start a match

1. On **Home**, optionally edit the White and Black player names and tap **Swap sides**.
2. Pick a time control — ∞, 3, 5, 10, 15 minutes, or a custom 1–180 minute value.
3. Tap **Start match**.

### Play

- Tap a piece to select it; legal destinations appear as dots (rings for captures).
- Tap a destination to move, or tap **Cancel**. If *Move confirmation* is on in Settings, confirm
  again in the inline bar.
- Promotion opens a picker offering queen, rook, bishop, and knight.
- The action bar exposes **Undo**, **Flip**, **Offer draw**, and **Resign**; the header exposes
  pause-and-exit, sound toggle, board flip, and the move-list toggle.
- Clocks tick per side. With ∞ selected, the clock displays `∞`.
- Background the app and return: elapsed wall-clock time is charged to the side that was to move.

### Review and history

- After a match ends, the result modal offers **New game**, **Review board**, **Home**, and
  **Share PGN**.
- **History** (bottom navigation) lists finished matches with result, reason, time control, move
  count, and a **Review** action. Tap `☰` to cycle the outcome filter; **Clear history** wipes all
  records after confirmation.

### Settings

**Settings** (top bar on Home) controls gameplay toggles, audio/haptics, board palette, default
time control, statistics reset, and shows the app version.

### Performance telemetry (debug builds only)

Debug builds log counters to logcat; filter with `adb logcat | grep checkmate`:

| Tag | Example line | Measures |
|---|---|---|
| `checkmate.perf` | `cold-start …ms (appCreated -> first frame)` | `AppContainer` construction through the first drawn frame |
| `checkmate.perf` | `lazy-list history n=3 firstFrameMs=4` | History `LazyColumn`'s first frame after its item list changed |
| `checkmate.perf` | `match played 173.5s, 1 moves, 173.46s/move, result=…` | Wall-clock length and pace of a finished match |

All timing goes through `PerfTelemetry` (`debugOnly = BuildConfig.DEBUG`), and every timestamp it
reads is `SystemClock.elapsedRealtime`. Release builds log nothing.

---

## Testing

Run from the repository root (the folder containing `gradlew`).

```bash
# 1. Chess rules — fast, no device needed
./gradlew :engine:test

#    ...including the slow perft depth-5 test (~4.9M nodes)
./gradlew :engine:test -PincludeSlowTests=true

# 2. Full debug APK
./gradlew :app:assembleDebug

# 3. App unit tests (session state machine, clock, position codec, history filter, telemetry)
./gradlew :app:testDebugUnitTest

# 4. Android Lint
./gradlew :app:lintDebug

# 5. Instrumented UI tests — requires a device or emulator
./gradlew :app:connectedDebugAndroidTest
```

### What the suites cover

| Suite | Location | Notes |
|---|---|---|
| Engine tests | `engine/src/test/kotlin/.../engine/` | Move generation per piece, castling rights and attacked squares, `applyMove` side effects, FEN round-trip and malformed-FEN rejection, mate/stalemate/pin detection, insufficient material, 50-move and repetition counters, SAN disambiguation and PGN, perft against published node counts |
| App unit tests | `app/src/test/kotlin/.../` | `GameSession` (selection, commit, undo-with-clocks, confirmation gating, promotion, mate/stalemate, resign/draw, review, repetition after undo), `ChessClock`, `PositionCodec`, `AppSettings`, `HistoryFilter`, `PerfTelemetry` |
| Instrumented tests | `app/src/androidTest/kotlin/.../ui/history/` | `HistoryFilterUiTest` drives the real History screen, pins the filter content description and the "Showing: …" line, and asserts the filtered-empty state |

`@Category(Slow::class)` tests are excluded by default; `-PincludeSlowTests=true` includes them.

### Instrumented-test side effect

`:app:connectedDebugAndroidTest` **uninstalls** the tested APK when it finishes, which clears the
app's data on that device — the emulator's match history is gone afterwards. That is a harness
behaviour, not something the tests do.

> `HistoryFilterUiTest` seeds its own rows and deletes exactly those by id; it never calls
> `clearAll()`.

---

## Project Structure

```
ChessGame/                          # repository root (open THIS folder in Android Studio)
├── settings.gradle.kts             # root project "CheckMate", includes :app and :engine
├── build.gradle.kts                # root plugin declarations
├── gradle.properties               # Gradle/AGP behaviour flags
├── gradlew / gradlew.bat           # Gradle 8.7 wrapper launchers
├── gradle/
│   ├── libs.versions.toml          # version catalog — every dependency pin
│   └── wrapper/                    # gradle-wrapper.jar + gradle-wrapper.properties
├── local.properties                # machine-local sdk.dir (git-ignored)
├── local.properties.example        # template for the above
├── .gitignore
├── README.md                       # this file
├── PROGRESS.md                     # build log, design decisions, bug history
├── problems.md                     # observed issues, mismatches, and open items
├── checkmate_local_2_player_chess.html   # original web prototype (design reference)
│
├── app/                            # :app — Android UI module
│   ├── build.gradle.kts
│   ├── proguard-rules.pro
│   ├── schemas/                    # Room exported schema JSON
│   │   └── com.developersstop.checkmate.data.local.CheckmateDatabase/1.json
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml
│       │   ├── kotlin/com/developersstop/checkmate/
│       │   │   ├── CheckmateApp.kt                 # Application; owns AppContainer
│       │   │   ├── AppContainer.kt                 # manual DI graph
│       │   │   ├── MainActivity.kt                 # single Activity, splash, nav host
│       │   │   ├── navigation/                     # Routes, CheckmateNavHost
│       │   │   ├── domain/                         # ChessClock, AppSettings
│       │   │   │   ├── session/                    # GameModels, GameSession
│       │   │   │   ├── feedback/                   # SoundEngine, HapticsEngine
│       │   │   │   └── metrics/                    # PerfTelemetry
│       │   │   ├── data/
│       │   │   │   ├── PositionCodec.kt
│       │   │   │   ├── local/                      # CheckmateDatabase, GameRecordEntity, GameRecordDao
│       │   │   │   ├── prefs/                      # SettingsDataStore, ActiveGameStore
│       │   │   │   └── repository/                 # HistoryRepository
│       │   │   └── ui/
│       │   │       ├── home/ game/ history/ rules/ settings/
│       │   │       ├── board/                      # ChessBoard, BoardCanvas, PieceLayer, overlays, accessibility
│       │   │       ├── components/                 # Buttons, Dialogs, NavBar, MoveListPanel, PieceGlyph
│       │   │       └── theme/                      # Color, Type, Shape, BoardTheme, CheckmateTheme
│       │   └── res/                                # strings, colors, themes, launcher icons, backup rules
│       ├── test/kotlin/                            # JVM unit tests (Robolectric available)
│       └── androidTest/kotlin/                     # instrumented Compose UI tests
│
└── engine/                         # :engine — pure Kotlin/JVM chess rules
    ├── build.gradle.kts
    └── src/
        ├── main/kotlin/com/developersstop/checkmate/engine/
        │   ├── Position.kt  Square.kt  Piece.kt  PieceType.kt  Color.kt
        │   ├── Move.kt  MoveGenerator.kt  RuleEngine.kt  AttackMap.kt
        │   ├── CastlingRights.kt  Promotion.kt
        │   ├── FenGenerator.kt  SanGenerator.kt
        │   └── Perft.kt  Slow.kt
        └── test/kotlin/com/developersstop/checkmate/engine/
            ├── MoveGenTest.kt  CastlingTest.kt  ApplyMoveTest.kt
            ├── MateAndStalemateTest.kt  MaterialAndCountersTest.kt
            ├── FenRoundTripTest.kt  SanTest.kt  PerftTest.kt
            └── Slow.kt                             # test category marker
```

Build outputs (`app/build/`, `engine/build/`), caches (`.gradle/`, `.kotlin/`), and IDE files
(`.idea/`) are generated and git-ignored.

### Package map

| Package | Responsibility |
|---|---|
| `com.developersstop.checkmate` | App entry points and the DI container |
| `com.developersstop.checkmate.navigation` | Route constants and the Navigation Compose graph |
| `com.developersstop.checkmate.domain` | Clock, settings, session state machine, audio/haptics, telemetry |
| `com.developersstop.checkmate.data` | Room, DataStore, position codec, repository boundary |
| `com.developersstop.checkmate.ui` | Compose screens, board rendering, shared components, theme |
| `com.developersstop.checkmate.engine` | Chess rules, independent of Android |

---

## Roadmap

- **Human vs AI.** The card stays locked and labelled *COMING SOON*. `:engine` is structured so a
  search layer can be added without touching `:app`.
- **Engine hardening.** Incremental/undo-aware attack maps and an evaluation function once an
  opponent mode is attempted.
- **Richer history filtering.** The outcome filter is cycle-only; a multi-select filter sheet and
  text search are not implemented.
- **Broader instrumented coverage.** Only the History screen is driven on-device today; game,
  promotion, clock, and review flows are covered on the JVM only.
- **Release pipeline.** A committed signing configuration and a release workflow.
- **Localisation.** Unused result sentences and accessibility strings in `strings.xml` are kept as
  localisation-ready scaffolding.
- **SDK currency.** `compileSdk`/`targetSdk` are pinned to 35; raising them requires verifying AGP
  and the Gradle wrapper move together.

---

## Contributing

Contributions are welcome. Before opening a change:

1. Confirm the change belongs in the right module. Chess-rule changes belong in `:engine`, which
   must not import Android classes; screen and interaction changes belong in `:app`.
2. Add or update tests in the matching source set (`engine/src/test`, `app/src/test`, or
   `app/src/androidTest`).
3. Run the checks in [Testing](#testing) and make sure `:app:lintDebug` reports no new errors.
4. Keep every dependency version in `gradle/libs.versions.toml` rather than inside a module's
   `build.gradle.kts`, and respect the invariants listed under
   [Configuration / Environment Variables](#configuration--environment-variables).
5. Never commit signing material, `local.properties`, or anything under a `build/` directory.
6. Update `PROGRESS.md` when you make a design decision worth recording, and note remaining gaps.

There are no committed issue or pull-request templates, no code-of-conduct file, and no CLA.

---

## License

**No license is declared for this project.** There is no `LICENSE` or `LICENSE.txt` file in the
repository, no `license` block in either `build.gradle.kts`, and no license header in the source
files.

Until a license is added, the default copyright terms apply and others may not copy, distribute, or
modify the code. Choose and add a license before publishing or accepting external contributions.

---

## Contact / Acknowledgments

**Maintainers**

No maintainer contact details (email, profile URL, or organization page) are recorded anywhere in
this repository. The package namespace `com.developersstop.checkmate` implies the "Developers Stop"
group but supplies no way to reach them.

**Acknowledgments**

- The original single-file prototype `checkmate_local_2_player_chess.html`, which is included in
  this repository and defines CheckMate's visual design and feature set.
- The published perft node counts used as the engine's correctness oracle, including the Kiwipete
  position.
- The Jetpack Compose, Room, DataStore, Navigation, Lifecycle, and Material 3 libraries, and the
  Kotlin and Gradle toolchains.
