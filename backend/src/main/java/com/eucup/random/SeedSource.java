package com.eucup.random;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.SplittableRandom;
import java.util.random.RandomGenerator;

/**
 * The application's single source of randomness. It hands out seeds, not random numbers:
 * each tournament and each match gets its own generator built from a seed, so a stored
 * seed replays the same tournament no matter what else runs concurrently.
 *
 * <p>{@code eucup.random.seed} fixes the sequence of tournament seeds (tests, smoke runs);
 * unset means a random sequence.
 */
@Component
public class SeedSource {

    private final SplittableRandom seeds;

    public SeedSource(@Value("${eucup.random.seed:#{null}}") Long seed) {
        this.seeds = seed != null ? new SplittableRandom(seed) : new SplittableRandom();
    }

    /** A non-negative 53-bit seed: it survives a round trip through JSON in a JavaScript client. */
    public synchronized long nextSeed() {
        return seeds.nextLong() >>> 11;
    }

    /** The generator every seeded component uses. SplittableRandom's algorithm is fixed by its spec. */
    public static RandomGenerator generator(long seed) {
        return new SplittableRandom(seed);
    }

    /** A child seed for {@code key} (e.g. a match id), stable for the same parent seed. */
    public static long derive(long parentSeed, long key) {
        // MurmurHash3 fmix64 over the combined value: nearby keys give unrelated seeds
        long z = parentSeed ^ (key * 0x9E3779B97F4A7C15L);
        z = (z ^ (z >>> 33)) * 0xFF51AFD7ED558CCDL;
        z = (z ^ (z >>> 33)) * 0xC4CEB9FE1A85EC53L;
        return z ^ (z >>> 33);
    }
}
