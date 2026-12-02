package com.eucup.service;

import com.eucup.engine.MatchEngine;
import com.eucup.engine.MatchEngine.MatchResult;
import com.eucup.engine.MatchEngine.Squad;
import com.eucup.model.*;
import com.eucup.model.enums.MatchStatus;
import com.eucup.model.enums.PlayerStatus;
import com.eucup.model.enums.EventType;
import com.eucup.model.enums.TournamentRound;
import com.eucup.random.SeedSource;
import com.eucup.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Service
@RequiredArgsConstructor
public class MatchService {

    private final MatchRepository matchRepository;
    private final MatchEventRepository matchEventRepository;
    private final PlayerRepository playerRepository;
    private final ClubRepository clubRepository;
    private final TournamentRepository tournamentRepository;

    private final ExecutorService executor = Executors.newCachedThreadPool();

    public Match getMatch(Long id) {
        return matchRepository.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Match not found: " + id));
    }

    public List<Match> getMatchesByRound(Long tournamentId, TournamentRound round) {
        return matchRepository.findByTournamentIdAndRound(tournamentId, round);
    }

    public List<MatchEvent> getMatchEvents(Long matchId) {
        return matchEventRepository.findByMatchIdOrderByMinuteAsc(matchId);
    }

    /**
     * Simulate a match and stream events via SSE over ~60 seconds.
     */
    public SseEmitter simulateAndStream(Long matchId) {
        SseEmitter emitter = new SseEmitter(120_000L); // 2 min timeout

        Match match = getMatch(matchId);

        // Close transfer window when match starts
        closeTransferWindow(match.getTournamentId());

        MatchResult result = runSimulation(match);

        // Save result
        saveMatchResult(match, result);

        // Stream events with timing
        executor.execute(() -> {
            try {
                long totalDurationMs = 60_000L; // 60 seconds
                int maxMinute = result.hasExtraTime() ? 120 : 90;
                long startTime = System.currentTimeMillis();

                for (MatchEvent event : result.events()) {
                    // Calculate when this event should be delivered
                    long targetMs = (long) ((double) event.getMinute() / maxMinute * totalDurationMs);
                    long elapsed = System.currentTimeMillis() - startTime;
                    long sleepMs = targetMs - elapsed;
                    
                    if (sleepMs > 0) {
                        Thread.sleep(sleepMs);
                    }

                    emitter.send(SseEmitter.event()
                            .name("match-event")
                            .data(eventToMap(event)));
                }

                Map<String, Object> endData = new HashMap<>();
                endData.put("homeScore", result.homeScore());
                endData.put("awayScore", result.awayScore());
                endData.put("hasExtraTime", result.hasExtraTime());
                endData.put("hasPenalties", result.hasPenalties());
                emitter.send(SseEmitter.event()
                        .name("match-end")
                        .data(endData));
                emitter.complete();
            } catch (Exception e) {
                emitter.completeWithError(e);
            }
        });

        return emitter;
    }

    /**
     * Simulate a match instantly (for AI matches). Returns the result.
     */
    @Transactional
    public Match simulateInstant(Long matchId) {
        Match match = getMatch(matchId);
        MatchResult result = runSimulation(match);
        saveMatchResult(match, result);
        return match;
    }

    /**
     * Simulate all remaining (non-user) matches in the current round.
     */
    @Transactional
    public void simulateRemainingMatches(Long tournamentId, TournamentRound round, Long userClubId) {
        List<Match> scheduledMatches = matchRepository.findByTournamentRoundAndStatus(
                tournamentId, round, MatchStatus.SCHEDULED);

        for (Match match : scheduledMatches) {
            // Skip user's match
            if (match.getHomeClubId().equals(userClubId) || match.getAwayClubId().equals(userClubId)) {
                continue;
            }
            simulateInstant(match.getId());
        }
    }

    private MatchResult runSimulation(Match match) {
        Club homeClub = clubRepository.findById(match.getHomeClubId())
                .orElseThrow(() -> new NoSuchElementException("Home club not found"));
        Club awayClub = clubRepository.findById(match.getAwayClubId())
                .orElseThrow(() -> new NoSuchElementException("Away club not found"));

        List<Player> homePlayers = getMatchPlayers(homeClub);
        List<Player> awayPlayers = getMatchPlayers(awayClub);

        Squad homeSquad = new Squad(homeClub.getId(), homeClub.getName(), homePlayers);
        Squad awaySquad = new Squad(awayClub.getId(), awayClub.getName(), awayPlayers);

        // Each match has its own seed, derived from the tournament's: same tournament, same match
        long tournamentSeed = tournamentRepository.findById(match.getTournamentId())
                .orElseThrow(() -> new NoSuchElementException("Tournament not found"))
                .getSeed();
        MatchEngine engine = new MatchEngine(SeedSource.generator(SeedSource.derive(tournamentSeed, match.getId())));
        return engine.simulate(match.getId(), homeSquad, awaySquad);
    }

    private List<Player> getMatchPlayers(Club club) {
        List<Player> starting = playerRepository.findByClubIdAndStartingTrue(club.getId());
        if (starting.size() >= 11) return starting;

        // Auto-select best XI if not set (AI clubs)
        List<Player> allPlayers = playerRepository.findByClubId(club.getId()).stream()
                .filter(p -> p.getStatus() != PlayerStatus.INJURED && p.getStatus() != PlayerStatus.SUSPENDED)
                .sorted((a, b) -> Integer.compare(b.getOverallRating(), a.getOverallRating()))
                .limit(11)
                .toList();
        return allPlayers;
    }

    @Transactional
    private void saveMatchResult(Match match, MatchResult result) {
        match.setHomeScore(result.homeScore());
        match.setAwayScore(result.awayScore());
        match.setHasExtraTime(result.hasExtraTime());
        match.setHasPenalties(result.hasPenalties());
        match.setStatus(MatchStatus.COMPLETED);
        matchRepository.save(match);

        // Save events
        for (MatchEvent event : result.events()) {
            matchEventRepository.save(event);
        }

        // Apply injuries from match
        result.events().stream()
                .filter(e -> e.getEventType() == EventType.INJURY && e.getPlayerId() != null)
                .forEach(e -> {
                    playerRepository.findById(e.getPlayerId()).ifPresent(p -> {
                        p.setStatus(PlayerStatus.INJURED);
                        playerRepository.save(p);
                    });
                });

        // Apply red cards
        result.events().stream()
                .filter(e -> e.getEventType() == EventType.RED_CARD && e.getPlayerId() != null)
                .forEach(e -> {
                    playerRepository.findById(e.getPlayerId()).ifPresent(p -> {
                        p.setStatus(PlayerStatus.SUSPENDED);
                        playerRepository.save(p);
                    });
                });
    }

    private void closeTransferWindow(Long tournamentId) {
        tournamentRepository.findById(tournamentId).ifPresent(t -> {
            t.setTransferWindowOpen(false);
            tournamentRepository.save(t);
        });
    }

    private Map<String, Object> eventToMap(MatchEvent event) {
        Map<String, Object> map = new HashMap<>();
        map.put("minute", event.getMinute());
        map.put("eventType", event.getEventType().name());
        map.put("description", event.getDescription());
        map.put("playerId", event.getPlayerId());
        map.put("assistPlayerId", event.getAssistPlayerId());
        return map;
    }
}
