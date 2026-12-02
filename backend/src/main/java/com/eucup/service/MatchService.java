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

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.NoSuchElementException;

@Service
@RequiredArgsConstructor
public class MatchService {

    private final MatchRepository matchRepository;
    private final MatchEventRepository matchEventRepository;
    private final PlayerRepository playerRepository;
    private final ClubRepository clubRepository;
    private final TournamentRepository tournamentRepository;

    public Match getMatch(Long id) {
        return matchRepository.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Match not found: " + id));
    }

    public List<Match> getMatchesByRound(Long tournamentId, TournamentRound round) {
        return matchRepository.findByTournamentIdAndRound(tournamentId, round);
    }

    public List<MatchEvent> getMatchEvents(Long matchId) {
        return matchEventRepository.findByMatchIdOrderByIdAsc(matchId);
    }

    /**
     * Kick off a match: simulate it once, store the result and the kick-off time. Idempotent:
     * a match that has already been played returns its stored result. The row lock makes two
     * concurrent kickoffs (double click, two pods) simulate it once.
     */
    @Transactional
    public Match kickoff(Long matchId) {
        Match match = matchRepository.findByIdForUpdate(matchId)
                .orElseThrow(() -> new NoSuchElementException("Match not found: " + matchId));
        if (match.getStatus() == MatchStatus.COMPLETED) return match;

        // Close transfer window when match starts
        closeTransferWindow(match.getTournamentId());

        // Postgres stores microseconds: truncate so the response matches what a later read returns
        match.setKickedOffAt(Instant.now().truncatedTo(ChronoUnit.MICROS));
        saveMatchResult(match, runSimulation(match));
        return match;
    }

    /**
     * Simulate a match instantly (for AI matches). Idempotent, like kickoff.
     */
    @Transactional
    public Match simulateInstant(Long matchId) {
        Match match = matchRepository.findByIdForUpdate(matchId)
                .orElseThrow(() -> new NoSuchElementException("Match not found: " + matchId));
        if (match.getStatus() == MatchStatus.COMPLETED) return match;

        saveMatchResult(match, runSimulation(match));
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
}
