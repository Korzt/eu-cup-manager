package com.eucup.engine;

import com.eucup.engine.MatchEngine.MatchResult;
import com.eucup.engine.MatchEngine.Squad;
import com.eucup.model.MatchEvent;
import com.eucup.model.enums.EventType;
import com.eucup.random.SeedSource;
import com.eucup.seed.TeamGenerator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.*;
import java.util.stream.LongStream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Every test here is seeded: it passes or fails the same way on every run. Invariants are
 * checked over a fixed list of seeds instead of hoping one random match is typical.
 * Statistical properties (win rates, goals per match) live in MatchEngineCalibrationTest.
 */
class MatchEngineTest {

    /** Fixed seed list for the invariant tests. Changing it is a deliberate act. */
    static LongStream seeds() {
        return LongStream.rangeClosed(1, 200);
    }

    /** One match per seed; tiers vary with the seed so every pairing is covered. */
    static MatchResult play(long seed) {
        int homeTier = (int) (seed % 4);
        int awayTier = (int) ((seed / 4) % 4);
        Squad home = TestSquads.of(1, "Home FC", homeTier, SeedSource.derive(seed, 1));
        Squad away = TestSquads.of(2, "Away FC", awayTier, SeedSource.derive(seed, 2));
        return new MatchEngine(SeedSource.generator(seed)).simulate(1L, home, away);
    }

    // --- Determinism ---------------------------------------------------------------

    @Test
    void sameSeed_givesIdenticalMatch() {
        MatchResult a = play(12345);
        MatchResult b = play(12345);

        assertEquals(a.homeScore(), b.homeScore());
        assertEquals(a.awayScore(), b.awayScore());
        assertEquals(describe(a.events()), describe(b.events()));
    }

    @Test
    void differentSeeds_giveDifferentMatches() {
        Set<List<String>> distinct = new HashSet<>();
        seeds().limit(20).forEach(seed -> distinct.add(describe(play(seed).events())));
        assertEquals(20, distinct.size());
    }

    /**
     * Golden result for one seed. If this fails, the engine's behaviour changed. If that was
     * intended, re-run the calibration (./gradlew calibrationTest) and update these values.
     */
    @Test
    void goldenMatch_seed42() {
        Squad home = TestSquads.of(1, "Home FC", TeamGenerator.TIER_STRONG, 4201L);
        Squad away = TestSquads.of(2, "Away FC", TeamGenerator.TIER_MID, 4202L);
        MatchResult result = new MatchEngine(SeedSource.generator(42L)).simulate(1L, home, away);

        List<Integer> goalMinutes = result.events().stream()
                .filter(e -> e.getEventType() == EventType.GOAL)
                .map(MatchEvent::getMinute)
                .toList();
        assertEquals(GOLDEN, result.homeScore() + "-" + result.awayScore()
                + " et=" + result.hasExtraTime() + " pens=" + result.hasPenalties()
                + " events=" + result.events().size() + " goals=" + goalMinutes);
    }

    private static final String GOLDEN = "1-0 et=false pens=false events=29 goals=[60]";

    // --- Invariants over the seed list ----------------------------------------------

    @ParameterizedTest
    @MethodSource("seeds")
    void alwaysProducesAWinner(long seed) {
        MatchResult result = play(seed);
        assertNotEquals(result.homeScore(), result.awayScore());
    }

    @ParameterizedTest
    @MethodSource("seeds")
    void scoreEqualsGoalEventsPlusScoredPenalties(long seed) {
        MatchResult result = play(seed);
        long goals = count(result, EventType.GOAL);
        long scoredPenalties = result.events().stream()
                .filter(e -> e.getEventType() == EventType.PENALTY && e.getDescription().startsWith("✅"))
                .count();

        assertEquals(goals + scoredPenalties, result.homeScore() + result.awayScore());
    }

    @ParameterizedTest
    @MethodSource("seeds")
    void extraTimeOnlyWhenLevelAfter90_penaltiesOnlyWhenLevelAfter120(long seed) {
        MatchResult result = play(seed);
        int[] at90 = goalsUpTo(result, 90);
        int[] at120 = goalsUpTo(result, 120);

        assertEquals(at90[0] == at90[1], result.hasExtraTime());
        assertEquals(result.hasExtraTime() && at120[0] == at120[1], result.hasPenalties());
    }

