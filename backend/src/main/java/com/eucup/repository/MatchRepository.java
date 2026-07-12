package com.eucup.repository;

import com.eucup.model.Match;
import com.eucup.model.enums.MatchStatus;
import com.eucup.model.enums.TournamentRound;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface MatchRepository extends JpaRepository<Match, Long> {

    List<Match> findByTournamentIdAndRound(Long tournamentId, TournamentRound round);

    List<Match> findByTournamentId(Long tournamentId);

    List<Match> findByTournamentIdAndStatus(Long tournamentId, MatchStatus status);

    @Query("SELECT m FROM Match m WHERE m.tournamentId = :tournamentId AND m.round = :round AND m.status = :status")
    List<Match> findByTournamentRoundAndStatus(@Param("tournamentId") Long tournamentId,
                                               @Param("round") TournamentRound round,
                                               @Param("status") MatchStatus status);

    @Query("SELECT m FROM Match m WHERE m.tournamentId = :tournamentId AND " +
           "(m.homeClubId = :clubId OR m.awayClubId = :clubId)")
    List<Match> findByTournamentIdAndClubId(@Param("tournamentId") Long tournamentId,
                                            @Param("clubId") Long clubId);
}
