# Testing — EU Cup: Lightweight Football Manager

## Testing Strategy

| Layer | Tool | Focus |
|-------|------|-------|
| Unit (Backend) | JUnit 5 + Mockito | Services, match engine, generators |
| Integration (Backend) | Spring Boot Test + Testcontainers | API endpoints, DB operations |
| Unit (Frontend) | Vitest + React Testing Library | Components, hooks, utilities |
| E2E | Playwright | Full user flows through the browser |

## Backend Unit Tests

### Match Engine Tests

#### MatchEngine
- [ ] Two equal teams produce roughly even results over 100 simulations (40–60% win rate each)
- [ ] Elite team vs underdog wins >70% of simulations
- [ ] Every match produces a winner (no draws after extra time + penalties)
- [ ] Event count per match is 20–35 (reasonable range)
- [ ] Home team bonus: home team wins slightly more often (~55%) for equal teams
- [ ] All events have valid minutes (0–90, or 91–120 for extra time)
- [ ] Goals never exceed reasonable bounds (no 20-0 results in normal conditions)

#### EventGenerator
- [ ] Goal events reference a player with shooting stat > 0
- [ ] Assist players are different from scorer
- [ ] Yellow card events reference a player
- [ ] Red card results in player being removed from available pool for remainder
- [ ] Injury events set player as injured
- [ ] Higher shooting stat → higher goal probability (statistical test over N runs)
- [ ] Higher defending stat → fewer goals conceded (statistical test over N runs)
- [ ] GK saving: high GK defending reduces goals conceded

#### PenaltyShootout
- [ ] Always produces a winner
- [ ] Result is 5 rounds minimum (unless mathematically decided earlier)
- [ ] Sudden death triggers correctly after 5-5
- [ ] Higher shooting stat wins more penalties over many simulations
- [ ] Events generated for each penalty (PENALTY type)

#### StatCalculator
- [ ] Team strength calculation: average of 11 players' overall ratings
- [ ] Home bonus adds +2 to home team strength
- [ ] Formation fit: player in natural position gets bonus, out of position gets penalty
- [ ] Empty/null squad throws appropriate exception

### Player Generator Tests

- [ ] Generated GK has defending > shooting (on average over 100 players)
- [ ] Generated ST has shooting > defending (on average)
- [ ] Generated CB has defending > dribbling (on average)
- [ ] All stats are within 1–99 range
- [ ] Overall rating matches weighted average of stats for position
- [ ] Elite tier players have avg overall 82–88
- [ ] Underdog tier players have avg overall 60–67
- [ ] Star players are 5–15 points above team average
- [ ] Market value formula: `overall * 100_000 * ageFactor` — verify calculation
- [ ] Age is always 16–40
- [ ] Position distribution per team matches expected squad composition

### Team Generator Tests

- [ ] Generates exactly 25 players per team
- [ ] Squad has correct position breakdown (2 GK, 4 CB, 2 LB, 2 RB, etc.)
- [ ] Team tier distribution: 4 elite, 8 strong, 12 mid, 8 underdogs
- [ ] Budget assignment matches tier ranges
- [ ] All 32 teams have unique names
- [ ] Short names are exactly 3 characters

### Service Tests

#### TournamentService
- [ ] `createTournament()` creates 32 clubs + ~800 players + 16 R32 matches
- [ ] Bracket is randomly seeded (different each time)
- [ ] `advanceRound()` correctly pairs winners for next round
- [ ] `advanceRound()` fails if not all matches in round are complete
- [ ] Round progression: R32 → R16 → QF → SF → FINAL → COMPLETED
- [ ] Winner set correctly after final

#### TransferService
- [ ] `purchase()` — sufficient funds: player moves, funds transfer, record created
- [ ] `purchase()` — insufficient funds: returns error, no state change
- [ ] `purchase()` — player not TRANSFER_LISTED: returns error
- [ ] `purchase()` — transfer window closed: returns error
- [ ] `purchase()` — buying own player: returns error
- [ ] `purchase()` is transactional: partial failure rolls back all changes
- [ ] `listForSale()` — updates player status + market value
- [ ] `unlist()` — reverts status to AVAILABLE

