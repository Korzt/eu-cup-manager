package com.eucup.service;

import com.eucup.model.*;
import com.eucup.model.enums.*;
import com.eucup.repository.*;
import com.eucup.seed.TeamGenerator;
import com.eucup.seed.TeamGenerator.GeneratedTeam;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class TournamentService {

    private final TournamentRepository tournamentRepository;
    private final ClubRepository clubRepository;
    private final PlayerRepository playerRepository;
    private final MatchRepository matchRepository;
    private final TeamGenerator teamGenerator;

    @Transactional
    public Tournament createTournament(String name, Long userClubIndex) {
        // Create tournament
        Tournament tournament = Tournament.builder()
                .name(name)
                .currentRound(TournamentRound.R32)
                .status(TournamentStatus.IN_PROGRESS)
                .transferWindowOpen(false)
                .build();
        tournament = tournamentRepository.save(tournament);

        // Generate 32 teams with players
        List<GeneratedTeam> teams = teamGenerator.generateAllTeams(tournament.getId());

        List<Club> savedClubs = new ArrayList<>();
        for (int i = 0; i < teams.size(); i++) {
            GeneratedTeam gt = teams.get(i);
            Club club = gt.club();

            // Set user-managed club
            if (i == (userClubIndex != null ? userClubIndex.intValue() : 0)) {
                club.setUserManaged(true);
            }

            club = clubRepository.save(club);
            savedClubs.add(club);

            // Save players with club ID
            for (Player player : gt.players()) {
                player.setClubId(club.getId());
                playerRepository.save(player);
            }

            // Auto-select best starting XI for this club
            autoSelectStartingXI(club.getId());
        }

        // Generate R32 bracket (random draw)
        generateBracket(tournament.getId(), savedClubs);

        // Open transfer window before first match
        tournament.setTransferWindowOpen(true);
        tournament = tournamentRepository.save(tournament);

        return tournament;
    }

    private void generateBracket(Long tournamentId, List<Club> clubs) {
        List<Club> shuffled = new ArrayList<>(clubs);
        Collections.shuffle(shuffled);

        for (int i = 0; i < shuffled.size(); i += 2) {
            Match match = Match.builder()
                    .tournamentId(tournamentId)
                    .homeClubId(shuffled.get(i).getId())
                    .awayClubId(shuffled.get(i + 1).getId())
                    .round(TournamentRound.R32)
                    .status(MatchStatus.SCHEDULED)
                    .build();
            matchRepository.save(match);
        }
    }

    /**
     * Auto-selects the best starting XI for a club based on a default 4-3-3 formation.
     * Picks the highest-rated available player for each position.
     */
    private void autoSelectStartingXI(Long clubId) {
        List<Player> squad = playerRepository.findByClubId(clubId);

        // 4-3-3 positions needed
        Position[] needed = {
                Position.GK,
                Position.CB, Position.CB, Position.LB, Position.RB,
                Position.CM, Position.CM, Position.CM,
                Position.LW, Position.ST, Position.RW
        };

        Set<Long> used = new HashSet<>();

        for (Position pos : needed) {
            // Find best unused player at this position
            Player best = squad.stream()
                    .filter(p -> p.getPosition() == pos && !used.contains(p.getId()))
                    .max(Comparator.comparingInt(Player::getOverallRating))
                    .orElse(null);

            // If no player at exact position, pick best unused player overall
            if (best == null) {
                best = squad.stream()
                        .filter(p -> !used.contains(p.getId()))
                        .max(Comparator.comparingInt(Player::getOverallRating))
                        .orElse(null);
            }

            if (best != null) {
                best.setStarting(true);
                best.setStartingPosition(pos.name());
                used.add(best.getId());
                playerRepository.save(best);
            }
        }
    }

    public Tournament getTournament(Long id) {
        return tournamentRepository.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Tournament not found: " + id));
    }

    public List<Match> getBracket(Long tournamentId) {
        return matchRepository.findByTournamentId(tournamentId);
    }

    @Transactional
    public void advanceRound(Long tournamentId) {
        Tournament tournament = getTournament(tournamentId);
        TournamentRound currentRound = tournament.getCurrentRound();

        // Verify all matches in current round are complete
        List<Match> roundMatches = matchRepository.findByTournamentIdAndRound(tournamentId, currentRound);
        boolean allComplete = roundMatches.stream()
                .allMatch(m -> m.getStatus() == MatchStatus.COMPLETED);
        if (!allComplete) {
            throw new IllegalStateException("Cannot advance — not all matches in " + currentRound + " are complete");
        }

        TournamentRound nextRound = currentRound.next();
        if (nextRound == null) {
            // Tournament is over — determine winner from final
            Match finalMatch = roundMatches.get(0);
            tournament.setStatus(TournamentStatus.COMPLETED);
            tournament.setWinnerId(finalMatch.getWinnerId());
            tournament.setTransferWindowOpen(false);
        } else {
            // Create next round fixtures from winners
            List<Long> winners = roundMatches.stream()
                    .map(Match::getWinnerId)
                    .collect(Collectors.toList());

            for (int i = 0; i < winners.size(); i += 2) {
                Match match = Match.builder()
                        .tournamentId(tournamentId)
                        .homeClubId(winners.get(i))
                        .awayClubId(winners.get(i + 1))
                        .round(nextRound)
                        .status(MatchStatus.SCHEDULED)
                        .build();
                matchRepository.save(match);
            }

            tournament.setCurrentRound(nextRound);
            tournament.setTransferWindowOpen(true);

            // Clear injuries and suspensions
            clearPlayerIssues(tournamentId);
        }

        tournamentRepository.save(tournament);
    }

    private void clearPlayerIssues(Long tournamentId) {
        List<Club> clubs = clubRepository.findByTournamentId(tournamentId);
        for (Club club : clubs) {
            List<Player> players = playerRepository.findByClubId(club.getId());
            for (Player player : players) {
                if (player.getStatus() == PlayerStatus.INJURED || player.getStatus() == PlayerStatus.SUSPENDED) {
                    player.setStatus(PlayerStatus.AVAILABLE);
                    playerRepository.save(player);
                }
            }
        }
    }
}
