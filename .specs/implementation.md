# Implementation — EU Cup: Lightweight Football Manager

## Phase 0: Project Scaffolding

### Task 0.1: Initialize backend (Spring Boot + Gradle)
- [ ] Create `backend/` directory with `build.gradle.kts`
- [ ] Dependencies: Spring Boot 3.x, Spring Web, Spring Data JPA, PostgreSQL driver, Flyway, Lombok
- [ ] Java 21, `com.eucup` base package
- [ ] `application.yml` with datasource config (env vars for Docker)
- [ ] `application-dev.yml` for local development
- [ ] Verify: `./gradlew build` compiles

**Acceptance criteria:** Empty Spring Boot app starts and connects to Postgres.

### Task 0.2: Initialize frontend (React + TypeScript + Vite)
- [ ] Create `frontend/` with `npm create vite@latest` (React + TypeScript template)
- [ ] Install: TailwindCSS, React Router, clsx
- [ ] Set up Tailwind config + base styles
- [ ] Create basic `App.tsx` with router and placeholder pages (Home, Squad, Transfers)
- [ ] Verify: `npm run dev` serves at localhost:3000

**Acceptance criteria:** Frontend loads with nav bar and three placeholder pages.

### Task 0.3: Docker Compose setup
- [ ] Create `docker-compose.yml` (postgres, backend, frontend)
- [ ] Backend `Dockerfile` (multi-stage: build + run)
- [ ] Frontend `Dockerfile` (multi-stage: build + nginx)
- [ ] Frontend `nginx.conf` (serve SPA, proxy `/api` to backend)
- [ ] Verify: `docker compose up` starts all three services

**Acceptance criteria:** Full stack runs with one command. Frontend reachable at :3000, API at :8080.

### Task 0.4: Database migrations
- [ ] Add Flyway dependency to backend
- [ ] Create `V1__initial_schema.sql` with all tables from architecture spec
- [ ] Create `V2__indexes.sql` with performance indexes
- [ ] Verify: `docker compose up` applies migrations automatically

**Acceptance criteria:** All tables exist in Postgres after startup.

### Task 0.5: CORS configuration
- [ ] Create `CorsConfig.java` allowing localhost:3000 → localhost:8080
- [ ] Verify: Frontend can call backend without CORS errors

**Acceptance criteria:** `fetch('/api/health')` from frontend returns 200.

---

## Phase 1: Domain Layer + Seed Data

### Task 1.1: JPA Entities
- [ ] `Club.java` — all fields, `@Entity`, `@Table`
- [ ] `Player.java` — all fields, stats, FK to Club
- [ ] `Tournament.java` — state tracking
- [ ] `Match.java` — home/away clubs, score, round, status
- [ ] `MatchEvent.java` — FK to match, event type, minute, player
- [ ] `Transfer.java` — FK to player, from/to clubs, fee
- [ ] Enums: `Position`, `PlayerStatus`, `MatchStatus`, `TournamentRound`, `EventType`, `Formation`

**Acceptance criteria:** All entities map correctly to DB schema. App starts without Hibernate errors.

### Task 1.2: Repositories
- [ ] `ClubRepository` — findByTournamentId, findByIsUserManaged
- [ ] `PlayerRepository` — findByClubId, findByStatus, findByPositionAndStatusAndClubIdNot, search with filters
- [ ] `MatchRepository` — findByTournamentIdAndRound, findByStatus
- [ ] `MatchEventRepository` — findByMatchIdOrderByMinute
- [ ] `TournamentRepository` — findByStatus
- [ ] `TransferRepository` — findByTournamentId, findByToClubIdOrFromClubId

**Acceptance criteria:** Repository methods return expected results against test data.

### Task 1.3: Player generator
- [ ] `PlayerGenerator.java` — generates a player given position + team tier
- [ ] Stat templates per position (high/medium/low ranges from discovery spec)
- [ ] Randomness within tier bounds
- [ ] Star player logic: 1–3 per team, boosted stats
- [ ] Overall rating calculation: weighted average by position
- [ ] Market value formula: `overallRating * 100_000 * ageFactor`
- [ ] Name generation: lists of first/last names (European-flavoured, ~200 each)

