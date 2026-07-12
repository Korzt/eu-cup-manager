package com.eucup.repository;

import com.eucup.model.Transfer;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface TransferRepository extends JpaRepository<Transfer, Long> {

    List<Transfer> findByTournamentId(Long tournamentId);

    @Query("SELECT t FROM Transfer t WHERE t.tournamentId = :tournamentId AND " +
           "(t.fromClubId = :clubId OR t.toClubId = :clubId) ORDER BY t.createdAt DESC")
    List<Transfer> findByClubId(@Param("tournamentId") Long tournamentId,
                                @Param("clubId") Long clubId);
}
