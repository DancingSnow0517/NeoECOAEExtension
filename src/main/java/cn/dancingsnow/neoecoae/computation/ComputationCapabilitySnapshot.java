package cn.dancingsnow.neoecoae.computation;

import cn.dancingsnow.neoecoae.api.tier.EcoFeature;
import cn.dancingsnow.neoecoae.api.tier.EcoTierSpec;
import java.util.ArrayList;
import java.util.List;

/**
 * Pure immutable capability calculator for an ECO Computation Subsystem host or pooled logical
 * network of 2..8 switch-equipped computation hosts.
 *
 * <p>Endgame override triggers unconditionally when exactly 8 L9 hosts are pooled on the same grid
 * and frequency, each at maximum build length, each fitted with a High-Energy Network Switch, and
 * every upper/lower Computation Drive holding an L9 Flash Crystal Matrix.</p>
 */
public record ComputationCapabilitySnapshot(
    long totalBytes,
    long usedBytes,
    long availableBytes,
    int maxThreads,
    int activeThreads,
    int coProcessors,
    int fullCoProcessors,
    int hostCount,
    int normalSwitchHosts,
    int highEnergySwitchHosts,
    int networkMultiplier,
    boolean endgameActive,
    List<String> endgameBlockers
) {
    public static final int ENDGAME_HOST_COUNT = 8;

    public static final ComputationCapabilitySnapshot EMPTY = new ComputationCapabilitySnapshot(
        0L, 0L, 0L, 0, 0, 0, 0, 0, 0, 0, 1, false, List.of("host_count")
    );

    public record MemberInput(
        EcoTierSpec hostTier,
        int threadingCoreCount,
        int maxBuildLength,
        boolean normalSwitch,
        boolean highEnergySwitch,
        boolean allDrivesMaxTier,
        long ownBytes,
        long ownUsedBytes,
        int ownMaxThreads,
        int ownActiveThreads,
        int ownCoProcessors,
        int ownFullCoProcessors
    ) {
        public int switchMultiplier() {
            if (highEnergySwitch) {
                return 8;
            }
            if (normalSwitch) {
                return 2;
            }
            return 1;
        }
    }

    public static ComputationCapabilitySnapshot compute(List<MemberInput> members) {
        if (members.isEmpty()) {
            return EMPTY;
        }
        boolean pooled = members.size() > 1;
        int normalSw = 0;
        int heSw = 0;
        long totalBytes = 0L;
        long usedBytes = 0L;
        long totalThreads = 0L;
        int activeThreads = 0;
        long totalCoProc = 0L;
        long totalFullCoProc = 0L;

        boolean wrongTier = false;
        boolean wrongLength = false;
        boolean missingHeSwitch = false;
        boolean drivesMissing = false;

        for (MemberInput m : members) {
            if (m.normalSwitch()) {
                normalSw++;
            }
            if (m.highEnergySwitch()) {
                heSw++;
            }
            long mult = pooled ? m.switchMultiplier() : 1L;
            totalBytes = saturatingAdd(totalBytes, saturatingMul(Math.max(0L, m.ownBytes()), mult));
            usedBytes = saturatingAdd(usedBytes, Math.max(0L, m.ownUsedBytes()));
            totalThreads = saturatingAdd(totalThreads, saturatingMul(Math.max(0, m.ownMaxThreads()), mult));
            activeThreads = saturatingAddInt(activeThreads, Math.max(0, m.ownActiveThreads()));
            totalCoProc = saturatingAdd(totalCoProc, saturatingMul(Math.max(0, m.ownCoProcessors()), mult));
            totalFullCoProc = saturatingAdd(totalFullCoProc, saturatingMul(Math.max(0, m.ownFullCoProcessors()), mult));

            if (!m.hostTier().supportsFeature(EcoFeature.VIRTUAL_CRAFTING)) {
                wrongTier = true;
            }
            if (m.threadingCoreCount() < m.maxBuildLength()) {
                wrongLength = true;
            }
            if (!m.highEnergySwitch()) {
                missingHeSwitch = true;
            }
            if (!m.allDrivesMaxTier()) {
                drivesMissing = true;
            }
        }

        List<String> blockers = new ArrayList<>();
        if (members.size() != ENDGAME_HOST_COUNT) {
            blockers.add("host_count");
        }
        if (wrongTier) {
            blockers.add("tier");
        }
        if (wrongLength) {
            blockers.add("max_length");
        }
        if (missingHeSwitch) {
            blockers.add("high_energy_switch");
        }
        if (drivesMissing) {
            blockers.add("drives");
        }
        boolean endgame = blockers.isEmpty();

        long effectiveTotalBytes = endgame ? Long.MAX_VALUE : totalBytes;
        long effectiveAvailBytes = effectiveTotalBytes - Math.min(effectiveTotalBytes, usedBytes);
        int effectiveThreads = endgame ? Integer.MAX_VALUE : (int) Math.min(Integer.MAX_VALUE, totalThreads);
        int effectiveCoProc = endgame ? Integer.MAX_VALUE : (int) Math.min(Integer.MAX_VALUE, totalCoProc);
        int effectiveFullCoProc = endgame ? Integer.MAX_VALUE : (int) Math.min(Integer.MAX_VALUE, totalFullCoProc);
        int displayMult = pooled
            ? members.stream().mapToInt(MemberInput::switchMultiplier).max().orElse(1)
            : members.getFirst().switchMultiplier();

        return new ComputationCapabilitySnapshot(
            effectiveTotalBytes,
            usedBytes,
            effectiveAvailBytes,
            effectiveThreads,
            activeThreads,
            effectiveCoProc,
            effectiveFullCoProc,
            members.size(),
            normalSw,
            heSw,
            displayMult,
            endgame,
            List.copyOf(blockers)
        );
    }

    public static long saturatingAdd(long a, long b) {
        long r = a + b;
        if (((a ^ r) & (b ^ r)) < 0L) {
            return a >= 0L ? Long.MAX_VALUE : Long.MIN_VALUE;
        }
        return r;
    }

    public static long saturatingMul(long a, long b) {
        if (a == 0L || b == 0L) {
            return 0L;
        }
        if (a > Long.MAX_VALUE / b) {
            return Long.MAX_VALUE;
        }
        return a * b;
    }

    private static int saturatingAddInt(int a, int b) {
        long sum = (long) a + b;
        return sum > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) sum;
    }
}
