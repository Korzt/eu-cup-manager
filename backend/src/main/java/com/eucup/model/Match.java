package com.eucup.model;

import com.eucup.model.enums.MatchStatus;
import com.eucup.model.enums.TournamentRound;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

@Entity
@Table(name = "matches")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Match {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "tournament_id", nullable = false)
    private Long tournamentId;

    @Column(name = "home_club_id", nullable = false)
    private Long homeClubId;

    @Column(name = "away_club_id", nullable = false)
    private Long awayClubId;

    @Column(name = "home_score")
    private int homeScore;

    @Column(name = "away_score")
    private int awayScore;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private TournamentRound round;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private MatchStatus status;

    @Column(name = "has_extra_time")
    private boolean hasExtraTime;

    /** When the match was kicked off; its live stream is timed from here. Null for instant simulations. */
    @Column(name = "kicked_off_at")
    private Instant kickedOffAt;

    @Column(name = "has_penalties")
    private boolean hasPenalties;

    @PrePersist
    protected void onCreate() {
        if (status == null) status = MatchStatus.SCHEDULED;
    }

    public Long getWinnerId() {
        if (status != MatchStatus.COMPLETED) return null;
        if (homeScore > awayScore) return homeClubId;
        if (awayScore > homeScore) return awayClubId;
        return null; // shouldn't happen — penalties resolve draws
    }
}
