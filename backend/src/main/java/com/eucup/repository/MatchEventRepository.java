package com.eucup.repository;

import com.eucup.model.MatchEvent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface MatchEventRepository extends JpaRepository<MatchEvent, Long> {
    /** Events in the order the engine produced them (minutes alone misorder full-time and a shootout). */
    List<MatchEvent> findByMatchIdOrderByIdAsc(Long matchId);
}