#### SquadService
- [ ] `setStartingXI()` — valid lineup of 11 saves correctly
- [ ] `setStartingXI()` — less than 11 players: error
- [ ] `setStartingXI()` — more than 11 players: error
- [ ] `setStartingXI()` — player not in club: error
- [ ] `setStartingXI()` — injured player: error
- [ ] `setStartingXI()` — suspended player: error
- [ ] `setStartingXI()` — position doesn't match formation: error
- [ ] AI auto-select picks highest-rated available player per position

#### MatchService
- [ ] `simulateUserMatch()` creates events and persists match result
- [ ] `simulateAiMatch()` resolves instantly, persists result
- [ ] `simulateRemainingMatches()` resolves all non-user matches in a round
- [ ] Match status transitions: SCHEDULED → IN_PROGRESS → COMPLETED
- [ ] Scores in match table match event counts (goals)

#### ClubService
- [ ] `getClub()` returns correct club with computed fields (player count, avg rating)
- [ ] `updateFormation()` persists and validates formation string
- [ ] Invalid formation string returns error

#### PlayerService
- [ ] `searchPlayers()` with position filter returns only that position
- [ ] `searchPlayers()` with minRating filter excludes lower-rated players
- [ ] `searchPlayers()` with maxPrice filter excludes expensive players
- [ ] `searchPlayers()` with status=TRANSFER_LISTED returns only listed players
- [ ] `searchPlayers()` with excludeClubId excludes own players

## Backend Integration Tests

### API Tests (MockMvc / WebTestClient)

#### Tournament API
- [ ] `POST /api/tournaments` → 201, returns tournament with ID
- [ ] `GET /api/tournaments/{id}` → 200, returns tournament state
- [ ] `GET /api/tournaments/{id}/bracket` → 200, returns bracket structure

#### Club API
- [ ] `GET /api/clubs` → 200, returns list of 32 clubs
- [ ] `GET /api/clubs/{id}` → 200, returns club detail
- [ ] `GET /api/clubs/{id}` with invalid ID → 404
- [ ] `PUT /api/clubs/{id}/formation` → 200, updates formation
- [ ] `PUT /api/clubs/{id}/formation` with invalid formation → 400

#### Player API
- [ ] `GET /api/players/{id}` → 200, full player detail
- [ ] `GET /api/players?position=ST&minRating=70` → filtered results
- [ ] `PUT /api/players/{id}/list` → 200, player status becomes TRANSFER_LISTED
- [ ] `DELETE /api/players/{id}/list` → 200, player status becomes AVAILABLE

#### Squad API
- [ ] `GET /api/clubs/{id}/starting-xi` → 200, returns 11 players
- [ ] `PUT /api/clubs/{id}/starting-xi` with valid lineup → 200
- [ ] `PUT /api/clubs/{id}/starting-xi` with invalid lineup → 400 with clear error

#### Match API
- [ ] `POST /api/matches/{id}/simulate` → 200, triggers simulation
- [ ] `GET /api/matches/{id}` → 200, returns result + events
- [ ] `GET /api/matches/{id}/live` → SSE stream, receives events over time
- [ ] `GET /api/matches?round=R32&tournamentId=1` → returns round matches

#### Transfer API
- [ ] `GET /api/transfers/market` → 200, returns listed players
- [ ] `POST /api/transfers` with valid purchase → 201, transfer recorded
- [ ] `POST /api/transfers` with insufficient funds → 400, `INSUFFICIENT_FUNDS`
- [ ] `POST /api/transfers` with window closed → 400, `TRANSFER_WINDOW_CLOSED`
- [ ] `GET /api/transfers/history?clubId=1` → 200, returns transfer history

### Database Tests (Testcontainers)
- [ ] Flyway migrations apply cleanly on fresh database
- [ ] All repository custom queries return expected results
- [ ] Cascade behaviour: deleting tournament cleans up related data
- [ ] Concurrent purchase attempts: only one succeeds (optimistic locking)

## Frontend Unit Tests

### Components

#### TournamentBracket
- [ ] Renders correct number of rounds (5: R32, R16, QF, SF, F)
- [ ] Highlights user's team matches
- [ ] Shows scores for completed matches
- [ ] Shows "TBD" for unplayed matches