**Acceptance criteria:** Generated players have position-appropriate stats. No defender with 90 shooting (unless star). Distribution matches tier expectations.

### Task 1.4: Team generator
- [ ] `TeamGenerator.java` — generates a club with 25 players
- [ ] Squad composition: 2 GK, 4 CB, 2 LB, 2 RB, 2 CDM, 3 CM, 2 CAM, 2 LW, 2 RW, 4 ST
- [ ] Team tier assignment (4 elite, 8 strong, 12 mid, 8 underdog)
- [ ] Budget assignment by tier (elite: £80–120M, strong: £50–80M, mid: £30–50M, underdog: £15–30M)
- [ ] `team-names.json` — 32 fictional club names with short names and badge emojis

**Acceptance criteria:** Generates 32 distinct teams with correct squad sizes and tier-appropriate quality.

### Task 1.5: Tournament seeding service
- [ ] `SeedDataService.java` — orchestrates full tournament creation
- [ ] Generate 32 clubs + players
- [ ] Random bracket draw (shuffle + pair)
- [ ] Create 16 R32 match fixtures
- [ ] Set one club as user-managed (user's choice or default)
- [ ] Endpoint: `POST /api/tournaments` triggers seeding

**Acceptance criteria:** Calling the endpoint creates a full tournament with 32 teams, ~800 players, and 16 scheduled matches.

---

## Phase 2: Core Backend Services

### Task 2.1: Club service
- [ ] `ClubService.java`
- [ ] `getClub(id)` — returns ClubDto with player count, avg rating
- [ ] `getAllClubs(tournamentId)` — summary list
- [ ] `updateFormation(clubId, formation)` — validates formation string
- [ ] Controller: `ClubController.java` with GET/PUT endpoints

**Acceptance criteria:** API returns club data. Formation updates persist.

### Task 2.2: Player service
- [ ] `PlayerService.java`
- [ ] `getPlayer(id)` — full detail
- [ ] `searchPlayers(filters)` — position, minRating, maxPrice, status, excludeClubId
- [ ] `listForSale(playerId, askingPrice)` — sets TRANSFER_LISTED + market value
- [ ] `unlist(playerId)` — sets back to AVAILABLE
- [ ] Controller: `PlayerController.java`

**Acceptance criteria:** Search filters work correctly. List/unlist updates status.

### Task 2.3: Squad service
- [ ] `SquadService.java`
- [ ] `getStartingXI(clubId)` — returns 11 players with positions
- [ ] `setStartingXI(clubId, List<{playerId, position}>)` — validates:
  - Exactly 11 players
  - All belong to club
  - No injured/suspended players
  - Positions match formation
- [ ] Auto-select for AI clubs: pick best rated player per position
- [ ] Controller: `SquadController.java`

**Acceptance criteria:** Setting invalid lineups returns clear errors. Valid lineups persist.

### Task 2.4: Transfer service
- [ ] `TransferService.java`
- [ ] `purchase(playerId, buyerClubId)` — validates funds, status, window open
- [ ] Transactional: deduct from buyer, add to seller, move player, create record
- [ ] `getMarket(tournamentId, filters)` — all TRANSFER_LISTED players
- [ ] `getHistory(clubId)` — completed transfers
- [ ] `isWindowOpen(tournamentId)` — true between rounds, false during matches
- [ ] Controller: `TransferController.java`

**Acceptance criteria:** Purchase deducts/adds funds atomically. Cannot buy unlisted player. Cannot buy when window closed.

### Task 2.5: Tournament service
- [ ] `TournamentService.java`
- [ ] `getTournament(id)` — current state
- [ ] `getBracket(tournamentId)` — all matches organized by round with results
- [ ] `advanceRound(tournamentId)` — after all matches in round complete:
  - Determine winners
  - Create next round fixtures (pair winners)
  - Open transfer window
  - Clear injuries/suspensions
  - Update currentRound
- [ ] `isRoundComplete(tournamentId)` — all matches in current round COMPLETED

**Acceptance criteria:** Bracket correctly shows winners advancing. Cannot advance with incomplete matches.

---

## Phase 3: Match Engine

### Task 3.1: Match engine core
- [ ] `MatchEngine.java` — takes two Squad objects, returns `List<MatchEvent>`
- [ ] Team strength calculation:
  - Average overall of starting XI
  - +2 home bonus
  - Formation fit bonus (player in natural position +1, out of position -3)
- [ ] Event loop: iterate minutes 1–90
- [ ] Per-minute event probability: ~30% base chance
- [ ] Event type selection: weighted random based on stat differentials

**Acceptance criteria:** Simulating two teams produces 20–35 events. Stronger team wins more often but not always.

### Task 3.2: Event generation logic
- [ ] `EventGenerator.java`
- [ ] Goal: `attackPower / (attackPower + defencePower) * scalingFactor`
  - Scorer selection: weighted by shooting + position (ST > CAM > CM > others)
  - Assist: weighted by passing + position
- [ ] Shot saved: GK defending vs shooter shooting
- [ ] Shot missed: inverse of shooting stat
- [ ] Foul: physical stats, slight randomness
- [ ] Yellow card: 30% chance on foul, escalates with repeated fouls
- [ ] Red card: 5% on yellow (second yellow) or 1% straight red on bad foul
- [ ] Injury: 2% chance per high-physical event, random player

**Acceptance criteria:** Event distribution feels realistic. ~2–4 goals per match on average. Cards are rare but happen.

### Task 3.3: Extra time + penalties
- [ ] If scores level at 90': generate events for 91–120 (reduced frequency)
- [ ] If still level: `PenaltyShootout.java`
  - 5 rounds, then sudden death
  - Each penalty: shooter.shooting vs GK.defending (probability calc)
  - Generate PENALTY events with descriptions
- [ ] Final result always has a winner

**Acceptance criteria:** Drawn matches resolve. Penalty results are unpredictable but stat-influenced.

### Task 3.4: Match service + SSE endpoint
- [ ] `MatchService.java`
- [ ] `simulateUserMatch(matchId)`:
  - Load both squads
  - Run MatchEngine
  - Save events to DB
  - Return event list for streaming
- [ ] `simulateAiMatch(matchId)`:
  - Auto-select XI for both sides
  - Run engine, save result immediately (no streaming)
- [ ] `simulateRemainingMatches(tournamentId, round)` — batch sim all non-user matches
- [ ] SSE endpoint: `GET /api/matches/{id}/live`
  - Async thread emits events with timing (60 real seconds total)
  - Map game minute to real-time delay
  - Send `match-end` event on completion
- [ ] Controller: `MatchController.java`

**Acceptance criteria:** User match streams over ~60s. AI matches resolve instantly. All results persisted.

### Task 3.5: Match descriptions
- [ ] Flavour text templates for each event type:
  - Goal: "⚽ {minute}' — {player} ({club}) scores! {homeScore}-{awayScore}"
  - Save: "🧤 {minute}' — Great save by {goalkeeper}! {shooter}'s effort denied"
  - Yellow: "🟨 {minute}' — {player} ({club}) is booked for a reckless challenge"
  - Red: "🟥 {minute}' — {player} ({club}) is sent off!"
  - Injury: "🤕 {minute}' — {player} goes down injured, will miss the next round"
  - Sub: "🔄 {minute}' — {playerOn} replaces {playerOff}"
- [ ] Multiple templates per event type (randomly selected for variety)

**Acceptance criteria:** Event descriptions are varied and readable. No template shows raw placeholders.

---

## Phase 4: Frontend — Core Pages

### Task 4.1: App shell + routing
- [ ] React Router setup: `/`, `/squad`, `/transfers`, `/match/:id`
- [ ] `Layout.tsx` with nav bar (Home | Squad | Transfers)
- [ ] Active tab highlighting
- [ ] `GameContext` provider — holds tournamentId, userClubId, currentRound, budget
- [ ] API client module (`api/client.ts`) with base URL from env

**Acceptance criteria:** Navigation works. Context provides game state to all pages.

### Task 4.2: Home page
- [ ] `HomePage.tsx`
- [ ] `TournamentBracket.tsx` — visual bracket (16 → 8 → 4 → 2 → 1)
  - Show team names + scores for completed matches
  - Highlight user's path
  - Current round highlighted
- [ ] `NextMatchCard.tsx` — opponent name, badge, avg rating, "Play Match" button
  - Disabled if starting XI not set
- [ ] `SquadSummary.tsx` — formation, team rating, injury/suspension warnings
- [ ] `BudgetDisplay.tsx` — formatted currency

**Acceptance criteria:** Home page shows bracket, next opponent, squad health. Play Match navigates to match screen.

### Task 4.3: Squad page
- [ ] `SquadPage.tsx`
- [ ] `PitchView.tsx` — SVG/CSS pitch with 11 position slots arranged by formation
  - Shows player name + overall rating in each slot
  - Empty slots shown as "+" icon
- [ ] `FormationSelector.tsx` — dropdown (4-3-3, 4-4-2, 3-5-2, 4-2-3-1, 5-3-2)
  - Changing formation rearranges pitch slots
- [ ] `PlayerList.tsx` — full squad table
  - Columns: name, position, overall, pace, sho, pas, dri, def, phy, value
  - Sortable by clicking headers
  - Click row → highlight, show "Add to XI" if slot available
- [ ] `PlayerDetailPanel.tsx` — slide-out or modal
  - All stats as visual bars (coloured by rating: green/yellow/red)
  - Age, nationality, contract, market value, salary
  - Status badge (available/injured/suspended)
- [ ] Starting XI selection: click player in list → assign to matching position slot
- [ ] Save button → `PUT /api/clubs/{id}/starting-xi`
- [ ] Indicators for injured (🤕) and suspended (🟥) players

**Acceptance criteria:** User can build a valid starting XI. Invalid selections show errors. Saves persist.

### Task 4.4: Match page
- [ ] `MatchPage.tsx` — launches when "Play Match" clicked
- [ ] `Scoreboard.tsx` — "Team A [0] — [0] Team B", updates on goals
- [ ] `MatchClock.tsx` — 0' → 90' (or 120') ticking in sync with events
- [ ] `EventFeed.tsx` — scrollable list, newest at top
  - Each event: icon + minute + description
  - Goal events highlighted (gold background)
  - Cards highlighted (yellow/red)
  - Auto-scrolls to latest
- [ ] `LiveStats.tsx` — possession %, shots, shots on target, fouls, corners, cards
  - Horizontal bars comparing both teams
- [ ] `TeamLineups.tsx` — collapsible panels showing both starting XIs
- [ ] `PostMatchOverlay.tsx` — shown when match-end received
  - Final score, man of the match (highest involvement + goals)
  - "Continue" button → triggers remaining AI matches + advance round
- [ ] `useMatchStream.ts` hook — EventSource connection, event parsing, state updates
- [ ] Clock sync: derive clock from latest event minute, smooth interpolation between events

**Acceptance criteria:** Match plays out over ~60s. Events appear in real-time. Score updates live. Post-match shows result.

### Task 4.5: Transfer page
- [ ] `TransferPage.tsx` — two tabs: Market / My Squad (+ History)
- [ ] `MarketTab.tsx`
  - `FilterBar.tsx`: position dropdown, price range slider, min rating slider
  - `PlayerGrid.tsx`: cards showing player summary + price + "Buy" button
  - Pagination or infinite scroll (if >50 listed players)
  - `BuyConfirmModal.tsx`: "Buy {name} for £{price}?" with budget check
- [ ] `MySquadTab.tsx`
  - List all my players
  - Toggle "List for Sale" with price input
  - Cannot list starting XI players (warning)
- [ ] `HistoryTab.tsx`
  - Table: player, from, to, fee, round
- [ ] Budget display updates immediately after purchase
- [ ] Transfer window status indicator: "Window Open" / "Window Closed — match in progress"

**Acceptance criteria:** Can browse, filter, and buy players. Listing/unlisting works. Budget updates correctly.

---

## Phase 5: Game Flow + Polish

### Task 5.1: New tournament flow
- [ ] Start screen: "New Tournament" button (shown when no active tournament)
- [ ] Team selection: show all 32 clubs with their ratings, pick one
- [ ] After selection: seed tournament, navigate to Home
- [ ] Loading state while seeding (~800 players generated)

**Acceptance criteria:** User can start a fresh tournament and pick any team.

### Task 5.2: Round advancement
- [ ] After user's match: "Simulating other matches..." loading state
- [ ] Backend sims all AI matches in the round
- [ ] Advance to next round
- [ ] Frontend updates bracket with all results
- [ ] If user lost: "Eliminated" screen with option to start new tournament
- [ ] If user won final: "Champion!" celebration screen

**Acceptance criteria:** Full tournament can be played through from R32 to Final (5 matches).

### Task 5.3: AI squad management
- [ ] AI clubs auto-select best XI by position + overall rating
- [ ] AI clubs list 2–4 random non-starting players for sale between rounds
- [ ] AI prices: market value ± 20% random variance

**Acceptance criteria:** AI teams always field valid XIs. Transfer market has 30–60 players available each window.

### Task 5.4: Injuries + suspensions
- [ ] Match engine generates INJURY events → player status set to INJURED
- [ ] Red card → player status set to SUSPENDED
- [ ] Both clear when round advances (1 round recovery)
- [ ] Injured/suspended players blocked from starting XI
- [ ] Squad page shows warnings

**Acceptance criteria:** Injuries and red cards carry consequences for next match. Recovery works.

### Task 5.5: UI polish
- [ ] Loading spinners on all async operations
- [ ] Error toasts for failed operations (insufficient funds, window closed, etc.)
- [ ] Transition animations on page switches
- [ ] Event feed animations (slide in from top)
- [ ] Bracket connector lines (SVG or CSS)
- [ ] Responsive: works on 1024px+ screens
- [ ] Favicon + page title

**Acceptance criteria:** App feels polished. No janky transitions. Errors are communicated clearly.

### Task 5.6: README + cleanup
- [ ] Write `README.md`: project description, screenshots, setup instructions
- [ ] Remove legacy `src/` directory (old socket-based code)
- [ ] Remove legacy JSON files (players.json, clubs.json, agents.json)
- [ ] Add `.gitignore` (node_modules, build, .gradle, pgdata)

**Acceptance criteria:** A new developer can clone the repo and run `docker compose up` to get the full app.

---

## Phase Summary

| Phase | Focus | Tasks | Estimated Effort |
|-------|-------|-------|-----------------|
| 0 | Scaffolding | 5 | Foundation — build/infra setup |
| 1 | Domain + Seed | 5 | Data model, generation, seeding |
| 2 | Backend Services | 5 | CRUD, business logic, API |
| 3 | Match Engine | 5 | Simulation, SSE, event generation |
| 4 | Frontend | 5 | All pages, components, real-time |
| 5 | Game Flow + Polish | 6 | End-to-end flow, AI, UX |

**Total: 31 tasks across 6 phases.**

## Dependency Order

```
Phase 0 (all parallel within phase)
    ↓
Phase 1.1–1.2 (entities + repos)
    ↓
Phase 1.3–1.5 (generators + seeding) ←── depends on entities
    ↓
Phase 2 (services) ←── depends on entities + repos
    ↓
Phase 3 (match engine) ←── depends on services + entities
    ↓
Phase 4.1 (app shell) ←── can start after Phase 2 APIs exist
Phase 4.2–4.5 (pages) ←── depends on corresponding backend endpoints
    ↓
Phase 5 (flow + polish) ←── depends on all prior phases
```

Frontend work (Phase 4) can begin as soon as Phase 2 APIs are available — backend and frontend can progress in parallel from Phase 2 onwards.
