package cn.dancingsnow.neoecoae.computation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import cn.dancingsnow.neoecoae.computation.ComputationCapabilitySnapshot.MemberInput;
import cn.dancingsnow.neoecoae.content.NETiers;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.MinecraftServer;
import net.neoforged.testframework.junit.EphemeralTestServerProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

@ExtendWith(EphemeralTestServerProvider.class)
final class ComputationCapabilityTest {

    @Test
    void standaloneDoesNotApplySwitchMultiplier(MinecraftServer server) {
        MemberInput single = new MemberInput(
            NETiers.L9.get(),
            11,
            11,
            false,
            true,
            true,
            16_777_216L,
            1_000_000L,
            32,
            4,
            64,
            48
        );
        ComputationCapabilitySnapshot snap = ComputationCapabilitySnapshot.compute(List.of(single));
        assertEquals(16_777_216L, snap.totalBytes());
        assertEquals(15_777_216L, snap.availableBytes());
        assertEquals(32, snap.maxThreads());
        assertEquals(4, snap.activeThreads());
        assertEquals(64, snap.coProcessors());
        assertEquals(48, snap.fullCoProcessors());
        assertEquals(1, snap.hostCount());
        assertFalse(snap.endgameActive());
        assertEquals(List.of("host_count"), snap.endgameBlockers());
    }

    @Test
    void pooledHostsApplyNormalAndHighEnergyMultipliers(MinecraftServer server) {
        MemberInput normal = new MemberInput(
            NETiers.L9.get(), 4, 11, true, false, false, 10_000L, 1_000L, 8, 2, 16, 12
        );
        MemberInput he = new MemberInput(
            NETiers.L9.get(), 4, 11, false, true, false, 10_000L, 500L, 8, 1, 16, 16
        );
        ComputationCapabilitySnapshot snap = ComputationCapabilitySnapshot.compute(List.of(normal, he));
        // 10_000 * 2 + 10_000 * 8 = 100_000
        assertEquals(100_000L, snap.totalBytes());
        assertEquals(1_500L, snap.usedBytes());
        assertEquals(98_500L, snap.availableBytes());
        // 8 * 2 + 8 * 8 = 80
        assertEquals(80, snap.maxThreads());
        assertEquals(3, snap.activeThreads());
        // 16 * 2 + 16 * 8 = 160
        assertEquals(160, snap.coProcessors());
        // 12 * 2 + 16 * 8 = 152
        assertEquals(152, snap.fullCoProcessors());
        assertEquals(1, snap.normalSwitchHosts());
        assertEquals(1, snap.highEnergySwitchHosts());
        assertEquals(8, snap.networkMultiplier());
        assertFalse(snap.endgameActive());
    }

    @Test
    void endgameTriggersOnlyWhenAllEightL9MaxLengthHighEnergyHostsFullDrives(MinecraftServer server) {
        List<MemberInput> fullEndgame = new ArrayList<>();
        for (int i = 0; i < ComputationCapabilitySnapshot.ENDGAME_HOST_COUNT; i++) {
            fullEndgame.add(new MemberInput(
                NETiers.L9.get(), 11, 11, false, true, true, 1_000_000L, 250L, 16, 1, 32, 32
            ));
        }
        ComputationCapabilitySnapshot snap = ComputationCapabilitySnapshot.compute(fullEndgame);
        assertTrue(snap.endgameActive());
        assertTrue(snap.endgameBlockers().isEmpty());
        assertEquals(Long.MAX_VALUE, snap.totalBytes());
        assertEquals(Long.MAX_VALUE - 2_000L, snap.availableBytes());
        assertEquals(Integer.MAX_VALUE, snap.maxThreads());
        assertEquals(Integer.MAX_VALUE, snap.coProcessors());
        assertEquals(Integer.MAX_VALUE, snap.fullCoProcessors());

        // Dropping one drive tier blocks endgame with "drives"
        List<MemberInput> missingDrive = new ArrayList<>(fullEndgame);
        missingDrive.set(0, new MemberInput(
            NETiers.L9.get(), 11, 11, false, true, false, 1_000_000L, 250L, 16, 1, 32, 32
        ));
        ComputationCapabilitySnapshot blockedDrive = ComputationCapabilitySnapshot.compute(missingDrive);
        assertFalse(blockedDrive.endgameActive());
        assertEquals(List.of("drives"), blockedDrive.endgameBlockers());

        // Shorter build length + normal switch + L6 tier reports all 3 blockers
        List<MemberInput> degraded = new ArrayList<>(fullEndgame);
        degraded.set(0, new MemberInput(
            NETiers.L6.get(), 5, 11, true, false, true, 1_000_000L, 0L, 8, 0, 16, 16
        ));
        ComputationCapabilitySnapshot blockedMulti = ComputationCapabilitySnapshot.compute(degraded);
        assertFalse(blockedMulti.endgameActive());
        assertEquals(List.of("tier", "max_length", "high_energy_switch"), blockedMulti.endgameBlockers());
    }
}
