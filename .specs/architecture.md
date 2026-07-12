# Architecture — EU Cup: Lightweight Football Manager

## 1. System Overview

```
┌──────────────────────────────────────────────────────────┐
│                      Browser                              │
│  React + TypeScript + Vite                               │
│  [Home] [Squad] [Match] [Transfers]                      │
└────────────────────┬──────────────────┬──────────────────┘
                     │ REST (JSON)      │ SSE (match events)
                     ▼                  ▼
┌──────────────────────────────────────────────────────────┐
│                 Spring Boot (Java 21)                     │
│  ┌────────────┐ ┌────────────┐ ┌──────────────────────┐ │
│  │ Controllers│ │ SSE Emitter│ │    Match Engine       │ │
│  └─────┬──────┘ └─────┬──────┘ └──────────┬───────────┘ │
│        │               │                   │             │
│  ┌─────▼───────────────▼───────────────────▼───────────┐ │
│  │              Service Layer                           │ │
│  │  TournamentService, MatchService, TransferService,  │ │
│  │  ClubService, PlayerService, SquadService           │ │
│  └─────────────────────┬──────────────────────────────┘ │
│                         │                                │
│  ┌─────────────────────▼──────────────────────────────┐ │
│  │            Repository Layer (Spring Data JPA)       │ │
│  └─────────────────────┬──────────────────────────────┘ │
└────────────────────────┼─────────────────────────────────┘
                         │ JDBC
                         ▼
┌──────────────────────────────────────────────────────────┐
│                  PostgreSQL 16                            │
└──────────────────────────────────────────────────────────┘
```

### Tech Stack

| Layer | Technology |
|-------|-----------|
| Frontend | React 18, TypeScript, Vite, TailwindCSS |
| Backend | Spring Boot 3.x, Java 21, Gradle (Kotlin DSL) |
| Database | PostgreSQL 16 |
| ORM | Spring Data JPA / Hibernate |
| Live streaming | Server-Sent Events (SseEmitter) |
| Infra | Docker Compose |
| API format | JSON (REST) |

## 2. Backend Architecture

### Package Structure

```
src/main/java/com/eucup/
├── EuCupApplication.java
├── config/
│   ├── CorsConfig.java
│   └── SseConfig.java
├── controller/
│   ├── TournamentController.java
│   ├── MatchController.java
│   ├── ClubController.java
│   ├── PlayerController.java
│   ├── SquadController.java
│   └── TransferController.java
├── service/
│   ├── TournamentService.java
│   ├── MatchService.java
│   ├── MatchSimulationService.java
│   ├── ClubService.java
│   ├── PlayerService.java
│   ├── SquadService.java
│   ├── TransferService.java
│   └── SeedDataService.java
├── engine/
│   ├── MatchEngine.java
│   ├── EventGenerator.java
│   ├── StatCalculator.java
│   └── PenaltyShootout.java
├── model/
│   ├── Player.java
│   ├── Club.java
│   ├── Match.java
│   ├── MatchEvent.java
│   ├── Tournament.java
│   ├── Transfer.java
│   ├── Squad.java
│   └── enums/
│       ├── Position.java
│       ├── PlayerStatus.java
│       ├── MatchStatus.java
│       ├── TournamentRound.java
│       ├── EventType.java
│       └── Formation.java
├── repository/
│   ├── PlayerRepository.java
│   ├── ClubRepository.java
│   ├── MatchRepository.java
│   ├── MatchEventRepository.java
│   ├── TournamentRepository.java
│   └── TransferRepository.java
├── dto/
│   ├── PlayerDto.java
│   ├── ClubDto.java
│   ├── MatchDto.java
│   ├── MatchEventDto.java
│   ├── BracketDto.java
│   ├── SquadDto.java
│   ├── TransferDto.java
│   └── TransferRequestDto.java
└── seed/
    ├── TeamGenerator.java
    ├── PlayerGenerator.java
    └── data/
        └── team-names.json
```

### Layer Responsibilities

| Layer | Responsibility |
|-------|---------------|
| Controller | HTTP handling, request validation, response mapping |
| Service | Business logic, orchestration, transaction boundaries |
| Engine | Match simulation — stateless, takes two squads, produces events |
| Repository | Data access via Spring Data JPA |
| Model | JPA entities, enums |
| DTO | API request/response objects (decoupled from entities) |
| Seed | Tournament/team/player generation at startup |