    @ParameterizedTest
    @MethodSource("seeds")
    void minutesAreInRangeAndOrdered(long seed) {
        int last = 0;
        for (MatchEvent e : play(seed).events()) {
            if (e.getEventType() == EventType.PENALTY) {
                assertTrue(e.getMinute() >= 120, "penalty at " + e.getMinute());
            } else if (e.getEventType() != EventType.FULL_TIME) {
                assertTrue(e.getMinute() >= 0 && e.getMinute() <= 120, e.getEventType() + " at " + e.getMinute());
            }
            assertTrue(e.getMinute() >= last || e.getEventType() == EventType.FULL_TIME,
                    "events out of order at " + e.getMinute());
            if (e.getEventType() != EventType.FULL_TIME) last = e.getMinute();
        }
    }

    @ParameterizedTest
    @MethodSource("seeds")
    void startsWithKickOffAndEndsWithFullTime(long seed) {
        List<MatchEvent> events = play(seed).events();
        assertEquals(EventType.KICK_OFF, events.get(0).getEventType());
        assertEquals(EventType.FULL_TIME, events.get(events.size() - 1).getEventType());
        assertEquals(1, events.stream().filter(e -> e.getEventType() == EventType.KICK_OFF).count());
        assertEquals(1, events.stream().filter(e -> e.getEventType() == EventType.FULL_TIME).count());
    }

    @ParameterizedTest
    @MethodSource("seeds")
    void eventCountIsReasonable(long seed) {
        int n = play(seed).events().size();
        assertTrue(n >= 10 && n <= 80, "event count " + n);
    }

    // --- Cards --------------------------------------------------------------------

    /** Enough matches that second yellows and straight reds both occur. */
    static final int CARD_MATCHES = 5_000;

    @Test
    void secondYellowIsAlwaysARed_andSentOffPlayersTakeNoFurtherPart() {
        int secondYellows = 0, straightReds = 0;

        for (long seed = 1; seed <= CARD_MATCHES; seed++) {
            List<MatchEvent> events = play(seed).events();
            Map<Long, Integer> yellows = new HashMap<>();
            Set<Long> sentOff = new HashSet<>();

            for (int i = 0; i < events.size(); i++) {
                MatchEvent e = events.get(i);
                Long player = e.getPlayerId();

                if (player != null) {
                    assertFalse(sentOff.contains(player) || sentOff.contains(e.getAssistPlayerId()),
                            "seed " + seed + ": sent-off player in a later event: " + e.getDescription());
                }

                if (e.getEventType() == EventType.YELLOW_CARD) {
                    int n = yellows.merge(player, 1, Integer::sum);
                    assertTrue(n <= 2, "seed " + seed + ": third yellow");
                    if (n == 2) {
                        MatchEvent next = events.get(i + 1);
                        assertEquals(EventType.RED_CARD, next.getEventType(), "seed " + seed + ": second yellow without red");
                        assertEquals(player, next.getPlayerId());
                        assertTrue(next.getDescription().contains("second yellow"), next.getDescription());
                        secondYellows++;
                    }
                } else if (e.getEventType() == EventType.RED_CARD) {
                    if (yellows.getOrDefault(player, 0) < 2) {
                        assertTrue(e.getDescription().contains("straight red"), "seed " + seed + ": " + e.getDescription());
                        straightReds++;
                    }
                    sentOff.add(player);
                }
            }
        }

        // The rules must actually have been exercised
        assertTrue(secondYellows > 0, "no second yellows in " + CARD_MATCHES + " matches");
        assertTrue(straightReds > 0, "no straight reds in " + CARD_MATCHES + " matches");
    }

    // --- Helpers ------------------------------------------------------------------

    private static long count(MatchResult result, EventType type) {
        return result.events().stream().filter(e -> e.getEventType() == type).count();
    }

    /** {home, away} goals scored up to and including {@code minute}. Home scorers have ids 100–110. */
    private static int[] goalsUpTo(MatchResult result, int minute) {
        int[] goals = new int[2];
        for (MatchEvent e : result.events()) {
            if (e.getEventType() == EventType.GOAL && e.getMinute() <= minute) {
                goals[e.getPlayerId() < 200 ? 0 : 1]++;
            }
        }
        return goals;
    }

    private static List<String> describe(List<MatchEvent> events) {
        return events.stream()
                .map(e -> e.getMinute() + "|" + e.getEventType() + "|" + e.getPlayerId() + "|" + e.getAssistPlayerId() + "|" + e.getDescription())
                .toList();
    }
}
