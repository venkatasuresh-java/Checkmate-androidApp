# CheckMate – Online Multiplayer & Private Rooms

**Status:** Planned  
**Priority:** High  
**Implementation:** Not Started  
**Feature Category:** Online Gaming

---

## 1. Overview

The Online Multiplayer feature will allow CheckMate users to play chess against other players over the internet.

Players will be able to challenge friends, create private rooms, join games using room codes, and participate in online chess matches.

The existing offline human-versus-human gameplay will continue to work independently.

## 2. Objectives

- Support online player-versus-player chess.
- Allow users to create private rooms.
- Allow users to join games using room codes.
- Support real-time move synchronization.
- Manage player connections and disconnections.
- Synchronize chess clocks.
- Validate moves on the server.
- Maintain online game records.
- Provide a reliable multiplayer experience.

## 3. Planned Features

### 3.1 Online Game Modes

- Quick Match – Match with an available player.
- Private Room – Create a private chess game.
- Join Room – Join using a room code.
- Challenge Friend – Invite another registered player.
- Spectator Mode – Watch supported public games.

### 3.2 Private Rooms

Users should be able to:

- Create a private room.
- Generate a unique room code.
- Share the room code with another player.
- Join an existing room.
- Select their preferred chess color where available.
- Start the game when both players are ready.
- Leave a room before the game starts.

### 3.3 Real-Time Gameplay

Requirements:

- Synchronize moves between players.
- Display the opponent's moves immediately.
- Maintain a consistent board position.
- Synchronize game state.
- Handle connection interruptions.
- Prevent duplicate or out-of-turn moves.

### 3.4 Online Chess Clocks

Support:

- Unlimited time.
- 3-minute games.
- 5-minute games.
- 10-minute games.
- 15-minute games.
- Custom time controls.
- Increment-based time controls as a future enhancement.

The server should be authoritative for online clock state.

### 3.5 Connection Management

- Detect connection loss.
- Show opponent connection status.
- Allow reconnection.
- Restore the latest valid game state.
- Define timeout and disconnection rules.
- Handle abandoned games.

### 3.6 Game Results

Support:

- Checkmate.
- Stalemate.
- Draw agreements.
- Resignation.
- Timeout.
- Disconnection outcomes according to defined rules.

### 3.7 Invitations and Challenges

Potential functionality:

- Invite friends.
- Accept or reject challenges.
- Cancel pending invitations.
- Display incoming challenges.
- Notify users when a match is ready.

## 4. Application Architecture

Follow the existing architecture:

**Jetpack Compose + MVVM + Repository Pattern**

Proposed structure:

```text
multiplayer/
├── data/
│   ├── remote/
│   │   ├── MultiplayerApiService.kt
│   │   └── GameSocketService.kt
│   ├── repository/
│   │   └── MultiplayerRepositoryImpl.kt
│   └── model/
│       ├── OnlineGameDto.kt
│       ├── OnlineMoveDto.kt
│       └── RoomDto.kt
│
├── domain/
│   ├── model/
│   │   ├── OnlineGame.kt
│   │   └── MultiplayerRoom.kt
│   └── repository/
│       └── MultiplayerRepository.kt
│
└── ui/
    ├── lobby/
    │   ├── MultiplayerLobbyScreen.kt
    │   └── MultiplayerLobbyViewModel.kt
    ├── room/
    │   ├── PrivateRoomScreen.kt
    │   └── PrivateRoomViewModel.kt
    └── game/
        ├── OnlineGameScreen.kt
        └── OnlineGameViewModel.kt
```

This is a proposed structure. Actual files will be created when implementation begins.

## 5. Backend Requirements

The multiplayer system will require a backend responsible for:

- User authentication.
- Room creation and management.
- Player matchmaking.
- Move validation.
- Game-state management.
- Chess clock synchronization.
- Connection management.
- Game result recording.

Potential technologies:

- Spring Boot backend.
- WebSocket communication.
- REST APIs.
- MySQL or PostgreSQL.
- Redis for temporary room and matchmaking state, if needed.

The existing Kotlin chess engine can be reused on the server for authoritative move validation.

## 6. Security and Fair Play

- Only authenticated users can participate in online games.
- Validate every move on the server.
- Prevent unauthorized room access.
- Prevent duplicate move submissions.
- Protect game sessions.
- Validate player turns.
- Avoid trusting client-provided game results.
- Apply rate limits to relevant endpoints.

## 7. Dependencies

| Feature | Relationship |
|---|---|
| Authentication | Identifies online players |
| Player Profiles | Displays player information |
| Rating System | Updates competitive ratings |
| Cloud Sync | Stores online game records |
| AI Opponent | Independent game mode |

## 8. Implementation Phases

**Phase 1 – Backend Foundation**
- Design multiplayer APIs.
- Define game and room models.
- Integrate authentication.
- Establish WebSocket communication.

**Phase 2 – Private Rooms**
- Implement room creation.
- Generate room codes.
- Implement room joining.
- Manage player readiness.

**Phase 3 – Online Gameplay**
- Synchronize moves.
- Validate moves on the server.
- Synchronize board state.
- Handle game results.

**Phase 4 – Clock and Connection Management**
- Implement server-authoritative clocks.
- Handle disconnections.
- Implement reconnection.
- Restore active game sessions.

**Phase 5 – Matchmaking**
- Implement quick match.
- Add challenge invitations.
- Handle matchmaking queues.

**Phase 6 – Testing**
- Test two-player games.
- Test simultaneous move submissions.
- Test connection interruptions.
- Test clock synchronization.
- Test invalid and unauthorized moves.

## 9. Acceptance Criteria

- [ ] Users can create private rooms.
- [ ] Users can join rooms using room codes.
- [ ] Two players can play a complete online game.
- [ ] Moves synchronize correctly.
- [ ] Server validates all moves.
- [ ] Chess clocks remain authoritative and consistent.
- [ ] Disconnected players can reconnect according to game rules.
- [ ] Game results are recorded correctly.
- [ ] Existing offline gameplay remains unaffected.
- [ ] Automated tests cover multiplayer workflows.

## 10. Future Enhancements

- Global matchmaking.
- Friends list.
- Spectator mode.
- Chat between players.
- Tournaments.
- Ranked and casual queues.
- Anti-cheat mechanisms.
- Regional matchmaking.

---

**Important:** Online multiplayer must use server-authoritative game state and move validation. The Android client must never be trusted as the final authority for online game results.