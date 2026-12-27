package cn.dancingsnow.neoecoae.crafting;

import java.util.Collection;

/**
 * Pure logical-network frequency normalization and allocation helpers for network-switch-equipped
 * ECO Crafting Subsystems (4 channels, up to 8 hosts per channel).
 */
public final class EcoCraftingFrequency {
    public static final int FREQUENCY_COUNT = 4;
    public static final int DEFAULT_FREQUENCY = 1;
    public static final int HOST_LIMIT = 8;

    private EcoCraftingFrequency() {
    }

    public static boolean isValid(int frequency) {
        return frequency >= 1 && frequency <= FREQUENCY_COUNT;
    }

    public static int normalize(int frequency) {
        return Math.floorMod(frequency - 1, FREQUENCY_COUNT) + 1;
    }

    public static int allocate(Collection<Integer> assignedFrequencies) {
        int[] counts = new int[FREQUENCY_COUNT];
        for (Integer frequency : assignedFrequencies) {
            if (frequency != null && isValid(frequency)) {
                counts[frequency - 1]++;
            }
        }
        for (int frequency = 1; frequency <= FREQUENCY_COUNT; frequency++) {
            if (counts[frequency - 1] > 0 && counts[frequency - 1] < HOST_LIMIT) {
                return frequency;
            }
        }

        int lastUsed = -1;
        for (int frequency = 1; frequency <= FREQUENCY_COUNT; frequency++) {
            if (counts[frequency - 1] > 0) {
                lastUsed = frequency;
            }
        }
        if (lastUsed < 0) {
            return DEFAULT_FREQUENCY;
        }
        for (int offset = 1; offset <= FREQUENCY_COUNT; offset++) {
            int candidate = Math.floorMod(lastUsed - 1 + offset, FREQUENCY_COUNT) + 1;
            if (counts[candidate - 1] == 0) {
                return candidate;
            }
        }

        int leastPopulated = 1;
        for (int frequency = 2; frequency <= FREQUENCY_COUNT; frequency++) {
            if (counts[frequency - 1] < counts[leastPopulated - 1]) {
                leastPopulated = frequency;
            }
        }
        return leastPopulated;
    }
}