### Match Engine Design

```java
public class MatchEngine {
    
    /**
     * Simulates a full match and returns ordered list of events.
     * Stateless — can be called for user matches (streamed) or AI matches (instant).
     */
    public List<MatchEvent> simulate(Squad home, Squad away) {
        // 1. Calculate team strengths
        // 2. Loop through 90 minutes (+ extra time if needed)
        // 3. Each minute: roll for event based on probabilities
        // 4. If draw at 90': simulate extra time (91-120)
        // 5. If still draw: penalty shootout
        // Return ordered event list
    }
}
```

**Event generation per minute:**
- Base event chance: ~30% per minute (yields 25–30 events per match)
- Event type weighted by team stats differential
- Goal probability: `(attackStrength - defenceStrength) / scalingFactor + baseChance`
- Each event references the acting player (selected by position relevance + stats)

### SSE Streaming Approach

```java
@GetMapping("/api/matches/{id}/live")
public SseEmitter streamMatch(@PathVariable Long id) {
    SseEmitter emitter = new SseEmitter(120_000L); // 2 min timeout
    
    // Run simulation in async thread
    executor.execute(() -> {
        List<MatchEvent> events = matchEngine.simulate(home, away);
        
        for (MatchEvent event : events) {
            long delayMs = (event.getMinute() * 60_000L) / 90; // map 90' to 60s
            Thread.sleep(delayMs - elapsed);
            emitter.send(SseEmitter.event()
                .name("match-event")
                .data(toDto(event)));
        }
        
        emitter.complete();
    });
    
    return emitter;
}
```

## 3. API Design

### Tournament

| Method | Path | Description |
|--------|------|-------------|
| POST | `/api/tournaments` | Start new tournament (seeds 32 teams, generates bracket) |
| GET | `/api/tournaments/{id}` | Get tournament state (current round, bracket) |
| GET | `/api/tournaments/{id}/bracket` | Get full bracket with results |

### Club

| Method | Path | Description |
|--------|------|-------------|
| GET | `/api/clubs` | List all 32 clubs (summary) |
| GET | `/api/clubs/{id}` | Club detail (budget, formation, rating) |
| PUT | `/api/clubs/{id}/formation` | Update formation |
| GET | `/api/clubs/{id}/squad` | Get club's full squad |

### Player

| Method | Path | Description |
|--------|------|-------------|
| GET | `/api/players/{id}` | Player full detail |
| GET | `/api/players?clubId=&position=&minRating=&maxPrice=&status=TRANSFER_LISTED` | Search/filter players |

### Squad

| Method | Path | Description |
|--------|------|-------------|
| GET | `/api/clubs/{id}/starting-xi` | Get current starting XI |
| PUT | `/api/clubs/{id}/starting-xi` | Set starting XI (array of {playerId, position}) |

### Match

| Method | Path | Description |
|--------|------|-------------|
| POST | `/api/matches/{id}/simulate` | Trigger match simulation (AI matches resolved instantly) |
| GET | `/api/matches/{id}/live` | **SSE** — stream events for user's match in real-time |
| GET | `/api/matches/{id}` | Get match result + all events (post-match) |
| GET | `/api/matches?round=R16&tournamentId=` | List matches in a round |

### Transfer

| Method | Path | Description |
|--------|------|-------------|
| GET | `/api/transfers/market` | All transfer-listed players (with filters) |
| POST | `/api/transfers` | Buy a player `{playerId, buyerClubId}` |
| PUT | `/api/players/{id}/list` | List player for sale `{askingPrice}` |
| DELETE | `/api/players/{id}/list` | Unlist player from market |
| GET | `/api/transfers/history?clubId=` | Transfer history |

### Error Handling

```json
{
  "error": "INSUFFICIENT_FUNDS",
  "message": "Budget £2.5M is less than asking price £5M",
  "status": 400
}
```

Standard error codes: `INSUFFICIENT_FUNDS`, `PLAYER_NOT_LISTED`, `TRANSFER_WINDOW_CLOSED`, `INVALID_SQUAD`, `MATCH_NOT_FOUND`, `PLAYER_UNAVAILABLE`.

## 4. Database Schema

### Tables

