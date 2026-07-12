package com.eucup.controller;

import com.eucup.model.MatchEvent;
import com.eucup.model.Player;
import com.eucup.model.enums.EventType;
import com.eucup.repository.MatchEventRepository;
import com.eucup.repository.MatchRepository;
import com.eucup.repository.PlayerRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.*;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/tournaments/{tournamentId}/stats")
@RequiredArgsConstructor
public class StatsController {

    private final MatchRepository matchRepository;
    private final MatchEventRepository matchEventRepository;
    private final PlayerRepository playerRepository;

    @GetMapping
    public Map<String, Object> getTournamentStats(@PathVariable Long tournamentId) {
        // Get all match IDs for this tournament
        List<Long> matchIds = matchRepository.findByTournamentId(tournamentId).stream()
                .filter(m -> m.getStatus().name().equals("COMPLETED"))
                .map(m -> m.getId())
                .toList();

        // Get all events for these matches
        List<MatchEvent> allEvents = new ArrayList<>();
        for (Long matchId : matchIds) {
            allEvents.addAll(matchEventRepository.findByMatchIdOrderByMinuteAsc(matchId));
        }

        // Top scorers
        Map<Long, Integer> goalCounts = new HashMap<>();
        Map<Long, Integer> assistCounts = new HashMap<>();
        Map<Long, Integer> yellowCounts = new HashMap<>();
        Map<Long, Integer> redCounts = new HashMap<>();

        for (MatchEvent event : allEvents) {
            if (event.getPlayerId() == null) continue;

            switch (event.getEventType()) {
                case GOAL -> goalCounts.merge(event.getPlayerId(), 1, Integer::sum);
                case YELLOW_CARD -> yellowCounts.merge(event.getPlayerId(), 1, Integer::sum);
                case RED_CARD -> redCounts.merge(event.getPlayerId(), 1, Integer::sum);
                default -> {}
            }

            if (event.getEventType() == EventType.GOAL && event.getAssistPlayerId() != null) {
                assistCounts.merge(event.getAssistPlayerId(), 1, Integer::sum);
            }
        }

        // Build leaderboards
        List<Map<String, Object>> topScorers = buildLeaderboard(goalCounts, 10);
        List<Map<String, Object>> topAssisters = buildLeaderboard(assistCounts, 10);
        List<Map<String, Object>> topYellows = buildLeaderboard(yellowCounts, 10);
        List<Map<String, Object>> topReds = buildLeaderboard(redCounts, 5);

        // Tournament totals
        long totalGoals = allEvents.stream().filter(e -> e.getEventType() == EventType.GOAL).count();
        long totalYellows = allEvents.stream().filter(e -> e.getEventType() == EventType.YELLOW_CARD).count();
        long totalReds = allEvents.stream().filter(e -> e.getEventType() == EventType.RED_CARD).count();
        long totalMatches = matchIds.size();

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("totalMatches", totalMatches);
        result.put("totalGoals", totalGoals);
        result.put("totalYellowCards", totalYellows);
        result.put("totalRedCards", totalReds);
        result.put("goalsPerMatch", totalMatches > 0 ? Math.round((double) totalGoals / totalMatches * 10.0) / 10.0 : 0);
        result.put("topScorers", topScorers);
        result.put("topAssisters", topAssisters);
        result.put("mostYellowCards", topYellows);
        result.put("mostRedCards", topReds);

        return result;
    }

    private List<Map<String, Object>> buildLeaderboard(Map<Long, Integer> counts, int limit) {
        return counts.entrySet().stream()
                .sorted(Map.Entry.<Long, Integer>comparingByValue().reversed())
                .limit(limit)
                .map(entry -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    Player player = playerRepository.findById(entry.getKey()).orElse(null);
                    if (player != null) {
                        row.put("playerId", player.getId());
                        row.put("name", player.getFirstName() + " " + player.getLastName());
                        row.put("position", player.getPosition().name());
                        row.put("clubId", player.getClubId());
                        row.put("count", entry.getValue());
                    }
                    return row;
                })
                .filter(m -> !m.isEmpty())
                .collect(Collectors.toList());
    }
}
