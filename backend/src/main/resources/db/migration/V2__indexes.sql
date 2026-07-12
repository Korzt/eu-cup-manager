-- V2: Performance indexes

CREATE INDEX idx_players_club_id ON players(club_id);
CREATE INDEX idx_players_position ON players(position);
CREATE INDEX idx_players_status ON players(status);
CREATE INDEX idx_players_overall_rating ON players(overall_rating);
CREATE INDEX idx_players_club_status ON players(club_id, status);
CREATE INDEX idx_matches_tournament_round ON matches(tournament_id, round);
CREATE INDEX idx_matches_status ON matches(status);
CREATE INDEX idx_match_events_match_id ON match_events(match_id);
CREATE INDEX idx_match_events_match_minute ON match_events(match_id, minute);
CREATE INDEX idx_transfers_tournament ON transfers(tournament_id);
CREATE INDEX idx_transfers_clubs ON transfers(to_club_id, from_club_id);
CREATE INDEX idx_clubs_tournament ON clubs(tournament_id);