```sql
CREATE TABLE clubs (
    id BIGSERIAL PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    short_name VARCHAR(3) NOT NULL,
    badge VARCHAR(10),
    budget DECIMAL(12, 2) NOT NULL DEFAULT 0,
    formation VARCHAR(10) NOT NULL DEFAULT '4-3-3',
    reputation INT NOT NULL CHECK (reputation BETWEEN 1 AND 5),
    is_user_managed BOOLEAN NOT NULL DEFAULT FALSE,
    tournament_id BIGINT REFERENCES tournaments(id)
);

CREATE TABLE players (
    id BIGSERIAL PRIMARY KEY,
    first_name VARCHAR(50) NOT NULL,
    last_name VARCHAR(50) NOT NULL,
    age INT NOT NULL CHECK (age BETWEEN 16 AND 40),
    nationality VARCHAR(50),
    position VARCHAR(3) NOT NULL,
    overall_rating INT NOT NULL CHECK (overall_rating BETWEEN 1 AND 99),
    pace INT NOT NULL CHECK (pace BETWEEN 1 AND 99),
    shooting INT NOT NULL CHECK (shooting BETWEEN 1 AND 99),
    passing INT NOT NULL CHECK (passing BETWEEN 1 AND 99),
    dribbling INT NOT NULL CHECK (dribbling BETWEEN 1 AND 99),
    defending INT NOT NULL CHECK (defending BETWEEN 1 AND 99),
    physical INT NOT NULL CHECK (physical BETWEEN 1 AND 99),
    market_value DECIMAL(12, 2) NOT NULL,
    weekly_salary DECIMAL(10, 2),
    status VARCHAR(20) NOT NULL DEFAULT 'AVAILABLE',
    club_id BIGINT NOT NULL REFERENCES clubs(id),
    is_starting BOOLEAN NOT NULL DEFAULT FALSE,
    starting_position VARCHAR(3)
);

CREATE TABLE tournaments (
    id BIGSERIAL PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    current_round VARCHAR(10) NOT NULL DEFAULT 'R32',
    status VARCHAR(20) NOT NULL DEFAULT 'IN_PROGRESS',
    winner_id BIGINT REFERENCES clubs(id),
    created_at TIMESTAMP NOT NULL DEFAULT NOW()
);

CREATE TABLE matches (
    id BIGSERIAL PRIMARY KEY,
    tournament_id BIGINT NOT NULL REFERENCES tournaments(id),
    home_club_id BIGINT NOT NULL REFERENCES clubs(id),
    away_club_id BIGINT NOT NULL REFERENCES clubs(id),
    home_score INT DEFAULT 0,
    away_score INT DEFAULT 0,
    round VARCHAR(10) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'SCHEDULED',
    has_extra_time BOOLEAN DEFAULT FALSE,
    has_penalties BOOLEAN DEFAULT FALSE
);

CREATE TABLE match_events (
    id BIGSERIAL PRIMARY KEY,
    match_id BIGINT NOT NULL REFERENCES matches(id),
    minute INT NOT NULL,
    event_type VARCHAR(20) NOT NULL,
    player_id BIGINT REFERENCES players(id),
    assist_player_id BIGINT REFERENCES players(id),
    description VARCHAR(255) NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT NOW()
);

CREATE TABLE transfers (
    id BIGSERIAL PRIMARY KEY,
    player_id BIGINT NOT NULL REFERENCES players(id),
    from_club_id BIGINT NOT NULL REFERENCES clubs(id),
    to_club_id BIGINT NOT NULL REFERENCES clubs(id),
    fee DECIMAL(12, 2) NOT NULL,
    round VARCHAR(10) NOT NULL,
    tournament_id BIGINT NOT NULL REFERENCES tournaments(id),
    created_at TIMESTAMP NOT NULL DEFAULT NOW()
);
```

### Indexes

```sql
CREATE INDEX idx_players_club_id ON players(club_id);
CREATE INDEX idx_players_position ON players(position);
CREATE INDEX idx_players_status ON players(status);
CREATE INDEX idx_players_overall_rating ON players(overall_rating);
CREATE INDEX idx_matches_tournament_round ON matches(tournament_id, round);
CREATE INDEX idx_match_events_match_id ON match_events(match_id);
CREATE INDEX idx_transfers_tournament ON transfers(tournament_id);
```

