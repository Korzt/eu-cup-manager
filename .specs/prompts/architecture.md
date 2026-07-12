# Architecture Phase Prompt

You are designing the system architecture for a software project. Read `.specs/discovery.md` for full requirements.

## Your Task

Produce `.specs/architecture.md` covering:

### 1. System Overview
- High-level architecture diagram (ASCII)
- Component list with responsibilities
- Tech stack summary

### 2. Backend Architecture
- Package/module structure
- Layer breakdown (controller, service, repository, domain)
- Key classes and interfaces
- Match engine design
- SSE streaming approach

### 3. API Design
- REST endpoints (method, path, request/response)
- SSE endpoint for match streaming
- Error handling strategy

### 4. Database Schema
- Tables, columns, types, constraints
- Relationships and foreign keys
- Indexes for common queries
- Seed data strategy

### 5. Frontend Architecture
- Page/component hierarchy
- State management approach
- Key components and their responsibilities
- SSE client consumption pattern

### 6. Infrastructure
- Docker Compose service definitions
- Container networking
- Environment configuration
- Development workflow (how to run locally)

### 7. Data Flow
- Key user journeys mapped through the stack
- Match simulation flow (backend generation → SSE → frontend render)
- Transfer purchase flow

## Guidelines

- Reference decisions from discovery.md — don't re-decide what's already locked.
- Be specific: name classes, endpoints, tables, components.
- Keep it implementable — a developer should be able to build from this doc.
- Note trade-offs where alternatives exist.
- Flag anything that needs a spike or prototype.
