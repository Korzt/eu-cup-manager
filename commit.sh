#!/bin/bash

cd "$(dirname "$0")"

git add -A
git commit -m "feat: EU Cup - lightweight football manager

Complete rewrite from socket-based transfer system to full-stack web app.

Backend (Spring Boot 3, Java 21):
- 32-team knockout tournament with match engine
- Real-time match simulation via SSE (90 mins in 60 seconds)
- 800+ players with position-appropriate stat generation
- Transfer market, squad management, tournament progression
- PostgreSQL with Flyway migrations
- REST API (15+ endpoints)

Frontend (React 18, TypeScript, Vite):
- Home: tournament bracket, next match, spectator mode
- Squad: visual pitch formation, drag-to-assign starting XI
- Match: live event feed, scoreboard, stats, post-match flow
- Transfers: browse market, filter, buy players
- Stats: top scorers, assists, cards leaderboards
- Game state persisted to localStorage

Infrastructure:
- Docker Compose (backend + frontend + PostgreSQL)
- Nginx reverse proxy with SSE support
- Frontend builds to static assets

Testing:
- 26 frontend unit tests (Vitest)
- Backend unit + integration tests (JUnit 5, run in Docker build)
- Coverage: match engine, stat generation, goal counting, persistence

Spec-driven development:
- .specs/discovery.md - requirements & domain model
- .specs/architecture.md - system design & API spec
- .specs/implementation.md - 31 tasks across 6 phases
- .specs/testing.md - comprehensive test plan
- .specs/prompts/ - reusable phase prompts"
