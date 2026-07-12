package com.eucup.engine;

import com.eucup.engine.MatchEngine.MatchResult;
import com.eucup.engine.MatchEngine.Squad;
import com.eucup.model.Player;
import com.eucup.model.enums.EventType;
import com.eucup.model.enums.PlayerStatus;
import com.eucup.model.enums.Position;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.RepeatedTest;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MatchEngineTest {

    private MatchEngine engine;

    @BeforeEach
    void setUp() {
        engine = new MatchEngine();
    }

    @Test
    void simulate_alwaysProducesAWinner() {
        Squad home = createSquad(1L, "Home FC", 70);
        Squad away = createSquad(2L, "Away FC", 70);

        for (int i = 0; i < 50; i++) {
            MatchResult result = engine.simulate(1L, home, away);
            assertNotEquals(result.homeScore(), result.awayScore(),
                    "Match should never end in a draw (extra time + penalties resolve it)");
        }
    }

    @Test
    void simulate_producesReasonableEventCount() {
        Squad home = createSquad(1L, "Home FC", 75);
        Squad away = createSquad(2L, "Away FC", 75);

        MatchResult result = engine.simulate(1L, home, away);

        assertTrue(result.events().size() >= 10, "Should produce at least 10 events, got " + result.events().size());
        assertTrue(result.events().size() <= 60, "Should produce at most 60 events, got " + result.events().size());
    }

    @Test
    void simulate_goalsNeverExceedReasonableBounds() {
        Squad home = createSquad(1L, "Home FC", 85);
        Squad away = createSquad(2L, "Away FC", 60);

        for (int i = 0; i < 100; i++) {
            MatchResult result = engine.simulate(1L, home, away);
            int totalGoals = result.homeScore() + result.awayScore();
            assertTrue(totalGoals <= 15, "Total goals should not exceed 15, got " + totalGoals);
        }
    }

    @RepeatedTest(100)
    void simulate_strongerTeamWinsMajority() {
        Squad elite = createSquad(1L, "Elite FC", 88);
        Squad underdog = createSquad(2L, "Underdog FC", 60);

        int eliteWins = 0;
        int total = 20;
        for (int i = 0; i < total; i++) {
            MatchResult result = engine.simulate(1L, elite, underdog);
            if (result.homeScore() > result.awayScore()) eliteWins++;
        }

        // Elite team (88 avg) should beat underdog (60 avg) at least 60% of the time
        assertTrue(eliteWins >= total * 0.6,
                "Elite team should win at least 60% but won " + eliteWins + "/" + total);
    }

    @Test
    void simulate_eventsHaveValidMinutes() {
        Squad home = createSquad(1L, "Home FC", 75);
        Squad away = createSquad(2L, "Away FC", 75);

        MatchResult result = engine.simulate(1L, home, away);

        for (var event : result.events()) {
            assertTrue(event.getMinute() >= 0, "Minute should be >= 0");
            assertTrue(event.getMinute() <= 130, "Minute should be <= 130 (penalties)");
        }
    }

    @Test
    void simulate_containsKickOffAndFullTime() {
        Squad home = createSquad(1L, "Home FC", 75);
        Squad away = createSquad(2L, "Away FC", 75);

        MatchResult result = engine.simulate(1L, home, away);

        assertTrue(result.events().stream().anyMatch(e -> e.getEventType() == EventType.KICK_OFF),
                "Should contain a KICK_OFF event");
        assertTrue(result.events().stream().anyMatch(e -> e.getEventType() == EventType.FULL_TIME),
                "Should contain a FULL_TIME event");
    }

    @Test
    void simulate_goalCountMatchesScore() {
        Squad home = createSquad(1L, "Home FC", 75);
        Squad away = createSquad(2L, "Away FC", 75);

        MatchResult result = engine.simulate(1L, home, away);

        long goalEvents = result.events().stream()
                .filter(e -> e.getEventType() == EventType.GOAL)
                .count();
        long penaltyGoals = result.hasPenalties() ?
                result.events().stream()
                        .filter(e -> e.getEventType() == EventType.PENALTY && e.getDescription().contains("✅"))
                        .count() : 0;

        int totalScore = result.homeScore() + result.awayScore();
        assertEquals(goalEvents + penaltyGoals, totalScore,
                "Goal events + penalty goals should equal total score");
    }

    @Test
    void simulate_equalTeamsProduceBalancedResults() {
        Squad home = createSquad(1L, "Home FC", 75);
        Squad away = createSquad(2L, "Away FC", 75);

        int homeWins = 0;
        int total = 200;
        for (int i = 0; i < total; i++) {
            MatchResult result = engine.simulate(1L, home, away);
            if (result.homeScore() > result.awayScore()) homeWins++;
        }

        // With home advantage (+3), home team should win 45-65% for equal teams
        double winRate = (double) homeWins / total;
        assertTrue(winRate > 0.35, "Home win rate should be > 35%, got " + winRate);
        assertTrue(winRate < 0.75, "Home win rate should be < 75%, got " + winRate);
    }

    private Squad createSquad(Long clubId, String name, int overallRating) {
        List<Player> players = new ArrayList<>();
        Position[] positions = {Position.GK, Position.CB, Position.CB, Position.LB, Position.RB,
                Position.CM, Position.CM, Position.CM, Position.LW, Position.RW, Position.ST};

        for (int i = 0; i < 11; i++) {
            Player p = Player.builder()
                    .id((long) (clubId * 100 + i))
                    .firstName("Player")
                    .lastName("" + i)
                    .age(25)
                    .position(positions[i])
                    .overallRating(overallRating)
                    .pace(overallRating)
                    .shooting(positions[i] == Position.ST ? overallRating + 5 : overallRating - 5)
                    .passing(overallRating)
                    .dribbling(overallRating)
                    .defending(positions[i] == Position.CB || positions[i] == Position.GK ? overallRating + 5 : overallRating - 5)
                    .physical(overallRating)
                    .marketValue(BigDecimal.valueOf(5_000_000))
                    .status(PlayerStatus.AVAILABLE)
                    .clubId(clubId)
                    .starting(true)
                    .build();
            players.add(p);
        }
        return new Squad(clubId, name, players);
    }
}
