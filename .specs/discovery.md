# Discovery — EU Cup: Lightweight Football Manager

## Overview

A lightweight football manager web app where the user manages one of 32 fictional European clubs competing in a knockout cup tournament. The user manages their squad, buys/sells players between rounds, picks their starting XI and formation, then watches matches simulate in real-time (90 game minutes over 60 real seconds). The tournament follows a World Cup knockout structure: Round of 32 → Round of 16 → Quarter Finals → Semi Finals → Final.

## Actors

### Manager (the user)
- Manages one club out of 32
- Picks formation and starting XI
- Buys and sells players on the transfer market
- Watches matches play out live
- Goal: Win the EU Cup

### AI Manager (system-controlled)
- Controls the other 31 clubs
- Auto-selects starting XI (best available by position)
- Participates in transfers (lists players, accepts/rejects offers — or auto-accept at asking price for v1)
- Matches between AI teams are auto-simmed

## Domain Model

### Entity: Player
| Field | Type | Notes |
|-------|------|-------|
| id | Long | Auto-generated |
| firstName | String | |
| lastName | String | |
| age | int | 16–40 |
| nationality | String | |
| position | enum | GK, CB, LB, RB, CDM, CM, CAM, LW, RW, ST |
| overallRating | int | 1–99, derived from stats |
| pace | int | 1–99 |
| shooting | int | 1–99 |
| passing | int | 1–99 |
| dribbling | int | 1–99 |
| defending | int | 1–99 |
| physical | int | 1–99 |
| marketValue | BigDecimal | Based on stats + age |
| weeklySalary | BigDecimal | |
| contractEnd | LocalDate | |
| status | enum | AVAILABLE, TRANSFER_LISTED, INJURED, SUSPENDED |
| clubId | Long | FK to owning club |

### Entity: Club
| Field | Type | Notes |
|-------|------|-------|
| id | Long | Auto-generated |
| name | String | Fictional European name |
| shortName | String | 3-letter abbreviation |
| badge | String | Emoji or colour identifier |
| budget | BigDecimal | Transfer funds |
| formation | String | e.g. "4-3-3" |
| reputation | int | 1–5 (affects quality tier) |
| isUserManaged | boolean | |

### Entity: Match
| Field | Type | Notes |
|-------|------|-------|
| id | Long | |
| homeClubId | Long | |
| awayClubId | Long | |
| homeScore | int | |
| awayScore | int | |
| round | enum | R32, R16, QF, SF, FINAL |
| status | enum | SCHEDULED, IN_PROGRESS, COMPLETED |
| events | List<MatchEvent> | |

### Entity: MatchEvent
| Field | Type | Notes |
|-------|------|-------|
| id | Long | |
| matchId | Long | |
| minute | int | 0–90 (+ extra time) |
| type | enum | KICK_OFF, GOAL, SHOT_SAVED, SHOT_MISSED, FOUL, YELLOW_CARD, RED_CARD, INJURY, SUBSTITUTION, HALF_TIME, FULL_TIME, EXTRA_TIME, PENALTY |
| playerId | Long | nullable — player involved |
| assistPlayerId | Long | nullable — for goals |
| description | String | Human-readable event text |

### Entity: Tournament
| Field | Type | Notes |
|-------|------|-------|
| id | Long | |
| name | String | "EU Cup 2026" |
| currentRound | enum | R32, R16, QF, SF, FINAL |
| status | enum | IN_PROGRESS, COMPLETED |
| winnerId | Long | nullable until final |

### Entity: Transfer
| Field | Type | Notes |
|-------|------|-------|
| id | Long | |
| playerId | Long | |
| fromClubId | Long | |
| toClubId | Long | |
| fee | BigDecimal | |
| timestamp | LocalDateTime | |
| round | enum | Which round it happened in |

### Relationships
- Club has many Players (1:N)
- Match has many MatchEvents (1:N)
- Match references two Clubs (home/away)
- Tournament contains many Matches
- Transfer references Player, fromClub, toClub

