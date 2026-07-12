package com.eucup.repository;

import com.eucup.model.Tournament;
import com.eucup.model.enums.TournamentStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface TournamentRepository extends JpaRepository<Tournament, Long> {
    Optional<Tournament> findByStatus(TournamentStatus status);
}
