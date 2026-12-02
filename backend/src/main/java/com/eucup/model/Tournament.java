package com.eucup.model;

import com.eucup.model.enums.TournamentRound;
import com.eucup.model.enums.TournamentStatus;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "tournaments")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Tournament {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "current_round", nullable = false, length = 10)
    private TournamentRound currentRound;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TournamentStatus status;

    @Column(name = "winner_id")
    private Long winnerId;

    /** Seed the squads, bracket and match results are generated from (see SeedSource). */
    @Column(nullable = false)
    private long seed;

    @Column(name = "transfer_window_open", nullable = false)
    private boolean transferWindowOpen;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
        if (status == null) status = TournamentStatus.IN_PROGRESS;
        if (currentRound == null) currentRound = TournamentRound.R32;
    }
}