### State Transitions: Tournament
```
R32 → R16 → QF → SF → FINAL → COMPLETED
```
Between each round: transfer window opens.

### State Transitions: Player Status
```
AVAILABLE ↔ TRANSFER_LISTED (user/AI lists/unlists)
AVAILABLE → INJURED (match event, heals between rounds)
AVAILABLE → SUSPENDED (red card, 1 round ban)
```

## User Stories

### Home / Dashboard
- **US-1:** As a manager, I can see the tournament bracket so I know my path to the final.
- **US-2:** As a manager, I can see my next opponent and their team rating so I can prepare.
- **US-3:** As a manager, I can see my squad summary (formation, rating, issues) at a glance.
- **US-4:** As a manager, I can see my available budget.

### Squad Management
- **US-5:** As a manager, I can view my squad on a pitch in formation so I can see who's where.
- **US-6:** As a manager, I can change my formation (4-3-3, 4-4-2, 3-5-2, etc.).
- **US-7:** As a manager, I can select my starting XI by assigning players to positions.
- **US-8:** As a manager, I can see detailed stats for any player (all 6 attributes, age, value, contract).
- **US-9:** As a manager, I can see which players are injured or suspended and unavailable.

### Match
- **US-10:** As a manager, I can start a match and watch it simulate over 60 real seconds.
- **US-11:** As a manager, I can see events appear on a live timeline as the match progresses.
- **US-12:** As a manager, I can see the score update in real-time when goals are scored.
- **US-13:** As a manager, I can see live match stats (possession, shots, fouls).
- **US-14:** As a manager, I can see the final result and man of the match after the game.
- **US-15:** As a manager, I can advance to the next round after winning (or see "Eliminated" if I lose).

### Transfers
- **US-16:** As a manager, I can browse all transfer-listed players from other clubs.
- **US-17:** As a manager, I can filter players by position, price range, and minimum rating.
- **US-18:** As a manager, I can buy a player at their asking price if I have sufficient budget.
- **US-19:** As a manager, I can list my own players for sale with an asking price.
- **US-20:** As a manager, I can see my transfer history this tournament.

### Tournament Flow
- **US-21:** As a manager, I can select which club to manage at the start of a new tournament.
- **US-22:** As a manager, after each round completes, I can see all results in the bracket.
- **US-23:** As a manager, I can start a new tournament after one ends (win or lose).

## Stat Generation Rules

Stats are position-appropriate with randomness:

| Position | High (65–95) | Medium (45–70) | Low (25–50) |
|----------|-------------|----------------|-------------|
| GK | Defending, Physical | Passing | Pace, Shooting, Dribbling |
| CB | Defending, Physical | Passing, Pace | Shooting, Dribbling |
| LB/RB | Pace, Defending | Physical, Passing | Shooting, Dribbling |
| CDM | Defending, Physical, Passing | Pace | Shooting, Dribbling |
| CM | Passing, Dribbling | Physical, Defending, Pace | Shooting |
| CAM | Passing, Dribbling, Shooting | Pace | Defending, Physical |
| LW/RW | Pace, Dribbling | Shooting, Passing | Defending, Physical |
| ST | Shooting, Pace | Dribbling, Physical | Passing, Defending |

### Team Quality Distribution (32 teams)
| Tier | Count | Avg Overall | Description |
|------|-------|-------------|-------------|
| Elite | 4 | 82–88 | Tournament favourites |
| Strong | 8 | 75–81 | Contenders |
| Mid | 12 | 68–74 | Competitive |
| Underdogs | 8 | 60–67 | Long shots |

- Each team: 25 players (2 GK, 4 CB, 2 LB, 2 RB, 2 CDM, 3 CM, 2 CAM, 2 LW, 2 RW, 4 ST — adjusted to fit formations)
- Star players: 1–3 per team, 5–15 points above team average
- Rare world-class (90+): scattered across elite teams only

### Market Value Formula
```
baseValue = overallRating * 100_000
ageFactor = 1.0 + (28 - age) * 0.05  // peaks at 28, decreases either side
marketValue = baseValue * ageFactor
```

