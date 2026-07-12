package com.eucup.engine;

import com.eucup.model.MatchEvent;
import com.eucup.model.Player;
import com.eucup.model.enums.EventType;
import com.eucup.model.enums.Position;
import org.springframework.stereotype.Component;

import java.util.*;

@Component
public class MatchEngine {

    private final Random random = new Random();

    public record Squad(Long clubId, String clubName, List<Player> players) {}

    public record MatchResult(int homeScore, int awayScore, boolean hasExtraTime,
                              boolean hasPenalties, List<MatchEvent> events) {}

    /**
     * Simulate a full match. Always produces a winner (extra time + penalties if needed).
     */
    public MatchResult simulate(Long matchId, Squad home, Squad away) {
        List<MatchEvent> events = new ArrayList<>();
        int homeScore = 0;
        int awayScore = 0;

        double homeStrength = calculateStrength(home.players()) + 3; // home advantage
        double awayStrength = calculateStrength(away.players());

        // Kick-off
        events.add(buildEvent(matchId, 0, EventType.KICK_OFF, null, null,
                "⚽ Kick-off! " + home.clubName() + " vs " + away.clubName()));

        // First half (1-45)
        int[] firstHalf = simulateHalf(matchId, events, home, away, homeStrength, awayStrength, 1, 45, homeScore, awayScore);
        homeScore = firstHalf[0];
        awayScore = firstHalf[1];

        // Half-time
        events.add(buildEvent(matchId, 45, EventType.HALF_TIME, null, null,
                "🕐 Half-time: " + home.clubName() + " " + homeScore + " - " + awayScore + " " + away.clubName()));

        // Second half (46-90)
        int[] secondHalf = simulateHalf(matchId, events, home, away, homeStrength, awayStrength, 46, 90, homeScore, awayScore);
        homeScore = secondHalf[0];
        awayScore = secondHalf[1];

        boolean hasExtraTime = false;
        boolean hasPenalties = false;

        if (homeScore == awayScore) {
            // Extra time
            hasExtraTime = true;
            events.add(buildEvent(matchId, 90, EventType.EXTRA_TIME_START, null, null,
                    "⏱️ Scores level! Extra time begins."));

            int[] et = simulateHalf(matchId, events, home, away, homeStrength * 0.9, awayStrength * 0.9, 91, 120, homeScore, awayScore);
            homeScore = et[0];
            awayScore = et[1];
        }

        if (homeScore == awayScore) {
            // Penalties
            hasPenalties = true;
            int[] penResult = simulatePenalties(matchId, events, home, away);
            homeScore += penResult[0];
            awayScore += penResult[1];
        }

        // Full-time
        events.add(buildEvent(matchId, hasExtraTime ? 120 : 90, EventType.FULL_TIME, null, null,
                "🏁 Full-time: " + home.clubName() + " " + homeScore + " - " + awayScore + " " + away.clubName()));

        return new MatchResult(homeScore, awayScore, hasExtraTime, hasPenalties, events);
    }

    private int[] simulateHalf(Long matchId, List<MatchEvent> events, Squad home, Squad away,
                               double homeStrength, double awayStrength,
                               int startMin, int endMin, int homeScore, int awayScore) {
        for (int minute = startMin; minute <= endMin; minute++) {
            // ~30% chance of an event per minute
            if (random.nextDouble() > 0.30) continue;

            double totalStrength = homeStrength + awayStrength;
            // Better team gets more attacking events
            boolean isHomeEvent = random.nextDouble() < (homeStrength / totalStrength);
            Squad attacking = isHomeEvent ? home : away;
            Squad defending = isHomeEvent ? away : home;

            EventType eventType = rollEventType(attacking, defending);

            switch (eventType) {
                case GOAL -> {
                    Player scorer = selectPlayer(attacking.players(), true);
                    Player assist = selectAssist(attacking.players(), scorer);
                    if (isHomeEvent) homeScore++;
                    else awayScore++;
                    events.add(buildEvent(matchId, minute, EventType.GOAL, scorer.getId(),
                            assist != null ? assist.getId() : null,
                            "⚽ " + minute + "' — GOAL! " + scorer.getFullName() + " (" + attacking.clubName() + ") scores! " +
                                    home.clubName() + " " + homeScore + " - " + awayScore + " " + away.clubName()));
                }
                case SHOT_SAVED -> {
                    Player shooter = selectPlayer(attacking.players(), true);
                    Player gk = getGoalkeeper(defending.players());
                    events.add(buildEvent(matchId, minute, EventType.SHOT_SAVED, gk.getId(), shooter.getId(),
                            "🧤 " + minute + "' — Great save by " + gk.getFullName() + " (" + defending.clubName() + ")! " +
                                    shooter.getFullName() + " (" + attacking.clubName() + ")'s effort denied."));
                }
                case SHOT_MISSED -> {
                    Player shooter = selectPlayer(attacking.players(), true);
                    events.add(buildEvent(matchId, minute, EventType.SHOT_MISSED, shooter.getId(), null,
                            "💨 " + minute + "' — " + shooter.getFullName() + " (" + attacking.clubName() + ") fires wide!"));
                }
                case FOUL -> {
                    Player fouler = selectPlayer(defending.players(), false);
                    events.add(buildEvent(matchId, minute, EventType.FOUL, fouler.getId(), null,
                            "⚠️ " + minute + "' — Foul by " + fouler.getFullName() + " (" + defending.clubName() + ")"));

                    // 15% chance of yellow
                    if (random.nextDouble() < 0.15) {
                        events.add(buildEvent(matchId, minute, EventType.YELLOW_CARD, fouler.getId(), null,
                                "🟨 " + minute + "' — " + fouler.getFullName() + " is booked."));
                        // 3% chance straight red on top of yellow
                        if (random.nextDouble() < 0.03) {
                            events.add(buildEvent(matchId, minute, EventType.RED_CARD, fouler.getId(), null,
                                    "🟥 " + minute + "' — " + fouler.getFullName() + " receives a second yellow! Sent off!"));
                        }
                    }
                }
                case INJURY -> {
                    Player injured = selectPlayer(attacking.players(), false);
                    events.add(buildEvent(matchId, minute, EventType.INJURY, injured.getId(), null,
                            "🤕 " + minute + "' — " + injured.getFullName() + " goes down injured. Will miss the next round."));
                }
                default -> {}
            }
        }

        return new int[]{homeScore, awayScore};
    }

