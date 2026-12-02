# ⚽ EU Cup — Lightweight Football Manager

A web-based football management game where you lead one of 32 clubs through a knockout tournament. Manage your squad, buy and sell players on the transfer market, and watch matches simulate in real-time.

![Stack](https://img.shields.io/badge/Spring_Boot-3-green) ![Stack](https://img.shields.io/badge/React-18-blue) ![Stack](https://img.shields.io/badge/PostgreSQL-16-blue) ![Stack](https://img.shields.io/badge/Java-21-orange) ![Stack](https://img.shields.io/badge/TypeScript-5-blue)

## Features

- 🏆 **32-team knockout cup** — World Cup style: Round of 32 → R16 → QF → SF → Final
- ⚽ **Real-time match simulation** — 90 game minutes streamed over 60 real seconds via SSE
- 📊 **800+ players** with position-appropriate stats (pace, shooting, passing, dribbling, defending, physical)
- 💰 **Transfer market** — buy any player from rival clubs between rounds
- 📋 **Squad management** — pick your formation and starting XI on a visual pitch
- 🎯 **Match events** — goals, saves, cards, injuries, penalties, extra time
- 📈 **Tournament stats** — top scorers, assists, cards leaderboards
- 👀 **Spectator mode** — eliminated? Keep watching the tournament unfold
- ⭐ **Team tiers** — 4 elite (★★★★★) to 8 underdogs (★/★★), skill-based outcomes

## Quick Start

```bash
# Start everything (backend + frontend + database)
docker compose up --build

# Open in browser
open http://localhost:3000
```

That's it. Pick a team, play matches, win the cup.

## Kubernetes (kind)

The same app on a local single-node kind cluster, deployed with the Helm chart in
`deploy/helm/eucup/`. Needs Docker, kind, kubectl and Helm (versions in
[`deploy/TOOLS.md`](deploy/TOOLS.md)); the scripts are bash (Git Bash or WSL on Windows).

```bash
scripts/kind-up.sh                         # cluster, images, helm upgrade --install, helm test
scripts/smoke.sh http://localhost:3000     # end to end through nginx, live stream included
scripts/rollout-check.sh http://localhost:3000  # roll the backend mid-match; stream resumes
scripts/chart-check.sh                     # helm lint, kubeconform, values schema
scripts/kind-down.sh                       # delete the cluster
```

`kind-up.sh` passes extra arguments to Helm, e.g. a short match for a quick smoke run:
`scripts/kind-up.sh --set backend.config.matchDuration=15s`. Running it again upgrades the
release. When a script fails it prints and saves a debug dump (pods, events, descriptions,
logs) under `build/kind-debug/`. Compose and kind both use port 3000: run one at a time.

## Development

```bash
# Database only (for local backend/frontend dev)
docker compose up db -d

# Backend (requires Java 21)
cd backend && ./gradlew bootRun

# Frontend (hot reload)
cd frontend && npm install && npm run dev

# Run frontend tests
cd frontend && npm test

# Backend tests: unit + integration (integration needs Docker for Testcontainers)
cd backend && ./gradlew test

# Backend unit tests only (no Docker)
cd backend && ./gradlew unitTest
```

## Stack

| Layer | Technology |
|-------|-----------|
| Backend | Spring Boot 3, Java 21, Gradle |
| Database | PostgreSQL 16, Flyway migrations |
| Frontend | React 18, TypeScript, Vite, TailwindCSS |
| Live Match | Server-Sent Events (SSE) |
| Infrastructure | Docker Compose (3 containers) |
| Testing | JUnit 5 + Vitest |

## How It Works

### Game Flow
1. **New Tournament** — 32 teams generated with full squads (~800 players)
2. **Squad Setup** — best XI auto-selected, customise formation and lineup
3. **Transfer Window** — open before each match, buy from any rival club
4. **Play Match** — watch live simulation with goals, saves, cards streaming in
5. **Advance** — win to progress, lose and watch as spectator (or start fresh)
6. **Win the Cup** — 5 matches from R32 to lifting the trophy

### Match Engine
- Outcomes driven by player stats (shooting vs defending, pace, physical)
- Stronger teams win more often but upsets happen (cup magic)
- Home advantage (+3 to team strength)
- Extra time + penalty shootout for draws
- Events: goals, saves, misses, fouls, yellows, reds, injuries

### Stat Generation
Players have position-appropriate attributes:
- Strikers: high shooting + pace, low defending
- Centre-backs: high defending + physical, low dribbling
- Wingers: high pace + dribbling, low defending
- Goalkeepers: high defending + physical, low shooting

## Project Structure

```
├── .specs/                # Spec-driven development docs
│   ├── discovery.md       # Requirements & domain model
│   ├── architecture.md    # System design & API spec
│   ├── implementation.md  # Phased task breakdown
│   ├── testing.md         # Test plan
│   └── prompts/           # Reusable phase prompts
├── backend/               # Spring Boot API
│   └── src/
│       ├── main/java/com/eucup/
│       │   ├── controller/    # REST endpoints
│       │   ├── service/       # Business logic
│       │   ├── engine/        # Match simulation
│       │   ├── model/         # JPA entities
│       │   ├── repository/    # Data access
│       │   └── seed/          # Team/player generation
│       └── test/              # Unit + integration tests
├── frontend/              # React SPA
│   └── src/
│       ├── pages/         # Home, Squad, Match, Transfers, Stats
│       ├── contexts/      # Game state (persisted to localStorage)
│       ├── hooks/         # SSE match stream
│       ├── api/           # REST client
│       ├── types/         # TypeScript interfaces
│       └── __tests__/     # Vitest unit tests
├── docker-compose.yml     # Full stack orchestration
└── README.md
```

## API Endpoints

| Method | Path | Description |
|--------|------|-------------|
| POST | `/api/tournaments` | Start new tournament |
| GET | `/api/tournaments/{id}` | Get tournament state |
| GET | `/api/tournaments/{id}/bracket` | Full bracket with results |
| GET | `/api/tournaments/{id}/stats` | Top scorers, assists, cards |
| POST | `/api/tournaments/{id}/advance` | Advance to next round |
| GET | `/api/clubs?tournamentId=` | List all 32 clubs |
| GET | `/api/clubs/{id}/squad` | Get club's players |
| PUT | `/api/clubs/{id}/starting-xi` | Set starting lineup |
| PUT | `/api/clubs/{id}/formation` | Change formation |
| POST | `/api/matches/{id}/kickoff` | Play the match once (idempotent: a played match returns its result) |
| GET | `/api/matches/{id}/live` | **SSE**: watch a kicked-off match, timed from kick-off; resumes from `Last-Event-ID` |
| POST | `/api/matches/{id}/simulate` | Simulate instantly (AI; idempotent) |
| POST | `/api/matches/simulate-remaining` | Sim all AI matches |
| GET | `/api/transfers/market` | Browse available players |
| POST | `/api/transfers` | Purchase a player |
| GET | `/api/players?position=&minRating=` | Search players |

## Testing

```bash
# Frontend (26 tests)
cd frontend && npm test

# Coverage areas:
# - Goal counting from match events (including penalties)
# - Match stat attribution (shots, fouls, cards per team)
# - Game state persistence (localStorage)
# - Team selection index mapping

# Backend (Gradle; the Docker image build skips tests)
cd backend && ./gradlew test             # unit + integration on PostgreSQL 16 (Testcontainers)
cd backend && ./gradlew unitTest         # no Docker needed
cd backend && ./gradlew calibrationTest  # Monte Carlo calibration of the match engine
# Coverage: backend/build/reports/jacoco/test/html; ./gradlew check enforces the line gate

# Coverage areas:
# - Match engine: always produces winner, stat-based outcomes
# - Player generator: position-appropriate stats
# - Team generator: 32 teams, deterministic order
# - Repository: queries on PostgreSQL, Flyway migrations, full tournament flow over HTTP
```

## Spec-Driven Development

This project was built using a structured spec workflow:

1. **Discovery** (`.specs/discovery.md`) — requirements, domain model, user stories
2. **Architecture** (`.specs/architecture.md`) — system design, API, DB schema, components
3. **Implementation** (`.specs/implementation.md`) — 31 tasks across 6 phases
4. **Testing** (`.specs/testing.md`) — comprehensive test plan

Reusable prompts in `.specs/prompts/` can be used to regenerate or update any phase.

## License

MIT