### Seed Data Strategy

On `POST /api/tournaments`:
1. Generate 32 clubs from `team-names.json` (pre-authored fictional names)
2. For each club, generate 25 players using `PlayerGenerator`:
   - Determine team tier (elite/strong/mid/underdog)
   - Generate stats per position template + team tier modifier + randomness
   - Calculate overall rating as weighted average by position
   - Calculate market value from formula
3. Randomly seed tournament bracket (no seeding by strength — it's a draw)
4. Create all R32 match fixtures

## 5. Frontend Architecture

### Component Hierarchy

```
App
├── Layout
│   ├── NavBar (Home | Squad | Transfers)
│   └── PageContent
├── Pages
│   ├── HomePage
│   │   ├── TournamentBracket
│   │   ├── NextMatchCard
│   │   ├── SquadSummary
│   │   └── BudgetDisplay
│   ├── SquadPage
│   │   ├── PitchView
│   │   │   └── PlayerSlot (×11)
│   │   ├── FormationSelector
│   │   ├── PlayerList (sortable table)
│   │   └── PlayerDetailPanel
│   ├── MatchPage
│   │   ├── Scoreboard
│   │   ├── MatchClock
│   │   ├── EventFeed
│   │   ├── LiveStats
│   │   ├── TeamLineups
│   │   └── PostMatchOverlay
│   └── TransferPage
│       ├── MarketTab
│       │   ├── FilterBar
│       │   ├── PlayerGrid
│       │   └── BuyConfirmModal
│       ├── MySquadTab
│       │   └── ListForSaleRow
│       └── HistoryTab
└── Shared
    ├── PlayerCard
    ├── StatBar
    ├── Badge
    └── LoadingSpinner
```

### State Management

React Context + hooks (no external library for v1):

```typescript
// contexts/GameContext.tsx
interface GameState {
  tournamentId: number;
  userClubId: number;
  currentRound: TournamentRound;
  budget: number;
}

// contexts/MatchContext.tsx  
interface MatchState {
  matchId: number | null;
  status: 'idle' | 'live' | 'finished';
  events: MatchEvent[];
  score: { home: number; away: number };
  clock: number; // current minute
}
```

### SSE Client Pattern

```typescript
// hooks/useMatchStream.ts
function useMatchStream(matchId: number) {
  const [events, setEvents] = useState<MatchEvent[]>([]);
  const [status, setStatus] = useState<'connecting' | 'live' | 'finished'>('connecting');

  useEffect(() => {
    const source = new EventSource(`/api/matches/${matchId}/live`);
    
    source.addEventListener('match-event', (e) => {
      const event = JSON.parse(e.data);
      setEvents(prev => [...prev, event]);
    });

    source.addEventListener('match-end', () => {
      setStatus('finished');
      source.close();
    });

    return () => source.close();
  }, [matchId]);

  return { events, status };
}
```

### Styling

TailwindCSS for utility-first styling:
- Pitch view: CSS Grid or absolute positioning
- Player cards: flex layout with stat bars
- Bracket: CSS Grid with connector lines
- Match events: scrollable list with transition animations
- Responsive: desktop-first, but functional on tablet

## 6. Infrastructure

### Docker Compose

```yaml
version: '3.8'

services:
  db:
    image: postgres:16-alpine
    environment:
      POSTGRES_DB: eucup
      POSTGRES_USER: eucup
      POSTGRES_PASSWORD: eucup_dev
    ports:
      - "5432:5432"
    volumes:
      - pgdata:/var/lib/postgresql/data
    healthcheck:
      test: ["CMD-SHELL", "pg_isready -U eucup"]
      interval: 5s
      timeout: 5s
      retries: 5

  backend:
    build:
      context: ./backend
      dockerfile: Dockerfile
    ports:
      - "8080:8080"
    environment:
      SPRING_DATASOURCE_URL: jdbc:postgresql://db:5432/eucup
      SPRING_DATASOURCE_USERNAME: eucup
      SPRING_DATASOURCE_PASSWORD: eucup_dev
    depends_on:
      db:
        condition: service_healthy

  frontend:
    build:
      context: ./frontend
      dockerfile: Dockerfile
    ports:
      - "3000:3000"
    environment:
      VITE_API_URL: http://localhost:8080
    depends_on:
      - backend

volumes:
  pgdata:
```

### Backend Dockerfile

```dockerfile
FROM eclipse-temurin:21-jdk-alpine AS build
WORKDIR /app
COPY . .
RUN ./gradlew bootJar --no-daemon

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
COPY --from=build /app/build/libs/*.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
```

### Frontend Dockerfile

```dockerfile
FROM node:20-alpine AS build
WORKDIR /app
COPY package*.json ./
RUN npm ci
COPY . .
RUN npm run build

FROM nginx:alpine
COPY --from=build /app/dist /usr/share/nginx/html
COPY nginx.conf /etc/nginx/conf.d/default.conf
EXPOSE 3000
```

### Project Directory Structure

```
Player-Transfer-System-OOP/
├── .specs/
│   ├── discovery.md
│   ├── architecture.md
│   ├── implementation.md
│   ├── testing.md
│   └── prompts/
│       ├── discovery.md
│       └── architecture.md
├── backend/
│   ├── build.gradle.kts
│   ├── settings.gradle.kts
│   ├── Dockerfile
│   ├── src/
│   │   ├── main/
│   │   │   ├── java/com/eucup/...
│   │   │   └── resources/
│   │   │       ├── application.yml
│   │   │       ├── application-dev.yml
│   │   │       └── db/migration/ (Flyway)
│   │   └── test/
│   │       └── java/com/eucup/...
│   └── gradle/
├── frontend/
│   ├── package.json
│   ├── tsconfig.json
│   ├── vite.config.ts
│   ├── tailwind.config.js
│   ├── Dockerfile
│   ├── nginx.conf
│   ├── index.html
│   └── src/
│       ├── App.tsx
│       ├── main.tsx
│       ├── pages/
│       ├── components/
│       ├── hooks/
│       ├── contexts/
│       ├── types/
│       └── api/
├── docker-compose.yml
├── src/ (legacy — to be removed)
└── README.md
```

### Development Workflow

```bash
# Start everything
docker compose up -d

# Backend only (with hot reload via Spring DevTools)
cd backend && ./gradlew bootRun

# Frontend only (Vite dev server with HMR)
cd frontend && npm run dev

# Database only (for local dev without Docker for app)
docker compose up db -d
```

## 7. Data Flow

### Start New Tournament
```
User clicks "New Tournament"
→ POST /api/tournaments
→ TournamentService.createTournament()
  → SeedDataService.generateClubs(32)
  → SeedDataService.generatePlayers(25 per club)
  → TournamentService.generateBracket() (random draw)
  → TournamentService.createR32Matches()
→ Return tournament with bracket
→ Frontend renders Home with bracket + next match
```

### Play Match (User's Match)
```
User clicks "Play Match"
→ PUT /api/clubs/{id}/starting-xi (save lineup)
→ POST /api/matches/{id}/simulate (triggers sim)
→ Frontend opens EventSource: GET /api/matches/{id}/live
→ Backend:
  → MatchEngine.simulate(homeSquad, awaySquad)
  → Loop through events, emit via SseEmitter with timing delays
  → Save match result + events to DB
  → Simulate all other matches in the round (instant)
  → If all round matches complete: advance tournament round
→ Frontend:
  → Receives events one by one
  → Updates clock, score, event feed, stats in real-time
  → On "match-end" event: show post-match overlay
```

### Buy a Player
```
User clicks "Buy for £5M"
→ POST /api/transfers {playerId: 42, buyerClubId: 7}
→ TransferService.purchase(playerId, buyerClubId)
  → Validate: player is TRANSFER_LISTED
  → Validate: buyer budget >= market value
  → Validate: transfer window is open (between rounds)
  → Deduct fee from buyer budget
  → Add fee to seller budget
  → Update player.clubId to buyer
  → Update player.status to AVAILABLE
  → Create Transfer record
→ Return updated player + club budgets
→ Frontend updates market list + budget display
```

### Advance Round
```
After user's match completes:
→ Backend auto-sims remaining matches in round
→ TournamentService.advanceRound()
  → Determine winners
  → Create next round match fixtures (winners paired)
  → Open transfer window
  → Update tournament.currentRound
→ Frontend:
  → Show updated bracket with results
  → Enable transfer market
  → Show next match card with new opponent
```
