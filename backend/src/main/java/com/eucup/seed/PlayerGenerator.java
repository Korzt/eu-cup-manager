package com.eucup.seed;

import com.eucup.model.Player;
import com.eucup.model.enums.PlayerStatus;
import com.eucup.model.enums.Position;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.random.RandomGenerator;

public class PlayerGenerator {

    private static final List<String> FIRST_NAMES = List.of(
            "Marco", "Luca", "Emil", "Jan", "Erik", "Niklas", "Stefan", "Andrei",
            "Matteo", "Tomas", "Felix", "Hugo", "Oscar", "Axel", "Lars", "Sven",
            "Pierre", "Jean", "Henri", "Viktor", "Ivan", "Dmitri", "Anton", "Gregor",
            "Rafael", "Carlos", "Miguel", "Pablo", "Diego", "Alejandro", "Sergio", "Luis",
            "Alessandro", "Giovanni", "Lorenzo", "Fabio", "Daniele", "Simone", "Liam", "Noah",
            "Kristof", "Marek", "Jakub", "Milan", "Petr", "Zoran", "Dragan", "Marko",
            "Nils", "Olaf", "Bjorn", "Gunnar", "Einar", "Rasmus", "Magnus", "Kasper",
            "Yuri", "Pavel", "Alexei", "Nikolai", "Boris", "Vlad", "Constantin", "Florin",
            "Theo", "Leo", "Max", "Finn", "Kai", "Rene", "Joris", "Daan",
            "Ruben", "Joao", "Andre", "Bruno", "Tiago", "Rui", "Iker", "Alvaro"
    );

    private static final List<String> LAST_NAMES = List.of(
            "Müller", "Schmidt", "Fischer", "Weber", "Wagner", "Becker", "Hoffmann", "Richter",
            "Rossi", "Bianchi", "Romano", "Colombo", "Ricci", "Gallo", "Conti", "Costa",
            "Dupont", "Martin", "Bernard", "Dubois", "Thomas", "Robert", "Moreau", "Laurent",
            "Garcia", "Martinez", "Lopez", "Gonzalez", "Rodriguez", "Fernandez", "Sanchez", "Torres",
            "Johansson", "Andersson", "Lindqvist", "Bergström", "Larsson", "Nilsson", "Eriksson", "Olsson",
            "Petrov", "Volkov", "Sokolov", "Kozlov", "Novak", "Horvat", "Babic", "Jovic",
            "De Vries", "Van Dijk", "Bakker", "Visser", "Smit", "Jansen", "Peeters", "Wouters",
            "Kowalski", "Nowak", "Wiśniewski", "Lewandowski", "Zieliński", "Szymański", "Wójcik", "Krol",
            "Silva", "Santos", "Oliveira", "Souza", "Pereira", "Almeida", "Ferreira", "Ribeiro",
            "Kristensen", "Madsen", "Rasmussen", "Poulsen", "Hagen", "Voss", "Krause", "Stark"
    );

    private static final List<String> NATIONALITIES = List.of(
            "Germany", "Italy", "France", "Spain", "Netherlands", "Sweden", "Portugal",
            "Poland", "Croatia", "Serbia", "Denmark", "Norway", "Austria", "Belgium",
            "Switzerland", "Czech Republic", "Romania", "Greece", "Ukraine", "Russia"
    );

    private final RandomGenerator random;

    public PlayerGenerator(RandomGenerator random) {
        this.random = random;
    }

    public Player generate(Position position, int teamTierOverall, boolean isStar) {
        int targetOverall = teamTierOverall;
        if (isStar) {
            targetOverall += random.nextInt(11) + 5; // +5 to +15
        }
        targetOverall = Math.min(99, Math.max(40, targetOverall + random.nextInt(7) - 3)); // ±3 variance

        int[] stats = generateStats(position, targetOverall);

        int age = generateAge(targetOverall);
        BigDecimal marketValue = calculateMarketValue(targetOverall, age);
        BigDecimal salary = marketValue.divide(BigDecimal.valueOf(52 * 5), 2, RoundingMode.HALF_UP);

        return Player.builder()
                .firstName(randomFrom(FIRST_NAMES))
                .lastName(randomFrom(LAST_NAMES))
                .age(age)
                .nationality(randomFrom(NATIONALITIES))
                .position(position)
                .overallRating(targetOverall)
                .pace(stats[0])
                .shooting(stats[1])
                .passing(stats[2])
                .dribbling(stats[3])
                .defending(stats[4])
                .physical(stats[5])
                .marketValue(marketValue)
                .weeklySalary(salary)
                .status(PlayerStatus.AVAILABLE)
                .starting(false)
                .build();
    }

    private int[] generateStats(Position position, int targetOverall) {
        // [pace, shooting, passing, dribbling, defending, physical]
        double[] weights = getPositionWeights(position);
        int[] stats = new int[6];

        // Generate stats biased by position weights
        double totalWeight = 0;
        for (double w : weights) totalWeight += w;

        for (int i = 0; i < 6; i++) {
            double factor = weights[i] / totalWeight * 6; // normalize so avg factor = 1
            int base = (int) (targetOverall * factor);
            base += random.nextInt(11) - 5; // ±5 randomness
            stats[i] = clamp(base, 20, 99);
        }

        return stats;
    }

    private double[] getPositionWeights(Position position) {
        // [pace, shooting, passing, dribbling, defending, physical]
        return switch (position) {
            case GK  -> new double[]{0.5, 0.3, 0.7, 0.4, 1.5, 1.2};
            case CB  -> new double[]{0.6, 0.4, 0.7, 0.5, 1.5, 1.3};
            case LB, RB -> new double[]{1.3, 0.5, 0.9, 0.8, 1.2, 1.0};
            case CDM -> new double[]{0.7, 0.5, 1.1, 0.7, 1.4, 1.2};
            case CM  -> new double[]{0.8, 0.7, 1.3, 1.1, 0.9, 0.9};
            case CAM -> new double[]{0.9, 1.2, 1.3, 1.2, 0.5, 0.6};
            case LW, RW -> new double[]{1.4, 1.0, 1.0, 1.3, 0.4, 0.5};
            case ST  -> new double[]{1.2, 1.5, 0.7, 1.0, 0.3, 1.0};
        };
    }

    private int generateAge(int overall) {
        // Higher rated players tend to be in their prime (24-30)
        if (overall >= 80) {
            return 24 + random.nextInt(7); // 24-30
        } else if (overall >= 70) {
            return 21 + random.nextInt(10); // 21-30
        } else {
            // Mix of young prospects and aging veterans
            return random.nextBoolean() ? 18 + random.nextInt(5) : 29 + random.nextInt(7);
        }
    }

    private BigDecimal calculateMarketValue(int overall, int age) {
        double baseValue = overall * 100_000.0;
        double ageFactor = 1.0 + (28 - age) * 0.05;
        ageFactor = Math.max(0.3, Math.min(1.5, ageFactor));
        double value = baseValue * ageFactor;
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP);
    }

    private int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private <T> T randomFrom(List<T> list) {
        return list.get(random.nextInt(list.size()));
    }
}
