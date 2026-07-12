package com.eucup.repository;

import com.eucup.model.Club;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ClubRepository extends JpaRepository<Club, Long> {
    List<Club> findByTournamentId(Long tournamentId);
    Optional<Club> findByTournamentIdAndUserManagedTrue(Long tournamentId);
}
