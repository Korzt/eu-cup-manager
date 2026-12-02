-- V3: Record the seed each tournament was generated from, so it can be replayed

ALTER TABLE tournaments ADD COLUMN seed BIGINT;

-- Tournaments created before seeding existed get a random seed: their squads can't be
-- reproduced, but matches still played from now on are seeded consistently.
UPDATE tournaments SET seed = floor(random() * 9007199254740991)::BIGINT WHERE seed IS NULL;

ALTER TABLE tournaments ALTER COLUMN seed SET NOT NULL;
