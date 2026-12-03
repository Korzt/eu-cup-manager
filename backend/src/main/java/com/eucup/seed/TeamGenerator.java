package com.eucup.seed;

import com.eucup.model.Club;
import com.eucup.model.Player;
import com.eucup.model.enums.Position;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.random.RandomGenerator;

public class TeamGenerator {

    public static final int TIER_ELITE = 0;     // 5★
    public static final int TIER_STRONG = 1;    // 4★
    public static final int TIER_MID = 2;       // 3★
    public static final int TIER_UNDERDOG = 3;  // 1–2★

    private final PlayerGenerator playerGenerator;
    private final RandomGenerator random;

    public TeamGenerator(PlayerGenerator playerGenerator, RandomGenerator random) {
        this.playerGenerator = playerGenerator;
        this.random = random;
    }

    /** Players and teams drawn from one generator: one seed reproduces the whole set. */
    public TeamGenerator(RandomGenerator random) {
        this(new PlayerGenerator(random), random);
    }

    // 32 fictional European club names
    private static final List<String[]> TEAM_DATA = List.of(
            new String[]{"FC Stellaris", "STL", "⭐"},
            new String[]{"Dynamo Voss", "DYV", "⚡"},
            new String[]{"Atletico Ferro", "ATF", "🔴"},
            new String[]{"Inter Nordica", "INN", "🔵"},
            new String[]{"Olympique Lumière", "OLY", "🟡"},
            new String[]{"Sporting Kastell", "SPK", "🟢"},
            new String[]{"Red Star Valko", "RSV", "🌟"},
            new String[]{"Borussia Stein", "BRS", "🟠"},
            new String[]{"FC Zephyr", "ZPH", "💨"},
            new String[]{"Rapid Solberg", "RPS", "🏃"},
            new String[]{"Partizan Nova", "PZN", "⚔️"},
            new String[]{"Celtic Varden", "CLV", "🍀"},
            new String[]{"Valencia Oceano", "VLO", "🌊"},
            new String[]{"FC Kronos", "KRN", "⏰"},
            new String[]{"Hertha Wald", "HRW", "🌲"},
            new String[]{"Ajax Koraal", "AJK", "🐚"},
            new String[]{"Fiorentina Sole", "FIS", "☀️"},
            new String[]{"Sparta Drakov", "SPD", "🐉"},
            new String[]{"Benfica Porto", "BNP", "🦅"},
            new String[]{"Malmö Frost", "MLF", "❄️"},
            new String[]{"Slavia Brno", "SLB", "🏰"},
            new String[]{"Galatasaray Est", "GLE", "🦁"},
            new String[]{"Dinamo Riga", "DNR", "💎"},
            new String[]{"FC Aurelia", "AUR", "👑"},
            new String[]{"Steaua Lux", "STL", "💫"},
            new String[]{"Lazio Montagna", "LZM", "🏔️"},
            new String[]{"Fenerbahce Nox", "FBN", "🌙"},
            new String[]{"Shakhtar Volga", "SKV", "⛏️"},
            new String[]{"Marseille Azur", "MRA", "🌀"},
            new String[]{"Porto Estrela", "PTE", "✨"},
            new String[]{"Basel Alpin", "BSA", "🏔️"},
            new String[]{"Legia Orion", "LGO", "🌌"}
    );

    // Squad composition: position -> count
    private static final List<PositionCount> SQUAD_TEMPLATE = List.of(
            new PositionCount(Position.GK, 2),
            new PositionCount(Position.CB, 4),
            new PositionCount(Position.LB, 2),
            new PositionCount(Position.RB, 2),
            new PositionCount(Position.CDM, 2),
            new PositionCount(Position.CM, 3),
            new PositionCount(Position.CAM, 2),
            new PositionCount(Position.LW, 2),
            new PositionCount(Position.RW, 2),
            new PositionCount(Position.ST, 4)
    );

    public record PositionCount(Position position, int count) {}

    public record GeneratedTeam(Club club, List<Player> players) {}

    /**
     * Generate all 32 teams with players.
     * Tier distribution: 4 elite, 8 strong, 12 mid, 8 underdogs.
     * Order matches TEAM_DATA list order (frontend depends on this).
     */
    public List<GeneratedTeam> generateAllTeams(Long tournamentId) {
        List<GeneratedTeam> teams = new ArrayList<>();

        int[] tiers = new int[32];
        // Assign tiers: 0-3 elite, 4-11 strong, 12-23 mid, 24-31 underdog
        for (int i = 0; i < 4; i++) tiers[i] = 0;   // elite
        for (int i = 4; i < 12; i++) tiers[i] = 1;  // strong
        for (int i = 12; i < 24; i++) tiers[i] = 2; // mid
        for (int i = 24; i < 32; i++) tiers[i] = 3; // underdog

        for (int i = 0; i < 32; i++) {
            String[] data = TEAM_DATA.get(i);
            int tier = tiers[i];

            Club club = createClub(data, tier, tournamentId);
            List<Player> players = generateSquad(tier);

            teams.add(new GeneratedTeam(club, players));
        }

        return teams;
    }

    private Club createClub(String[] data, int tier, Long tournamentId) {
        BigDecimal budget = switch (tier) {
            case 0 -> BigDecimal.valueOf(80_000_000 + random.nextInt(40_000_001));   // 80-120M
            case 1 -> BigDecimal.valueOf(50_000_000 + random.nextInt(30_000_001));   // 50-80M
            case 2 -> BigDecimal.valueOf(30_000_000 + random.nextInt(20_000_001));   // 30-50M
            case 3 -> BigDecimal.valueOf(15_000_000 + random.nextInt(15_000_001));   // 15-30M
            default -> BigDecimal.valueOf(30_000_000);
        };

        int reputation = switch (tier) {
            case 0 -> 5;
            case 1 -> 4;
            case 2 -> 3;
            case 3 -> random.nextInt(2) + 1; // 1-2
            default -> 3;
        };

        return Club.builder()
                .name(data[0])
                .shortName(data[1])
                .badge(data[2])
                .budget(budget)
                .formation("4-3-3")
                .reputation(reputation)
                .userManaged(false)
                .tournamentId(tournamentId)
                .build();
    }

    /** A 25-player squad for a tier ({@link #TIER_ELITE} … {@link #TIER_UNDERDOG}). */
    public List<Player> generateSquad(int tier) {
        int tierOverall = switch (tier) {
            case 0 -> 82 + random.nextInt(7);  // 82-88
            case 1 -> 75 + random.nextInt(7);  // 75-81
            case 2 -> 68 + random.nextInt(7);  // 68-74
            case 3 -> 60 + random.nextInt(8);  // 60-67
            default -> 70;
        };

        List<Player> squad = new ArrayList<>();
        int starCount = 1 + random.nextInt(3); // 1-3 stars per team
        int playerIndex = 0;

        for (PositionCount pc : SQUAD_TEMPLATE) {
            for (int j = 0; j < pc.count(); j++) {
                boolean isStar = playerIndex < starCount;
                Player player = playerGenerator.generate(pc.position(), tierOverall, isStar);
                squad.add(player);
                playerIndex++;
            }
        }

        return squad;
    }
}
