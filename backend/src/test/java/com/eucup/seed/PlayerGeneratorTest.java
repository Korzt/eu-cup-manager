package com.eucup.seed;

import com.eucup.model.Player;
import com.eucup.model.enums.Position;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.SplittableRandom;

import static org.junit.jupiter.api.Assertions.*;

class PlayerGeneratorTest {

    private PlayerGenerator generator;

    @BeforeEach
    void setUp() {
        generator = new PlayerGenerator(new SplittableRandom(20261202L));
    }

    @Test
    void generate_producesValidStatRange() {
        for (int i = 0; i < 100; i++) {
            Player p = generator.generate(Position.ST, 75, false);
            assertTrue(p.getPace() >= 1 && p.getPace() <= 99, "Pace out of range: " + p.getPace());
            assertTrue(p.getShooting() >= 1 && p.getShooting() <= 99, "Shooting out of range: " + p.getShooting());
            assertTrue(p.getPassing() >= 1 && p.getPassing() <= 99, "Passing out of range: " + p.getPassing());
            assertTrue(p.getDribbling() >= 1 && p.getDribbling() <= 99, "Dribbling out of range: " + p.getDribbling());
            assertTrue(p.getDefending() >= 1 && p.getDefending() <= 99, "Defending out of range: " + p.getDefending());
            assertTrue(p.getPhysical() >= 1 && p.getPhysical() <= 99, "Physical out of range: " + p.getPhysical());
        }
    }

    @Test
    void generate_strikerHasHigherShootingThanDefending() {
        int shootingTotal = 0, defendingTotal = 0;
        int count = 200;

        for (int i = 0; i < count; i++) {
            Player p = generator.generate(Position.ST, 75, false);
            shootingTotal += p.getShooting();
            defendingTotal += p.getDefending();
        }

        double avgShooting = (double) shootingTotal / count;
        double avgDefending = (double) defendingTotal / count;
        assertTrue(avgShooting > avgDefending,
                "ST avg shooting (" + avgShooting + ") should be > avg defending (" + avgDefending + ")");
    }

    @Test
    void generate_centreBackHasHigherDefendingThanShooting() {
        int shootingTotal = 0, defendingTotal = 0;
        int count = 200;

        for (int i = 0; i < count; i++) {
            Player p = generator.generate(Position.CB, 75, false);
            shootingTotal += p.getShooting();
            defendingTotal += p.getDefending();
        }

        double avgShooting = (double) shootingTotal / count;
        double avgDefending = (double) defendingTotal / count;
        assertTrue(avgDefending > avgShooting,
                "CB avg defending (" + avgDefending + ") should be > avg shooting (" + avgShooting + ")");
    }

    @Test
    void generate_goalkeeperHasHighDefendingLowShooting() {
        int shootingTotal = 0, defendingTotal = 0;
        int count = 200;

        for (int i = 0; i < count; i++) {
            Player p = generator.generate(Position.GK, 75, false);
            shootingTotal += p.getShooting();
            defendingTotal += p.getDefending();
        }

        double avgShooting = (double) shootingTotal / count;
        double avgDefending = (double) defendingTotal / count;
        assertTrue(avgDefending > avgShooting,
                "GK avg defending (" + avgDefending + ") should be > avg shooting (" + avgShooting + ")");
    }

    @Test
    void generate_wingerHasHighPace() {
        int paceTotal = 0, defendingTotal = 0;
        int count = 200;

        for (int i = 0; i < count; i++) {
            Player p = generator.generate(Position.RW, 75, false);
            paceTotal += p.getPace();
            defendingTotal += p.getDefending();
        }

        double avgPace = (double) paceTotal / count;
        double avgDefending = (double) defendingTotal / count;
        assertTrue(avgPace > avgDefending,
                "RW avg pace (" + avgPace + ") should be > avg defending (" + avgDefending + ")");
    }

    @Test
    void generate_starPlayerHasHigherOverall() {
        int normalTotal = 0, starTotal = 0;
        int count = 100;

        for (int i = 0; i < count; i++) {
            Player normal = generator.generate(Position.CM, 75, false);
            Player star = generator.generate(Position.CM, 75, true);
            normalTotal += normal.getOverallRating();
            starTotal += star.getOverallRating();
        }

        double avgNormal = (double) normalTotal / count;
        double avgStar = (double) starTotal / count;
        assertTrue(avgStar > avgNormal,
                "Star avg overall (" + avgStar + ") should be > normal avg (" + avgNormal + ")");
    }

    @Test
    void generate_ageIsWithinRange() {
        for (int i = 0; i < 100; i++) {
            Player p = generator.generate(Position.CM, 75, false);
            assertTrue(p.getAge() >= 16 && p.getAge() <= 40,
                    "Age should be 16-40, got " + p.getAge());
        }
    }

    @Test
    void generate_marketValueIsPositive() {
        for (int i = 0; i < 100; i++) {
            Player p = generator.generate(Position.ST, 80, false);
            assertTrue(p.getMarketValue().doubleValue() > 0, "Market value should be positive");
        }
    }

    @Test
    void generate_eliteTierProducesHighRating() {
        int total = 0;
        int count = 100;

        for (int i = 0; i < count; i++) {
            Player p = generator.generate(Position.CM, 85, false);
            total += p.getOverallRating();
        }

        double avg = (double) total / count;
        assertTrue(avg >= 78, "Elite tier avg should be >= 78, got " + avg);
    }

    @Test
    void generate_underdogTierProducesLowRating() {
        int total = 0;
        int count = 100;

        for (int i = 0; i < count; i++) {
            Player p = generator.generate(Position.CM, 63, false);
            total += p.getOverallRating();
        }

        double avg = (double) total / count;
        assertTrue(avg <= 72, "Underdog tier avg should be <= 72, got " + avg);
    }

    @Test
    void generate_sameSeedGivesSamePlayer() {
        Player a = new PlayerGenerator(new SplittableRandom(7L)).generate(Position.ST, 80, true);
        Player b = new PlayerGenerator(new SplittableRandom(7L)).generate(Position.ST, 80, true);

        assertEquals(a.getFullName(), b.getFullName());
        assertEquals(a.getOverallRating(), b.getOverallRating());
        assertEquals(a.getShooting(), b.getShooting());
        assertEquals(a.getMarketValue(), b.getMarketValue());
    }
}
