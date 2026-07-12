# Testing Phase Prompt

You are running the testing phase for a software project. Read `.specs/testing.md` for the full test plan and `.specs/architecture.md` for system design context.

## Your Task

Implement and run tests covering the critical paths. Produce working test files and report results.

### 1. Backend Unit Tests
- Run existing tests (`./gradlew test`)
- Fix any failures
- Add missing critical tests from the test plan:
  - Match engine: winner always produced, stat-based outcomes, reasonable goal counts
  - Player generator: position-appropriate stats, tier quality ranges
  - Team generator: 32 teams, 25 players each, deterministic order
  - Transfer service: purchase validation, fund transfer, insufficient funds
  - Squad service: starting XI validation (exactly 11, no injured/suspended)

### 2. Frontend Unit Tests
- Run existing tests (`npm test`)
- Fix any failures
- Add missing critical tests:
  - Goal counting (including penalties)
  - Stat attribution per team
  - API client error handling

### 3. Integration Tests
- Repository tests: verify Spring Data queries resolve correctly
  - `findByClubIdAndStartingTrue`
  - `findByTournamentIdAndUserManagedTrue`
  - `searchPlayers` with filters
  - `findTransferListed`
- API endpoint tests: verify request/response contracts
  - POST /api/tournaments → 201
  - GET /api/clubs/{id}/squad → player list
  - POST /api/transfers → validates funds, window, ownership

### 4. End-to-End Smoke Test
- Start fresh tournament
- Verify 32 clubs created with players
- Set starting XI
- Play a match (SSE stream produces events)
- Verify match result persisted
- Advance round
- Buy a player
- Verify budget updated

## Guidelines

- Run all tests and report pass/fail counts
- Fix broken tests before adding new ones
- Use H2 in-memory DB for backend integration tests (`application-test.yml`)
- Use Vitest for frontend tests
- Mock API calls in frontend tests with test fixtures
- Flag any tests that cannot run due to environment limitations (e.g., no Java 21 locally)
- Prioritize tests that would have caught bugs we hit during development:
  - Lombok/Spring Data property naming
  - Goal counting from event descriptions
  - Team selection index mapping
  - Score calculation with penalties
  - State persistence across page reloads
