# ♟️ CheckMate – Android Chess Game

**An offline, local two-player chess application for Android, built with Kotlin, Jetpack Compose and a dedicated chess rules engine.**

![Kotlin](https://img.shields.io/badge/Kotlin-2.0.21-7F52FF?logo=kotlin&logoColor=white)
![Android](https://img.shields.io/badge/Android-minSdk%2024-3DDC84?logo=android&logoColor=white)
![Compile SDK](https://img.shields.io/badge/compileSdk-35-3DDC84?logo=android&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/UI-Jetpack%20Compose-4285F4?logo=jetpackcompose&logoColor=white)
![Material 3](https://img.shields.io/badge/Design-Material%203-6750A4)
![Offline](https://img.shields.io/badge/Network-Offline-brightgreen)

---

## 📌 About the Project

**CheckMate** is an offline Android chess application built with Kotlin and Jetpack Compose. It provides a complete local chess-playing experience with legal move validation, game clocks, move history, game review, and customizable settings.

The project uses a modular architecture with a separate pure Kotlin chess engine responsible for chess rules and move generation.

---

## 📖 Overview

CheckMate is designed to provide a clean and interactive chess experience on Android devices.

The application combines a custom chess engine with a modern Jetpack Compose interface. It supports local two-player gameplay, persistent game sessions, match history, and game replay.

The application works offline and stores game information locally on the device.

### Key Highlights

- Custom chess engine implemented in Kotlin.
- Modern Android interface using Jetpack Compose.
- Local two-player chess gameplay.
- Persistent game sessions and match history.
- Multiple game clock configurations.
- Game review and move replay.
- Modular architecture separating the UI and chess engine.
- Documented roadmap for future feature development.

---

## ✨ Features

### ♟️ Chess Gameplay

- Local human-vs-human gameplay.
- Legal chess move validation.
- Castling.
- En passant.
- Pawn promotion.
- Check and checkmate detection.
- Stalemate detection.
- Draw detection:
  - Threefold repetition.
  - Fifty-move rule.
  - Insufficient material.
- Resignation and draw offers.

### ⏱️ Game Clock

- Unlimited time mode.
- 3-minute, 5-minute, 10-minute and 15-minute presets.
- Custom time configuration from 1 to 180 minutes.
- Clock restoration when undoing moves.

### 🎮 Game Controls

- Undo moves.
- Legal move hints.
- Optional move confirmation.
- Manual and automatic board flipping.
- Save and resume active games.
- Discard active games.

### 📚 Game History & Review

- Local game history.
- Stores the latest 30 games.
- Filter games by outcome.
- Game statistics.
- Review and replay previous games.
- PGN export.

### 🎨 Customization & Experience

- Dark-themed interface.
- Four chessboard color palettes.
- Sound effects.
- Haptic feedback.
- Settings persistence.

### 📱 Additional Features

- Chess rules and instructions screen.
- Accessibility support for the chessboard.
- Performance telemetry.

---

## 🛣️ Future Improvements & Roadmap

CheckMate has a dedicated `futurePlan/` directory containing detailed documentation for planned features.

These features are planned and are **not currently implemented**.

### 1. User Authentication

- User registration and login.
- Secure session management.
- Email verification.
- Password recovery.

Documentation: [`futurePlan/authentication/`](futurePlan/authentication/)

### 2. Player Profiles & Rating System

- Player profiles.
- Chess statistics.
- Elo rating system.
- Achievements and leaderboards.

Documentation: [`futurePlan/player/`](futurePlan/player/)

### 3. Cloud Backup & Synchronization

- Cloud game backups.
- Game history synchronization.
- Settings synchronization.
- Multi-device support.

Documentation: [`futurePlan/cloudSync/`](futurePlan/cloudSync/)

### 4. AI Chess Opponent

- Human-versus-AI gameplay.
- Multiple difficulty levels.
- Position evaluation.
- Intelligent move generation.

Documentation: [`futurePlan/ai/`](futurePlan/ai/)

### 5. Online Multiplayer

- Online player-versus-player games.
- Private rooms and room codes.
- Real-time move synchronization.
- Matchmaking and player challenges.

Documentation: [`futurePlan/multiplayer/`](futurePlan/multiplayer/)

### 6. Advanced Game Analysis

- Move evaluation.
- Mistake and blunder detection.
- Best-move suggestions.
- Game analysis and player performance insights.

Documentation: [`futurePlan/analysis/`](futurePlan/analysis/)

---

## 🛠️ Tech Stack

| Technology | Purpose |
|---|---|
| Kotlin 2.0.21 | Primary programming language |
| Jetpack Compose | Declarative Android UI |
| Material 3 | UI components and theming |
| Android SDK | Android application development |
| Room 2.7.2 | Local database |
| DataStore Preferences 1.1.1 | Persistent application settings |
| Kotlin Coroutines 1.9.0 | Asynchronous operations |
| StateFlow | Reactive UI state management |
| Navigation Compose 2.8.3 | Application navigation |
| Gradle Kotlin DSL | Build configuration |
| JUnit 4.13.2 | Unit testing |
| KSP | Kotlin Symbol Processing |

---

## 🏗️ Architecture

CheckMate follows a modular architecture using the MVVM pattern and repository-based data management.

### Architecture Overview

```text
                  CheckMate Application
                          |
              +-----------+-----------+
              |                       |
           UI Layer               Navigation
              |
          ViewModels
              |
          Domain Layer
              |
           Data Layer
              |
        +-----+------+
        |            |
       Room       DataStore

              |
         Chess Engine
          (Kotlin/JVM)
```

### Main Architectural Components

**1. UI Layer**
- Built using Jetpack Compose and Material 3.
- Contains screens, reusable components, board rendering and themes.

**2. ViewModel Layer**
- Manages screen state and user interactions.
- Uses StateFlow for reactive state updates.

**3. Domain Layer**
- Contains game session management, chess clock, application settings, feedback and performance telemetry.

**4. Data Layer**
- Room database for game records.
- DataStore for application settings and active game persistence.
- Repository pattern for accessing game history.

**5. Chess Engine**
- Implemented as a separate pure Kotlin/JVM module.
- Handles chess positions, moves, attack detection and chess rules.
- Independent of Android UI components.

**6. Dependency Management**
- Uses a manually managed AppContainer for dependency creation and application-level dependencies.

**7. Future Feature Planning**
- The `futurePlan/` directory contains documentation for upcoming features.
- Each feature has its own planning document.
- These documents describe proposed architecture, requirements, implementation phases and acceptance criteria.
- Planned features are separate from the currently implemented application.

---

## 📂 Project Structure

```text
CheckMate/
│
├── app/
│   ├── src/
│   │   ├── main/
│   │   │   ├── kotlin/
│   │   │   │   └── com/developersstop/checkmate/
│   │   │   │       ├── data/
│   │   │   │       │   ├── local/
│   │   │   │       │   │   ├── CheckmateDatabase.kt
│   │   │   │       │   │   ├── GameRecordDao.kt
│   │   │   │       │   │   └── GameRecordEntity.kt
│   │   │   │       │   ├── prefs/
│   │   │   │       │   │   ├── ActiveGameStore.kt
│   │   │   │       │   │   └── SettingsDataStore.kt
│   │   │   │       │   ├── repository/
│   │   │   │       │   │   └── HistoryRepository.kt
│   │   │   │       │   └── PositionCodec.kt
│   │   │   │       │
│   │   │   │       ├── domain/
│   │   │   │       │   ├── feedback/
│   │   │   │       │   │   ├── HapticsEngine.kt
│   │   │   │       │   │   └── SoundEngine.kt
│   │   │   │       │   ├── metrics/
│   │   │   │       │   │   └── PerfTelemetry.kt
│   │   │   │       │   ├── session/
│   │   │   │       │   │   ├── GameModels.kt
│   │   │   │       │   │   └── GameSession.kt
│   │   │   │       │   ├── AppSettings.kt
│   │   │   │       │   └── ChessClock.kt
│   │   │   │       │
│   │   │   │       ├── navigation/
│   │   │   │       │   ├── CheckmateNavHost.kt
│   │   │   │       │   └── Routes.kt
│   │   │   │       │
│   │   │   │       ├── ui/
│   │   │   │       │   ├── board/
│   │   │   │       │   │   ├── BoardAccessibility.kt
│   │   │   │       │   │   ├── BoardGeometry.kt
│   │   │   │       │   │   ├── ChessBoard.kt
│   │   │   │       │   │   ├── CoordinateRails.kt
│   │   │   │       │   │   ├── PieceLayer.kt
│   │   │   │       │   │   └── SquareOverlays.kt
│   │   │   │       │   ├── components/
│   │   │   │       │   │   ├── Buttons.kt
│   │   │   │       │   │   ├── Cards.kt
│   │   │   │       │   │   ├── Dialogs.kt
│   │   │   │       │   │   ├── ModalShell.kt
│   │   │   │       │   │   ├── NavBar.kt
│   │   │   │       │   │   ├── PieceGlyph.kt
│   │   │   │       │   │   └── SettingRows.kt
│   │   │   │       │   ├── game/
│   │   │   │       │   │   ├── GameScreen.kt
│   │   │   │       │   │   └── GameViewModel.kt
│   │   │   │       │   ├── history/
│   │   │   │       │   │   ├── HistoryScreen.kt
│   │   │   │       │   │   ├── HistoryViewModel.kt
│   │   │   │       │   │   └── ReviewScreen.kt
│   │   │   │       │   ├── home/
│   │   │   │       │   │   ├── HomeScreen.kt
│   │   │   │       │   │   └── HomeViewModel.kt
│   │   │   │       │   ├── rules/
│   │   │   │       │   │   ├── RuleContent.kt
│   │   │   │       │   │   └── RulesScreen.kt
│   │   │   │       │   ├── settings/
│   │   │   │       │   │   ├── SettingsScreen.kt
│   │   │   │       │   │   └── SettingsViewModel.kt
│   │   │   │       │   └── theme/
│   │   │   │       │       ├── BoardTheme.kt
│   │   │   │       │       ├── CheckmateTheme.kt
│   │   │   │       │       ├── Color.kt
│   │   │   │       │       ├── Shape.kt
│   │   │   │       │       └── Type.kt
│   │   │   │       │
│   │   │   │       ├── AppContainer.kt
│   │   │   │       ├── CheckmateApp.kt
│   │   │   │       └── MainActivity.kt
│   │   │
│   │   │   ├── res/
│   │   │   └── AndroidManifest.xml
│   │   │
│   │   ├── test/
│   │   │   └── kotlin/com/developersstop/checkmate/
│   │   │       ├── AppSettingsTest.kt
│   │   │       ├── ChessClockTest.kt
│   │   │       ├── GameSessionTest.kt
│   │   │       ├── HistoryFilterTest.kt
│   │   │       ├── PerfTelemetryTest.kt
│   │   │       └── PositionCodecTest.kt
│   │   │
│   │   └── androidTest/
│   │       └── kotlin/com/developersstop/checkmate/ui/history/
│   │           └── HistoryFilterUiTest.kt
│   │
│   ├── build.gradle.kts
│   └── proguard-rules.pro
│
├── engine/
│   ├── src/
│   │   ├── main/kotlin/com/developersstop/checkmate/engine/
│   │   │   ├── AttackMap.kt
│   │   │   ├── CastlingRights.kt
│   │   │   ├── Color.kt
│   │   │   ├── FenGenerator.kt
│   │   │   ├── Move.kt
│   │   │   ├── MoveGenerator.kt
│   │   │   ├── Perft.kt
│   │   │   ├── Piece.kt
│   │   │   ├── PieceType.kt
│   │   │   ├── Position.kt
│   │   │   ├── Promotion.kt
│   │   │   ├── RuleEngine.kt
│   │   │   ├── SanGenerator.kt
│   │   │   ├── Slow.kt
│   │   │   └── Square.kt
│   │   │
│   │   └── test/kotlin/com/developersstop/checkmate/engine/
│   │       ├── ApplyMoveTest.kt
│   │       ├── CastlingTest.kt
│   │       ├── FenRoundTripTest.kt
│   │       ├── MateAndStalemateTest.kt
│   │       ├── MaterialAndCountersTest.kt
│   │       ├── MoveGenTest.kt
│   │       ├── PerftTest.kt
│   │       └── SanTest.kt
│   │
│   └── build.gradle.kts
│
├── futurePlan/
│   ├── authentication/
│   ├── ai/
│   ├── multiplayer/
│   ├── player/
│   ├── cloudSync/
│   └── analysis/
│
├── gradle/
│   ├── wrapper/
│   │   └── gradle-wrapper.properties
│   └── libs.versions.toml
│
├── .gitignore
├── build.gradle.kts
├── gradle.properties
├── gradlew
├── gradlew.bat
├── local.properties.example
├── settings.gradle.kts
└── README.md
```

**Note:** The project tree lists manually maintained source and configuration files. Generated files, IDE metadata, build outputs, local SDK configuration and downloaded wrapper binaries are intentionally omitted.

---
## 📸 Screenshots

<p align="center">
  <img src="screenshots/home-screen.jpeg" width="220" alt="Home Screen"/>
  <img src="screenshots/game-screen.jpeg" width="220" alt="Chess Game"/>
  <img src="screenshots/game-settings.jpeg" width="220" alt="Game Settings"/>
</p>

<p align="center">
  <img src="screenshots/game-history.jpeg" width="220" alt="Game History"/>
  <img src="screenshots/game-review.jpeg" width="220" alt="Game Review"/>
</p>

---

## ⚙️ Installation & Setup

### Prerequisites

Make sure the following tools are installed:

- Android Studio with support for the project's Android Gradle Plugin.
- JDK 21.
- Android SDK 35.
- Git.

### 1. Clone the Repository

```bash
git clone https://github.com/venkatasuresh-java/final-chess-app.git
```

### 2. Open the Project

Open the cloned `final-chess-app` directory in Android Studio.

### 3. Configure Android SDK

Create your local SDK configuration using Android Studio or copy the example configuration:

```powershell
Copy-Item local.properties.example local.properties
```

Update the SDK path in `local.properties` if necessary.

### 4. Sync Gradle

Allow Android Studio to sync the Gradle project and download the required dependencies.

### 5. Run the Application

Select an Android emulator or connect an Android device, then run the `app` configuration.

---

## 🧪 Build & Testing

The project contains separate test suites for the Android application and chess engine.

Run these commands from the project root.

### Build Debug APK

```bash
./gradlew :app:assembleDebug
```

### Run Application Unit Tests

```bash
./gradlew :app:testDebugUnitTest
```

### Run Chess Engine Tests

```bash
./gradlew :engine:test
```

### Run Extended Chess Engine Tests

```bash
./gradlew :engine:test -PincludeSlowTests=true
```

### Run Android Instrumentation Tests

```bash
./gradlew :app:connectedDebugAndroidTest
```

### Install on Connected Device

```bash
./gradlew installDebug
```

### Build Release APK

```bash
./gradlew :app:assembleRelease
```

**Note:** The release build is configured for minification and resource shrinking but is not signed with a release signing configuration.

---

## 🔐 Permissions & Privacy

CheckMate is designed to work offline.

- Game records are stored locally using Room.
- Application settings are stored using DataStore.
- Active game information is persisted locally.
- No internet permission is declared.
- Vibration permission is used for haptic feedback.
- No online account or cloud synchronization is currently required.

The application does not require an internet connection for its core chess gameplay.

---

## 📦 Release Information

| Property | Value |
|---|---|
| Application Name | CheckMate |
| Application ID | `com.developersstop.checkmate` |
| Version Name | 1.0.0 |
| Version Code | 1 |
| Minimum Android Version | Android 7.0 (API 24) |
| Compile SDK | 35 |
| Target SDK | 35 |
| Build Type | Debug / Release |

---

## 📄 License

This project currently does not include a `LICENSE` file. No open-source license has been specified yet.

---

## 👨‍💻 Author

**CheckMate** is developed as an Android chess application project using Kotlin, Jetpack Compose and a custom chess engine.

**GitHub Repository:**  
https://github.com/venkatasuresh-java/final-chess-app

---

⭐ If you find this project interesting, consider starring the repository!