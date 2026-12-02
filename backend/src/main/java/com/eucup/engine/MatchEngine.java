package com.eucup.engine;

import com.eucup.model.MatchEvent;
import com.eucup.model.Player;
import com.eucup.model.enums.EventType;
import com.eucup.model.enums.Position;

import java.util.*;
import java.util.random.RandomGenerator;

/**
 * Simulates one knockout match. All randomness comes from the injected generator, so the
 * same seed and squads always produce the same match.
 */
public class MatchEngine {

    // Tuned against MatchEngineCalibrationTest; see .specs/decisions/0002-stochastic-testing.md
    static final double HOME_ADVANTAGE = 7;          // added to the home side's strength
    static final double BASE_GOAL_CHANCE = 0.16;     // per attacking event, before the stat difference
    static final double GOAL_CHANCE_PER_POINT = 0.004;

    static final double YELLOW_CARD_CHANCE = 0.15;   // per foul
    static final double STRAIGHT_RED_CHANCE = 0.005; // per foul

    private final RandomGenerator random;

    public MatchEngine(RandomGenerator random) {
        this.random = random;
    }

    public record Squad(Long clubId, String clubName, List<Player> players) {}

    public record MatchResult(int homeScore, int awayScore, boolean hasExtraTime,
                              boolean hasPenalties, List<MatchEvent> events) {}

    /** Per-match state: score, bookings and who is still on the pitch. */
    private static final class State {
        final Squad home;
        final Squad away;
        final List<Player> homeOnPitch;
        final List<Player> awayOnPitch;
        final Map<Player, Integer> yellows = new IdentityHashMap<>();
        int homeScore;
        int awayScore;

        State(Squad home, Squad away) {
            this.home = home;
            this.away = away;
            this.homeOnPitch = new ArrayList<>(home.players());
            this.awayOnPitch = new ArrayList<>(away.players());
        }

        List<Player> onPitch(Squad squad) {
            return squad == home ? homeOnPitch : awayOnPitch;
        }

        String score() {
            return home.clubName() + " " + homeScore + " - " + awayScore + " " + away.clubName();
        }
    }

    /**
     * Simulate a full match. Always produces a winner (extra time + penalties if needed).
     */
    public MatchResult simulate(Long matchId, Squad home, Squad away) {
        List<MatchEvent> events = new ArrayList<>();
        State state = new State(home, away);

        double homeStrength = calculateStrength(home.players()) + HOME_ADVANTAGE;
        double awayStrength = calculateStrength(away.players());

        // Kick-off
        events.add(buildEvent(matchId, 0, EventType.KICK_OFF, null, null,
                "⚽ Kick-off! " + home.clubName() + " vs " + away.clubName()));

        // First half (1-45)
        simulatePeriod(matchId, events, state, homeStrength, awayStrength, 1, 45);

        // Half-time
        events.add(buildEvent(matchId, 45, EventType.HALF_TIME, null, null,
                "🕐 Half-time: " + state.score()));

        // Second half (46-90)
        simulatePeriod(matchId, events, state, homeStrength, awayStrength, 46, 90);

        boolean hasExtraTime = false;
        boolean hasPenalties = false;

        if (state.homeScore == state.awayScore) {
            // Extra time
            hasExtraTime = true;
            events.add(buildEvent(matchId, 90, EventType.EXTRA_TIME_START, null, null,
                    "⏱️ Scores level! Extra time begins."));

            simulatePeriod(matchId, events, state, homeStrength * 0.9, awayStrength * 0.9, 91, 120);
        }

        if (state.homeScore == state.awayScore) {
            // Penalties
            hasPenalties = true;
            int[] penResult = simulatePenalties(matchId, events, state);
            state.homeScore += penResult[0];
            state.awayScore += penResult[1];
        }

        // Full-time
        events.add(buildEvent(matchId, hasExtraTime ? 120 : 90, EventType.FULL_TIME, null, null,
                "🏁 Full-time: " + state.score()));

        return new MatchResult(state.homeScore, state.awayScore, hasExtraTime, hasPenalties, events);
    }

