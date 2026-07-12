package com.eucup.model;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;

@Entity
@Table(name = "clubs")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Club {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(name = "short_name", nullable = false, length = 3)
    private String shortName;

    @Column(length = 10)
    private String badge;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal budget;

    @Column(nullable = false, length = 10)
    private String formation;

    @Column(nullable = false)
    private int reputation;

    @Column(name = "is_user_managed", nullable = false)
    private boolean userManaged;

    @Column(name = "tournament_id", nullable = false)
    private Long tournamentId;
}
