package com.eucup.engine;

import com.eucup.engine.MatchEngine.MatchResult;
import com.eucup.engine.MatchEngine.Squad;
import com.eucup.model.MatchEvent;
import com.eucup.model.Player;
import com.eucup.model.enums.EventType;
import com.eucup.random.SeedSource;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

import static com.eucup.seed.TeamGenerator.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Monte Carlo calibration: does the engine produce football-like results?
 *
 * <p>Each pairing plays {@value #MATCHES} matches, every one with freshly generated squads
 * and its own seed, all derived from a fixed base seed. The run is deterministic; changing a
 * seed is a deliberate act.
 *
 * <p><b>How wide the bands are.</b> With n = 10,000 matches the standard error of a rate is
 * at most √(0.25/n) = 0.005. A test with one-sided tail probability 5·10⁻⁵ per bound
 * (1 in 10,000 for both bounds together) needs z = 3.89, so a rate whose true value lies at
 * least 3.89 × 0.005 ≈ 2 percentage points inside its band falls outside it in fewer than
 * 1 in 10,000 runs. For goals per match the margin is 3.89 × SD/√n, computed from the sample
 * and printed with each result. In short: a failure here means the engine moved, not bad luck.
 *
 * <p>Bands are from the spec (Open question 3, accepted 2026-12-02). If the engine falls
 * outside them, tune the engine, not the bands.
 *
 * <p>Run with {@code ./gradlew calibrationTest}. It writes {@code build/calibration/calibration.csv}
 * and checks that {@code docs/calibration.csv} and {@code docs/calibration.svg} match it;
 * {@code ./gradlew calibrationTest -PupdateCalibration} rewrites both.
 */
@Tag("calibration")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class MatchEngineCalibrationTest {

    static final int MATCHES = 10_000;
    static final double Z = 3.89; // one-sided 5e-5 per bound

    /** Accepted bands. */
    static final double FAVOURITE_5V1_MIN = 0.75, FAVOURITE_5V1_MAX = 0.92;
    static final double HOME_EQUAL_MIN = 0.50, HOME_EQUAL_MAX = 0.60;
    static final double GOALS_MIN = 2.0, GOALS_MAX = 3.5;
    static final double DRAW_90_MIN = 0.20, DRAW_90_MAX = 0.30;

    record Pairing(String label, int favouriteTier, int otherTier, boolean alternateVenue, long baseSeed) {}

    static final Pairing FIVE_V_ONE = new Pairing("5v1", TIER_ELITE, TIER_UNDERDOG, true, 501L);
    static final Pairing FOUR_V_THREE = new Pairing("4v3", TIER_STRONG, TIER_MID, true, 403L);
    static final Pairing EQUAL = new Pairing("3v3", TIER_MID, TIER_MID, false, 303L);

    /** Aggregate of one pairing. "Favourite" is the stronger tier, or the home side when equal. */
    static final class Stats {
        int matches, favouriteWins, drawsAfter90, extraTime, penalties, drawsAfterPenalties;
        long goals90;
        double goals90SumSq;
        final int[] goalsDistribution = new int[16];

        double rate(int count) { return (double) count / matches; }
        double goalsPerMatch() { return (double) goals90 / matches; }
        double goalsSd() {
            double mean = goalsPerMatch();
            return Math.sqrt(goals90SumSq / matches - mean * mean);
        }
        double rateMargin(int count) {
            double p = rate(count);
            return Z * Math.sqrt(p * (1 - p) / matches);
        }
        double goalsMargin() { return Z * goalsSd() / Math.sqrt(matches); }
    }

    /** Home win rate by strength gap (home XI average overall minus away), pooled across pairings. */
    final SortedMap<Integer, int[]> byGap = new TreeMap<>(); // gap bucket -> {home wins, matches}
    final Map<String, Stats> results = new LinkedHashMap<>();

    @BeforeAll
    void play() throws IOException {
        for (Pairing p : List.of(FIVE_V_ONE, FOUR_V_THREE, EQUAL)) {
            results.put(p.label(), play(p));
        }
        writeCsv();
    }

    private Stats play(Pairing pairing) {
        Stats s = new Stats();
        for (int i = 0; i < MATCHES; i++) {
            long seed = SeedSource.derive(pairing.baseSeed(), i);
            boolean favouriteAtHome = !pairing.alternateVenue() || i % 2 == 0;
            int homeTier = favouriteAtHome ? pairing.favouriteTier() : pairing.otherTier();
            int awayTier = favouriteAtHome ? pairing.otherTier() : pairing.favouriteTier();

            Squad home = TestSquads.of(1, "Home", homeTier, SeedSource.derive(seed, 1));
            Squad away = TestSquads.of(2, "Away", awayTier, SeedSource.derive(seed, 2));
            MatchResult r = new MatchEngine(SeedSource.generator(seed)).simulate(1L, home, away);

            boolean homeWon = r.homeScore() > r.awayScore();
            int[] at90 = goalsUpTo90(r);

            s.matches++;
            if (homeWon == favouriteAtHome) s.favouriteWins++;
            if (at90[0] == at90[1]) s.drawsAfter90++;
            if (r.hasExtraTime()) s.extraTime++;
            if (r.hasPenalties()) s.penalties++;
            if (r.homeScore() == r.awayScore()) s.drawsAfterPenalties++;
            int goals = at90[0] + at90[1];
            s.goals90 += goals;
            s.goals90SumSq += (double) goals * goals;
            s.goalsDistribution[Math.min(goals, s.goalsDistribution.length - 1)]++;

            int gap = 2 * (int) Math.round((average(home) - average(away)) / 2); // 2-point buckets
            int[] bucket = byGap.computeIfAbsent(gap, k -> new int[2]);
            if (homeWon) bucket[0]++;
            bucket[1]++;
        }
        return s;
    }

    // --- Bands ----------------------------------------------------------------------

    @Test
    void favouriteWinRateRisesWithStrengthGap() {
        double fiveV1 = results.get("5v1").rate(results.get("5v1").favouriteWins);
        double fourV3 = results.get("4v3").rate(results.get("4v3").favouriteWins);
        double equalHome = results.get("3v3").rate(results.get("3v3").favouriteWins);

        // Each gap ≥ 4 points: far beyond the ≈2-point noise margin on each rate
        assertTrue(fiveV1 > fourV3 + 0.04, report("5v1 " + pct(fiveV1) + " should beat 4v3 " + pct(fourV3)));
        assertTrue(fourV3 > equalHome + 0.04, report("4v3 " + pct(fourV3) + " should beat equal-teams home " + pct(equalHome)));
    }

    @Test
    void fiveStarBeatsOneStar_75to92Percent() {
        Stats s = results.get("5v1");
        assertInBand("5v1 favourite win rate", s.rate(s.favouriteWins), s.rateMargin(s.favouriteWins),
                FAVOURITE_5V1_MIN, FAVOURITE_5V1_MAX);
    }

    @Test
    void upsetsHappen_oneStarBeatsFiveStar_8to25Percent() {
        Stats s = results.get("5v1");
        int upsets = s.matches - s.favouriteWins;
        assertTrue(upsets > 0, "no upsets at all");
        assertInBand("5v1 underdog win rate", s.rate(upsets), s.rateMargin(upsets),
                1 - FAVOURITE_5V1_MAX, 1 - FAVOURITE_5V1_MIN);
    }

    @Test
    void equalTeams_homeWins50to60Percent() {
        Stats s = results.get("3v3");
        assertInBand("equal teams home win rate", s.rate(s.favouriteWins), s.rateMargin(s.favouriteWins),
                HOME_EQUAL_MIN, HOME_EQUAL_MAX);
    }

    @Test
    void goalsPerMatch_2to3point5_everyPairing() {
        for (var e : results.entrySet()) {
            Stats s = e.getValue();
            assertInBand(e.getKey() + " goals per 90 minutes", s.goalsPerMatch(), s.goalsMargin(), GOALS_MIN, GOALS_MAX);
        }
    }

    @Test
    void drawsAfter90_20to30Percent_closePairings() {
        // Mismatches draw less often by nature; the band applies to evenly matched sides
        for (String label : List.of("4v3", "3v3")) {
            Stats s = results.get(label);
            assertInBand(label + " draws after 90", s.rate(s.drawsAfter90), s.rateMargin(s.drawsAfter90),
                    DRAW_90_MIN, DRAW_90_MAX);
        }
    }

    @Test
    void neverADrawAfterPenalties() {
        // Exact, not statistical: every one of the 30,000 matches has a winner
        results.forEach((label, s) -> assertEquals(0, s.drawsAfterPenalties, label));
    }

    // --- Report -------------------------------------------------------------------

    @Test
    void committedReportMatchesThisRun() throws IOException {
        Path built = CalibrationReport.builtCsv();
        if (Boolean.getBoolean("eucup.calibration.update")) {
            CalibrationReport.publish(built);
            return;
        }
        Path committed = CalibrationReport.docsCsv();
        assertTrue(Files.exists(committed),
                committed + " is missing; run ./gradlew calibrationTest -PupdateCalibration");
        assertEquals(CalibrationReport.normalise(Files.readString(committed)),
                CalibrationReport.normalise(Files.readString(built)),
                "docs/calibration.csv is stale; run ./gradlew calibrationTest -PupdateCalibration");
        assertTrue(CalibrationReport.chartIsFor(Files.readString(committed)),
                "docs/calibration.svg wasn't rendered from docs/calibration.csv; run ./gradlew calibrationTest -PupdateCalibration");
    }

    private void writeCsv() throws IOException {
        List<String> rows = new ArrayList<>();
        rows.add("metric,group,n,value");
        results.forEach((label, s) -> {
            rows.add(row("favourite_win_rate", label, s.matches, s.rate(s.favouriteWins)));
            rows.add(row("draw_after_90_rate", label, s.matches, s.rate(s.drawsAfter90)));
            rows.add(row("penalties_rate", label, s.matches, s.rate(s.penalties)));
            rows.add(row("goals_per_90", label, s.matches, s.goalsPerMatch()));
        });
        byGap.forEach((gap, b) -> {
            if (b[1] >= 200) rows.add(row("home_win_rate_by_gap", String.valueOf(gap), b[1], (double) b[0] / b[1]));
        });
        int[] pooled = new int[16];
        results.values().forEach(s -> { for (int g = 0; g < pooled.length; g++) pooled[g] += s.goalsDistribution[g]; });
        int total = results.values().stream().mapToInt(s -> s.matches).sum();
        for (int g = 0; g < pooled.length; g++) {
            if (pooled[g] > 0) rows.add(row("goals_90_share", String.valueOf(g), total, (double) pooled[g] / total));
        }
        CalibrationReport.writeBuiltCsv(String.join("\n", rows) + "\n");
    }

    private static String row(String metric, String group, int n, double value) {
        return metric + "," + group + "," + n + "," + String.format(Locale.ROOT, "%.4f", value);
    }

    // --- Helpers ------------------------------------------------------------------

    private String report(String message) {
        StringBuilder sb = new StringBuilder(message).append("\n");
        results.forEach((label, s) -> sb.append(String.format(Locale.ROOT,
                "  %s: favourite %s, draws@90 %s, goals/90 %.2f, ET %s, pens %s%n", label,
                pct(s.rate(s.favouriteWins)), pct(s.rate(s.drawsAfter90)), s.goalsPerMatch(),
                pct(s.rate(s.extraTime)), pct(s.rate(s.penalties)))));
        return sb.toString();
    }

    private void assertInBand(String what, double value, double margin, double min, double max) {
        String detail = String.format(Locale.ROOT, "%s = %.4f (noise margin ±%.4f), band [%.2f, %.2f]",
                what, value, margin, min, max);
        System.out.println("calibration: " + detail);
        assertTrue(value >= min && value <= max, report(detail));
    }

    private static String pct(double rate) {
        return String.format(Locale.ROOT, "%.1f%%", rate * 100);
    }

    private static double average(Squad squad) {
        return squad.players().stream().mapToInt(Player::getOverallRating).average().orElse(0);
    }

    private static int[] goalsUpTo90(MatchResult r) {
        int[] goals = new int[2];
        for (MatchEvent e : r.events()) {
            if (e.getEventType() == EventType.GOAL && e.getMinute() <= 90) {
                goals[e.getPlayerId() < 200 ? 0 : 1]++;
            }
        }
        return goals;
    }
}