    private void simulatePeriod(Long matchId, List<MatchEvent> events, State state,
                                double homeStrength, double awayStrength, int startMin, int endMin) {
        for (int minute = startMin; minute <= endMin; minute++) {
            // ~30% chance of an event per minute
            if (random.nextDouble() > 0.30) continue;

            double totalStrength = homeStrength + awayStrength;
            // Better team gets more attacking events
            boolean isHomeEvent = random.nextDouble() < (homeStrength / totalStrength);
            Squad attacking = isHomeEvent ? state.home : state.away;
            Squad defending = isHomeEvent ? state.away : state.home;
            List<Player> attackers = state.onPitch(attacking);
            List<Player> defenders = state.onPitch(defending);

            EventType eventType = rollEventType(attackers, defenders);

            switch (eventType) {
                case GOAL -> {
                    Player scorer = selectPlayer(attackers, true);
                    Player assist = selectAssist(attackers, scorer);
                    if (isHomeEvent) state.homeScore++;
                    else state.awayScore++;
                    events.add(buildEvent(matchId, minute, EventType.GOAL, scorer.getId(),
                            assist != null ? assist.getId() : null,
                            "⚽ " + minute + "' — GOAL! " + scorer.getFullName() + " (" + attacking.clubName() + ") scores! " +
                                    state.score()));
                }
                case SHOT_SAVED -> {
                    Player shooter = selectPlayer(attackers, true);
                    Player gk = getGoalkeeper(defenders);
                    events.add(buildEvent(matchId, minute, EventType.SHOT_SAVED, gk.getId(), shooter.getId(),
                            "🧤 " + minute + "' — Great save by " + gk.getFullName() + " (" + defending.clubName() + ")! " +
                                    shooter.getFullName() + " (" + attacking.clubName() + ")'s effort denied."));
                }
                case SHOT_MISSED -> {
                    Player shooter = selectPlayer(attackers, true);
                    events.add(buildEvent(matchId, minute, EventType.SHOT_MISSED, shooter.getId(), null,
                            "💨 " + minute + "' — " + shooter.getFullName() + " (" + attacking.clubName() + ") fires wide!"));
                }
                case FOUL -> {
                    Player fouler = selectPlayer(defenders, false);
                    events.add(buildEvent(matchId, minute, EventType.FOUL, fouler.getId(), null,
                            "⚠️ " + minute + "' — Foul by " + fouler.getFullName() + " (" + defending.clubName() + ")"));
                    bookFoul(matchId, events, state, defenders, fouler, minute);
                }
                case INJURY -> {
                    Player injured = selectPlayer(attackers, false);
                    events.add(buildEvent(matchId, minute, EventType.INJURY, injured.getId(), null,
                            "🤕 " + minute + "' — " + injured.getFullName() + " goes down injured. Will miss the next round."));
                }
                default -> {}
            }
        }
    }

    /**
     * Card for a foul: a small chance of a straight red, otherwise a chance of a yellow.
     * A second yellow is a red. A sent-off player leaves the pitch for the rest of the match.
     */
    private void bookFoul(Long matchId, List<MatchEvent> events, State state,
                          List<Player> onPitch, Player fouler, int minute) {
        if (random.nextDouble() < STRAIGHT_RED_CHANCE) {
            events.add(buildEvent(matchId, minute, EventType.RED_CARD, fouler.getId(), null,
                    "🟥 " + minute + "' — " + fouler.getFullName() + " is shown a straight red! Sent off!"));
            onPitch.remove(fouler);
            return;
        }
        if (random.nextDouble() >= YELLOW_CARD_CHANCE) return;

        int yellows = state.yellows.merge(fouler, 1, Integer::sum);
        if (yellows == 1) {
            events.add(buildEvent(matchId, minute, EventType.YELLOW_CARD, fouler.getId(), null,
                    "🟨 " + minute + "' — " + fouler.getFullName() + " is booked."));
        } else {
            events.add(buildEvent(matchId, minute, EventType.YELLOW_CARD, fouler.getId(), null,
                    "🟨 " + minute + "' — " + fouler.getFullName() + " is booked again."));
            events.add(buildEvent(matchId, minute, EventType.RED_CARD, fouler.getId(), null,
                    "🟥 " + minute + "' — " + fouler.getFullName() + " receives a second yellow! Sent off!"));
            onPitch.remove(fouler);
        }
    }

    private EventType rollEventType(List<Player> attackers, List<Player> defenders) {
        double roll = random.nextDouble();
        double attackPower = attackers.stream().mapToInt(Player::getShooting).average().orElse(50);
        double defencePower = defenders.stream().mapToInt(Player::getDefending).average().orElse(50);

        // Stronger differential — better teams score significantly more
        double goalChance = BASE_GOAL_CHANCE + (attackPower - defencePower) * GOAL_CHANCE_PER_POINT;
        goalChance = Math.max(0.05, Math.min(0.22, goalChance));

        double saveChance = goalChance * 0.8;
        double missChance = goalChance * 0.6;
        double foulChance = 0.06;
        double injuryChance = 0.01;

        if (roll < goalChance) return EventType.GOAL;
        roll -= goalChance;
        if (roll < saveChance) return EventType.SHOT_SAVED;
        roll -= saveChance;
        if (roll < missChance) return EventType.SHOT_MISSED;
        roll -= missChance;
        if (roll < foulChance) return EventType.FOUL;
        roll -= foulChance;
        if (roll < injuryChance) return EventType.INJURY;

        return EventType.SHOT_MISSED; // fallback — a shot that goes wide
    }

