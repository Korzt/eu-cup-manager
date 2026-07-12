# Discovery Phase Prompt

You are helping document the discovery phase for a software project. Your goal is to deeply understand the existing system and produce a comprehensive discovery document.

## Your Task

Analyze the codebase and produce/update `.specs/discovery.md` covering:

### 1. Overview
- What does this system do? One paragraph summary.

### 2. Actors
- Who are the users/roles? What can each one do?
- What are their goals and motivations?

### 3. Domain Model
- What are the core entities and their attributes?
- What are the relationships between entities?
- What are the valid states and transitions?

### 4. User Stories
- Format: `US-X: As a [actor], I can [action] so that [benefit].`
- Group by actor or feature area.
- Include acceptance criteria where behaviour is non-obvious.

### 5. Constraints & Assumptions
- Technical constraints (language, platform, protocols)
- Business rules (validation, limits, permissions)
- Assumptions made by the current implementation

### 6. Known Issues / Technical Debt
- Bugs, inconsistencies, missing validation
- Architectural smells
- Security concerns

## Guidelines

- Read all source files before writing.
- Be specific — reference actual class names, field names, values.
- Distinguish between what the system *does* vs what it *should* do.
- Flag ambiguities as open questions rather than guessing intent.
- Keep the document factual and concise. No filler.
