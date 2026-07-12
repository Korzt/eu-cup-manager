package com.eucup.model;

import com.eucup.model.enums.PlayerStatus;
import com.eucup.model.enums.Position;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;

@Entity
@Table(name = "players")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Player {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "first_name", nullable = false, length = 50)
    private String firstName;

    @Column(name = "last_name", nullable = false, length = 50)
    private String lastName;

    @Column(nullable = false)
    private int age;

    @Column(length = 50)
    private String nationality;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 3)
    private Position position;

    @Column(name = "overall_rating", nullable = false)
    private int overallRating;

    @Column(nullable = false)
    private int pace;

    @Column(nullable = false)
    private int shooting;

    @Column(nullable = false)
    private int passing;

    @Column(nullable = false)
    private int dribbling;

    @Column(nullable = false)
    private int defending;

    @Column(nullable = false)
    private int physical;

    @Column(name = "market_value", nullable = false, precision = 12, scale = 2)
    private BigDecimal marketValue;

    @Column(name = "weekly_salary", precision = 10, scale = 2)
    private BigDecimal weeklySalary;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PlayerStatus status;

    @Column(name = "club_id", nullable = false)
    private Long clubId;

    @Column(name = "is_starting", nullable = false)
    private boolean starting;

    @Column(name = "starting_position", length = 3)
    private String startingPosition;

    public String getFullName() {
        return firstName + " " + lastName;
    }

    @PrePersist
    protected void onCreate() {
        if (status == null) status = PlayerStatus.AVAILABLE;
    }
}
