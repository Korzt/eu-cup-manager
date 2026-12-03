-- V4: When a match was kicked off. GET /live streams the stored events timed from this,
-- so a reconnect (or another pod) resumes the same match instead of simulating a new one.

ALTER TABLE matches ADD COLUMN kicked_off_at TIMESTAMP WITH TIME ZONE;