## Match Engine Logic

### How a match is simulated
1. Calculate team strength: average of starting XI overall ratings, weighted by formation fit
2. Generate ~20–30 events per match (scaled by team aggression/quality)
3. Each "event tick" has probabilities influenced by team/player stats:
   - Higher shooting = more goals
   - Higher defending = fewer goals conceded
   - Higher physical = more fouls committed/won
   - Pace differential = counter-attack chances
4. Home advantage: slight boost (+2 overall effective rating)
5. Randomness factor: weaker team can always upset (cup magic)

### Event Probability Weights
- Goal: based on attacking vs defending stats differential
- Shot saved: GK rating vs shooter rating
- Foul: physical stats of both teams
- Yellow/Red: escalation from fouls (accumulation)
- Injury: small random chance per event, increased by physical tackles

### Extra Time & Penalties
- If draw at 90': extra time (91'–120', fewer events)
- If still draw: penalty shootout (5 rounds, then sudden death)
- Penalty: shooter's shooting stat vs GK defending stat

## GUI Structure

### Navigation
```
┌─────────────────────────────────────────┐
│  [Home]    [Squad]    [Transfers]        │
└─────────────────────────────────────────┘
```
Match screen launches from Home — takes over the view during simulation.

### Home Screen
- Tournament bracket (interactive, shows results)
- Next match card (opponent name, badge, rating, "Play Match" button)
- Your squad summary (formation, overall rating, injuries/suspensions)
- Budget display
- Round indicator ("Quarter Finals — Match Day")

### Squad Screen
- Pitch view with formation and player positions
- Player cards (name, position, overall rating, key stat)
- Full squad list (table, sortable by any stat)
- Formation selector dropdown
- Click player → detail panel with all stats
- Drag/click to assign players to starting XI
- Indicators for injured/suspended players

### Match Screen
- Scoreboard (top): Team A [score] – [score] Team B
- Match clock: 0'→90' ticking in real-time (60 seconds)
- Live event feed (scrolling timeline, latest at top)
- Team lineups (both sides, collapsible)
- Live stats bar (possession %, shots, fouls, cards)
- Post-match overlay: result, MOTM, "Continue" button

### Transfer Screen
- Two tabs: "Market" and "My Squad"
- Market: grid/list of available players with filters
- Filters: position dropdown, price slider, min rating slider, age range
- Player card → "Buy for £X" button
- My Squad: list my players with "List for Sale" toggle + price input
- Transfer history accordion/table

## Constraints & Assumptions

### Technical
- Backend: Spring Boot, Java 21, Gradle
- Database: PostgreSQL 16
- Frontend: React, TypeScript, Vite
- Live match: Server-Sent Events (SSE) for real-time event streaming
- Infrastructure: Docker Compose (3 containers: backend, frontend, postgres)
- Auth: None (single user, manages one club)
- API: REST for all operations except match streaming (SSE)

### Business Rules
- A club can only buy if budget >= asking price
- Transfer window: open between rounds only
- Starting XI must have exactly 11 players in valid positions for the formation
- Injured/suspended players cannot be in starting XI
- Red card = 1 round suspension
- Injury = 1 round recovery
- Cannot buy from your own club
- AI clubs auto-accept purchases at asking price (v1 simplicity)
- Tournament bracket is randomly seeded at start

### Assumptions
- Single player game (one user, one browser tab)
- No persistence of multiple tournaments (start fresh each time) — or save state?
- All 32 teams and ~800 players generated at tournament start
- No real player/team names — all fictional

## Open Questions

1. **Save/load** — Can the user save a tournament in progress and resume later? Or is it one-sitting?
2. **Difficulty** — Should AI team selection/transfers be smarter at higher tiers? Or all the same for v1?
3. **Formation constraints** — Strict (must fill exact positions) or flexible (any player can play anywhere with a rating penalty)?
4. **Player morale/fitness** — In scope or too complex for v1?
5. **Commentary** — Just event descriptions, or flavour text ("A stunning strike from 30 yards!")?