    private EventType rollEventType(Squad attacking, Squad defending) {
        double roll = random.nextDouble();
        double attackPower = attacking.players().stream().mapToInt(Player::getShooting).average().orElse(50);
        double defencePower = defending.players().stream().mapToInt(Player::getDefending).average().orElse(50);

        // Stronger differential — better teams score significantly more
        double goalChance = 0.12 + (attackPower - defencePower) * 0.004;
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

    private int[] simulatePenalties(Long matchId, List<MatchEvent> events, Squad home, Squad away) {
        int homePens = 0, awayPens = 0;
        List<Player> homeTakers = getPenaltyTakers(home.players());
        List<Player> awayTakers = getPenaltyTakers(away.players());

        events.add(buildEvent(matchId, 120, EventType.PENALTY, null, null,
                "🎯 Penalty shootout begins!"));

        // 5 rounds
        for (int i = 0; i < 5; i++) {
            if (takePenalty(homeTakers.get(i % homeTakers.size()), getGoalkeeper(away.players()))) {
                homePens++;
                events.add(buildEvent(matchId, 121 + i, EventType.PENALTY, homeTakers.get(i % homeTakers.size()).getId(), null,
                        "✅ " + home.clubName() + " — " + homeTakers.get(i % homeTakers.size()).getFullName() + " scores! (" + homePens + "-" + awayPens + ")"));
            } else {
                events.add(buildEvent(matchId, 121 + i, EventType.PENALTY, homeTakers.get(i % homeTakers.size()).getId(), null,
                        "❌ " + home.clubName() + " — " + homeTakers.get(i % homeTakers.size()).getFullName() + " misses! (" + homePens + "-" + awayPens + ")"));
            }

            if (takePenalty(awayTakers.get(i % awayTakers.size()), getGoalkeeper(home.players()))) {
                awayPens++;
                events.add(buildEvent(matchId, 121 + i, EventType.PENALTY, awayTakers.get(i % awayTakers.size()).getId(), null,
                        "✅ " + away.clubName() + " — " + awayTakers.get(i % awayTakers.size()).getFullName() + " scores! (" + homePens + "-" + awayPens + ")"));
            } else {
                events.add(buildEvent(matchId, 121 + i, EventType.PENALTY, awayTakers.get(i % awayTakers.size()).getId(), null,
                        "❌ " + away.clubName() + " — " + awayTakers.get(i % awayTakers.size()).getFullName() + " misses! (" + homePens + "-" + awayPens + ")"));
            }

            // Check if mathematically decided
            int remaining = 4 - i;
            if (homePens > awayPens + remaining || awayPens > homePens + remaining) break;
        }

        // Sudden death
        int round = 5;
        while (homePens == awayPens) {
            int idx = round % homeTakers.size();
            boolean homeScored = takePenalty(homeTakers.get(idx), getGoalkeeper(away.players()));
            boolean awayScored = takePenalty(awayTakers.get(idx), getGoalkeeper(home.players()));

            if (homeScored) homePens++;
            if (awayScored) awayPens++;

            events.add(buildEvent(matchId, 121 + round, EventType.PENALTY, null, null,
                    "🎯 Sudden death round " + (round - 4) + ": " + home.clubName() + " " + homePens + " - " + awayPens + " " + away.clubName()));
            round++;
        }

        return new int[]{homePens, awayPens};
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
                .filter(p -> !p.getId().equals(scorer.getId()))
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