#### PlayerCard
- [ ] Displays name, position, overall rating
- [ ] Stat bars render at correct widths
- [ ] Status badge shows correct colour/text

#### Scoreboard
- [ ] Updates score when props change
- [ ] Displays both team names

#### MatchClock
- [ ] Increments from 0 to current event minute
- [ ] Shows "HT" at half-time
- [ ] Shows "FT" at full-time
- [ ] Shows "ET" during extra time

#### EventFeed
- [ ] Renders events in reverse chronological order
- [ ] Goal events have gold styling
- [ ] Card events have yellow/red styling
- [ ] Auto-scrolls to top on new event

#### FilterBar
- [ ] Position dropdown filters players
- [ ] Price slider updates range
- [ ] Rating slider updates minimum
- [ ] Reset button clears all filters

### Hooks

#### useMatchStream
- [ ] Connects to EventSource with correct URL
- [ ] Parses incoming events correctly
- [ ] Updates events state array on each event
- [ ] Sets status to 'finished' on match-end event
- [ ] Cleans up EventSource on unmount
- [ ] Handles connection errors gracefully

### Utilities
- [ ] Currency formatter: `5000000` → `£5.0M`
- [ ] Rating colour: <60 red, 60-74 yellow, 75-84 green, 85+ gold
- [ ] Formation slot positions: returns correct {x, y} for each position in each formation

## E2E Tests (Playwright)

### Full Tournament Flow
- [ ] Start new tournament → select team → land on home page
- [ ] Navigate to Squad → set starting XI → save
- [ ] Navigate Home → click "Play Match"
- [ ] Match screen: events stream in, score updates, clock progresses
- [ ] Post-match: result shown, "Continue" button appears
- [ ] Click Continue → bracket updates, next match shown
- [ ] Play 5 matches → win tournament → champion screen

### Transfer Flow
- [ ] Navigate to Transfers → browse market
- [ ] Apply filters → results update
- [ ] Buy a player → budget decreases, player appears in squad
- [ ] List a player → appears on market
- [ ] Unlist a player → disappears from market

### Error Handling
- [ ] Try to play match without starting XI → error message shown
- [ ] Try to buy player without funds → error toast
- [ ] Try to buy when window closed → error toast
- [ ] Try to add injured player to XI → error shown

## Performance Tests

- [ ] Tournament seeding (800 players) completes in < 5 seconds
- [ ] Match simulation (engine) completes in < 100ms
- [ ] Player search with filters responds in < 200ms
- [ ] SSE stream delivers all events within 60–65 seconds
- [ ] Frontend renders 32-team bracket without jank (60fps)
- [ ] Page load time < 2 seconds on initial load

## Test Data Strategy

### Backend
- Use `@DataJpaTest` with H2 for repository unit tests (fast)
- Use Testcontainers (PostgreSQL) for integration tests (real DB)
- `TestFixtures.java` utility class with factory methods:
  ```java
  TestFixtures.createClub("Test FC", 50_000_000)
  TestFixtures.createPlayer("John", "Smith", Position.ST, 80)
  TestFixtures.createTournament()
  ```

### Frontend
- MSW (Mock Service Worker) for API mocking in component tests
- Fixture files: `fixtures/club.json`, `fixtures/player.json`, `fixtures/match-events.json`
- Playwright uses a seeded test tournament (API call in `beforeAll`)

## CI Pipeline (future)

```yaml
test:
  backend:
    - ./gradlew test (unit)
    - ./gradlew integrationTest (Testcontainers)
  frontend:
    - npm run test (Vitest)
    - npm run test:e2e (Playwright against docker compose)
  quality:
    - ./gradlew spotbugsMain
    - npm run lint
    - npm run type-check
```

## Verification Criteria

Testing phase is complete when:
- [ ] All unit tests pass
- [ ] All integration tests pass
- [ ] All E2E tests pass
- [ ] Backend coverage > 80% on services + engine
- [ ] No critical bugs in full tournament playthrough
- [ ] Match engine produces reasonable results over 1000 simulations
- [ ] SSE streaming works reliably without dropped events
