package com.eucup.engine;

import com.eucup.engine.MatchEngine.Squad;
import com.eucup.model.Player;
import com.eucup.random.SeedSource;
import com.eucup.seed.StartingXI;
import com.eucup.seed.TeamGenerator;

import java.util.List;

/** Seeded squads built the way the app builds them: a generated squad, then the best 4-3-3 XI. */
final class TestSquads {

    private TestSquads() {}

    static Squad of(long clubId, String name, int tier, long seed) {
        List<Player> squad = new TeamGenerator(SeedSource.generator(seed)).generateSquad(tier);
        List<Player> xi = StartingXI.select(squad).stream().map(StartingXI.Pick::player).toList();
        for (int i = 0; i < xi.size(); i++) {
            xi.get(i).setId(clubId * 100 + i);
            xi.get(i).setClubId(clubId);
        }
        return new Squad(clubId, name, xi);
    }
}
