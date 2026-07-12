-- V1: Initial schema for EU Cup

CREATE TABLE tournaments (
    id BIGSERIAL PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    current_round VARCHAR(10) NOT NULL DEFAULT 'R32',
    status VARCHAR(20) NOT NULL DEFAULT 'IN_PROGRESS',
    winner_id BIGINT,
    transfer_window_open BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP NOT NULL DEFAULT NOW()
);

CREATE TABLE clubs (
    id BIGSERIAL PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    short_name VARCHAR(3) NOT NULL,
    badge VARCHAR(10),
    budget DECIMAL(12, 2) NOT NULL DEFAULT 0,
    formation VARCHAR(10) NOT NULL DEFAULT '4-3-3',
    reputation INT NOT NULL CHECK (reputation BETWEEN 1 AND 5),
    is_user_managed BOOLEAN NOT NULL DEFAULT FALSE,
    tournament_id BIGINT NOT NULL REFERENCES tournaments(id) ON DELETE CASCADE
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
    club_id BIGINT NOT NULL REFERENCES clubs(id) ON DELETE CASCADE,
    is_starting BOOLEAN NOT NULL DEFAULT FALSE,
    starting_position VARCHAR(3)
);

CREATE TABLE matches (
    id BIGSERIAL PRIMARY KEY,
    tournament_id BIGINT NOT NULL REFERENCES tournaments(id) ON DELETE CASCADE,
    home_club_id BIGINT NOT NULL REFERENCES clubs(id) ON DELETE CASCADE,
    away_club_id BIGINT NOT NULL REFERENCES clubs(id) ON DELETE CASCADE,
    home_score INT DEFAULT 0,
    away_score INT DEFAULT 0,
    round VARCHAR(10) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'SCHEDULED',
    has_extra_time BOOLEAN DEFAULT FALSE,
    has_penalties BOOLEAN DEFAULT FALSE
);

CREATE TABLE match_events (
    id BIGSERIAL PRIMARY KEY,
    match_id BIGINT NOT NULL REFERENCES matches(id) ON DELETE CASCADE,
    minute INT NOT NULL,
    event_type VARCHAR(20) NOT NULL,
    player_id BIGINT REFERENCES players(id) ON DELETE SET NULL,
    assist_player_id BIGINT REFERENCES players(id) ON DELETE SET NULL,
    description VARCHAR(255) NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT NOW()
);

CREATE TABLE transfers (
    id BIGSERIAL PRIMARY KEY,
    player_id BIGINT NOT NULL REFERENCES players(id) ON DELETE CASCADE,
    from_club_id BIGINT NOT NULL REFERENCES clubs(id) ON DELETE CASCADE,
    to_club_id BIGINT NOT NULL REFERENCES clubs(id) ON DELETE CASCADE,
    fee DECIMAL(12, 2) NOT NULL,
    round VARCHAR(10) NOT NULL,
    tournament_id BIGINT NOT NULL REFERENCES tournaments(id) ON DELETE CASCADE,
    created_at TIMESTAMP NOT NULL DEFAULT NOW()
);

-- Foreign key for tournament winner (added after clubs table exists)
ALTER TABLE tournaments ADD CONSTRAINT fk_tournament_winner
    FOREIGN KEY (winner_id) REFERENCES clubs(id) ON DELETE SET NULL;
