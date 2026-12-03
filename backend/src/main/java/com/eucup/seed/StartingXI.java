package com.eucup.seed;

import com.eucup.model.Player;
import com.eucup.model.enums.Position;

import java.util.*;

/**
 * Picks the best starting XI for a default 4-3-3: the highest-rated unused player for each
 * slot, falling back to the best unused player overall when a position is empty.
 */
public final class StartingXI {

    private static final Position[] FOUR_THREE_THREE = {
            Position.GK,
            Position.CB, Position.CB, Position.LB, Position.RB,
            Position.CM, Position.CM, Position.CM,
            Position.LW, Position.ST, Position.RW
    };

    public record Pick(Player player, Position slot) {}

    private StartingXI() {}

    public static List<Pick> select(List<Player> squad) {
        // Identity, not id: generated players have no id until they're saved
        Set<Player> used = Collections.newSetFromMap(new IdentityHashMap<>());
        List<Pick> picks = new ArrayList<>();

        for (Position slot : FOUR_THREE_THREE) {
            Comparator<Player> byRating = Comparator.comparingInt(Player::getOverallRating);
            Player best = squad.stream()
                    .filter(p -> p.getPosition() == slot && !used.contains(p))
                    .max(byRating)
                    .or(() -> squad.stream().filter(p -> !used.contains(p)).max(byRating))
                    .orElse(null);

            if (best != null) {
                used.add(best);
                picks.add(new Pick(best, slot));
            }
        }
        return picks;
    }
}
