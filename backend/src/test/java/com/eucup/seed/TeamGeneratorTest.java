package com.eucup.seed;

import com.eucup.model.Club;
import com.eucup.model.Player;
import com.eucup.random.SeedSource;
import com.eucup.seed.TeamGenerator.GeneratedTeam;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class TeamGeneratorTest {

    private TeamGenerator generator;

    @BeforeEach
    void setUp() {
        generator = new TeamGenerator(SeedSource.generator(20261202L));
    }

    @Test
    void generateAllTeams_produces32Teams() {
        List<GeneratedTeam> teams = generator.generateAllTeams(1L);
        assertEquals(32, teams.size());
    }

    @Test
    void generateAllTeams_eachTeamHas25Players() {
        List<GeneratedTeam> teams = generator.generateAllTeams(1L);
        for (GeneratedTeam team : teams) {
            assertEquals(25, team.players().size(),
                    team.club().getName() + " should have 25 players but has " + team.players().size());
        }
    }

    @Test
    void generateAllTeams_allTeamsHaveUniqueNames() {
        List<GeneratedTeam> teams = generator.generateAllTeams(1L);
        long uniqueNames = teams.stream().map(t -> t.club().getName()).distinct().count();
        assertEquals(32, uniqueNames);
    }

    @Test
    void generateAllTeams_shortNamesAreThreeChars() {
        List<GeneratedTeam> teams = generator.generateAllTeams(1L);
        for (GeneratedTeam team : teams) {
            assertEquals(3, team.club().getShortName().length(),
                    team.club().getName() + " short name should be 3 chars: " + team.club().getShortName());
        }
    }

    @Test
    void generateAllTeams_orderIsStable() {
        List<GeneratedTeam> teams1 = generator.generateAllTeams(1L);
        List<GeneratedTeam> teams2 = generator.generateAllTeams(2L);

        // Team names at each index should be the same (order is deterministic)
        for (int i = 0; i < 32; i++) {
            assertEquals(teams1.get(i).club().getName(), teams2.get(i).club().getName(),
                    "Team at index " + i + " should have same name across runs");
        }
    }

    @Test
    void generateAllTeams_eliteTeamsHaveHighReputation() {
        List<GeneratedTeam> teams = generator.generateAllTeams(1L);
        // First 4 are elite
        for (int i = 0; i < 4; i++) {
            assertEquals(5, teams.get(i).club().getReputation(),
                    "Elite team " + teams.get(i).club().getName() + " should have 5 reputation");
        }
    }

    @Test
    void generateAllTeams_budgetMatchesTier() {
        List<GeneratedTeam> teams = generator.generateAllTeams(1L);

        // Elite (0-3): 80-120M
        for (int i = 0; i < 4; i++) {
            double budget = teams.get(i).club().getBudget().doubleValue();
            assertTrue(budget >= 80_000_000 && budget <= 120_000_000,
                    "Elite budget should be 80-120M, got " + budget);
        }

        // Underdog (24-31): 15-30M
        for (int i = 24; i < 32; i++) {
            double budget = teams.get(i).club().getBudget().doubleValue();
            assertTrue(budget >= 15_000_000 && budget <= 30_000_000,
                    "Underdog budget should be 15-30M, got " + budget);
        }
    }

    @Test
    void generateAllTeams_squadHasGoalkeeper() {
        List<GeneratedTeam> teams = generator.generateAllTeams(1L);
        for (GeneratedTeam team : teams) {
            long gkCount = team.players().stream()
                    .filter(p -> p.getPosition() == com.eucup.model.enums.Position.GK)
                    .count();
            assertEquals(2, gkCount,
                    team.club().getName() + " should have 2 GKs but has " + gkCount);
        }
    }

    @Test
    void generateAllTeams_tournamentIdIsSet() {
        Long tournamentId = 42L;
        List<GeneratedTeam> teams = generator.generateAllTeams(tournamentId);
        for (GeneratedTeam team : teams) {
            assertEquals(tournamentId, team.club().getTournamentId());
        }
    }

    @Test
    void generateAllTeams_sameSeedGivesSameTeams() {
        List<GeneratedTeam> a = new TeamGenerator(SeedSource.generator(99L)).generateAllTeams(1L);
        List<GeneratedTeam> b = new TeamGenerator(SeedSource.generator(99L)).generateAllTeams(1L);

        for (int i = 0; i < 32; i++) {
            assertEquals(a.get(i).club().getBudget(), b.get(i).club().getBudget());
            List<Player> pa = a.get(i).players();
            List<Player> pb = b.get(i).players();
            for (int j = 0; j < pa.size(); j++) {
                assertEquals(pa.get(j).getFullName(), pb.get(j).getFullName());
                assertEquals(pa.get(j).getOverallRating(), pb.get(j).getOverallRating());
            }
        }
    }

    @Test
    void generateAllTeams_differentSeedsGiveDifferentPlayers() {
        List<GeneratedTeam> a = new TeamGenerator(SeedSource.generator(1L)).generateAllTeams(1L);
        List<GeneratedTeam> b = new TeamGenerator(SeedSource.generator(2L)).generateAllTeams(1L);

        assertNotEquals(
                a.get(0).players().stream().map(Player::getFullName).toList(),
                b.get(0).players().stream().map(Player::getFullName).toList());
    }
}