    private int[] simulatePenalties(Long matchId, List<MatchEvent> events, State state) {
        Squad home = state.home;
        Squad away = state.away;
        int homePens = 0, awayPens = 0;
        // Only players still on the pitch take penalties
        List<Player> homeTakers = getPenaltyTakers(state.homeOnPitch);
        List<Player> awayTakers = getPenaltyTakers(state.awayOnPitch);
        Player homeGk = getGoalkeeper(state.homeOnPitch);
        Player awayGk = getGoalkeeper(state.awayOnPitch);

        events.add(buildEvent(matchId, 120, EventType.PENALTY, null, null,
                "🎯 Penalty shootout begins!"));

        // 5 rounds, then sudden death. Every kick is its own event.
        int[] pens = new int[2];
        for (int round = 0; round < 5 || pens[0] == pens[1]; round++) {
            if (round == 5) {
                events.add(buildEvent(matchId, 121 + round, EventType.PENALTY, null, null,
                        "🎯 Level after five each — sudden death!"));
            }
            kick(matchId, events, home, homeTakers.get(round % homeTakers.size()), awayGk, pens, 0, round);
            kick(matchId, events, away, awayTakers.get(round % awayTakers.size()), homeGk, pens, 1, round);

            // Check if mathematically decided within the first five rounds
            int remaining = 4 - round;
            if (round < 5 && (pens[0] > pens[1] + remaining || pens[1] > pens[0] + remaining)) break;
        }

        return pens;
    }

    /** One shootout kick; {@code side} 0 = home, 1 = away. Shootout minutes are 121, 122, … */
    private void kick(Long matchId, List<MatchEvent> events, Squad team, Player taker, Player gk,
                      int[] pens, int side, int round) {
        boolean scored = takePenalty(taker, gk);
        if (scored) pens[side]++;
        String tally = " (" + pens[0] + "-" + pens[1] + ")";
        events.add(buildEvent(matchId, 121 + round, EventType.PENALTY, taker.getId(), null,
                scored
                        ? "✅ " + team.clubName() + " — " + taker.getFullName() + " scores!" + tally
                        : "❌ " + team.clubName() + " — " + taker.getFullName() + " misses!" + tally));
    }

    private boolean takePenalty(Player taker, Player gk) {
        double scoreChance = 0.5 + (taker.getShooting() - gk.getDefending()) * 0.005;
        scoreChance = Math.max(0.4, Math.min(0.9, scoreChance));
        return random.nextDouble() < scoreChance;
    }

    private double calculateStrength(List<Player> players) {
        return players.stream()
                .mapToInt(Player::getOverallRating)
                .average()
                .orElse(50.0);
    }

    private Player selectPlayer(List<Player> players, boolean preferAttackers) {
        if (preferAttackers) {
            List<Player> attackers = players.stream()
                    .filter(p -> p.getPosition() == Position.ST || p.getPosition() == Position.LW ||
                            p.getPosition() == Position.RW || p.getPosition() == Position.CAM)
                    .toList();
            if (!attackers.isEmpty()) {
                // Weighted by shooting
                return weightedSelect(attackers, Player::getShooting);
            }
        }
        return players.get(random.nextInt(players.size()));
    }

    private Player selectAssist(List<Player> players, Player scorer) {
        List<Player> others = players.stream()
                .filter(p -> p != scorer)
                .toList();
        if (others.isEmpty() || random.nextDouble() < 0.2) return null; // 20% unassisted
        return weightedSelect(others, Player::getPassing);
    }

    private Player getGoalkeeper(List<Player> players) {
        return players.stream()
                .filter(p -> p.getPosition() == Position.GK)
                .findFirst()
                .orElse(players.get(0));
    }

    private List<Player> getPenaltyTakers(List<Player> players) {
        return players.stream()
                .sorted(Comparator.comparingInt(Player::getShooting).reversed())
                .limit(5)
                .toList();
    }

    private Player weightedSelect(List<Player> players, java.util.function.ToIntFunction<Player> statGetter) {
        int totalStat = players.stream().mapToInt(statGetter).sum();
        if (totalStat == 0) return players.get(random.nextInt(players.size()));

        int roll = random.nextInt(totalStat);
        int cumulative = 0;
        for (Player p : players) {
            cumulative += statGetter.applyAsInt(p);
            if (roll < cumulative) return p;
        }
        return players.get(players.size() - 1);
    }

    private MatchEvent buildEvent(Long matchId, int minute, EventType type,
                                  Long playerId, Long assistPlayerId, String description) {
        return MatchEvent.builder()
                .matchId(matchId)
                .minute(minute)
                .eventType(type)
                .playerId(playerId)
                .assistPlayerId(assistPlayerId)
                .description(description)
                .build();
    }
}
