package cn.dancingsnow.neoecoae.api.crafting;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import appeng.api.stacks.AEItemKey;
import cn.dancingsnow.neoecoae.crafting.EcoDispatchAggregator;
import cn.dancingsnow.neoecoae.crafting.EcoDispatchAggregator.MachineObservation;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.neoforged.testframework.junit.EphemeralTestServerProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

@ExtendWith(EphemeralTestServerProvider.class)
final class EcoCraftingProgressApiTest {
    @Test
    void progressLaneNormalizesValuesAndStateByOrdinal() {
        EcoProgressLane lane = EcoProgressLane.running(
            Component.literal("#1"),
            1.5F,
            0L,
            -5L,
            -3L,
            -2,
            Float.NaN,
            null
        );
        assertEquals(EcoDispatchState.RUNNING, lane.state());
        assertEquals(1.0F, lane.progress(), 1e-6F);
        assertTrue(lane.hasDeterminateProgress());
        assertEquals(1L, lane.activeBatch());
        assertEquals(1L, lane.parallelCapacity());
        assertEquals(-1L, lane.queuedCrafts());
        assertEquals(-1, lane.remainingTicks());
        assertFalse(lane.hasCycleTicks());

        EcoProgressLane nan = new EcoProgressLane(null, EcoDispatchState.RUNNING, Float.NaN, 4L, 2L, 0L, 10, 20.0F, null);
        assertFalse(nan.hasDeterminateProgress());
        assertEquals(4L, nan.activeBatch());
        assertEquals(4L, nan.parallelCapacity());
        assertEquals(0.2F, nan.throughputPerTick(), 1e-5F);

        assertEquals(EcoDispatchState.QUEUED, EcoDispatchState.byOrdinal(0));
        assertEquals(EcoDispatchState.RUNNING, EcoDispatchState.byOrdinal(1));
        assertEquals(EcoDispatchState.WAITING_OUTPUT, EcoDispatchState.byOrdinal(2));
        assertEquals(EcoDispatchState.STALLED, EcoDispatchState.byOrdinal(3));
        assertEquals(EcoDispatchState.UNKNOWN, EcoDispatchState.byOrdinal(4));
        assertEquals(EcoDispatchState.UNKNOWN, EcoDispatchState.byOrdinal(-1));
        assertEquals(EcoDispatchState.UNKNOWN, EcoDispatchState.byOrdinal(99));
    }

    @Test
    void singleLaneBlockingModeMaintainsThreeSegmentConservationWithoutZenoStall(MinecraftServer server) {
        AEItemKey iron = AEItemKey.of(Items.IRON_INGOT);
        // 100 planned: 40 completed, 1 currently running in blocking mode at 50%, 59 still pending.
        EcoMachineProgress mp = EcoMachineProgress.single(
            EcoProgressLane.runningSingle(0.5F, 0L, 10, 20.0F, null)
        );
        EcoDispatchSnapshot snap = EcoDispatchAggregator.aggregatePattern(
            null,
            iron,
            1L,
            100L,
            41L,
            59L,
            1L,
            820L,
            0,
            List.of(new MachineObservation(Component.literal("Inscriber"), null, null, mp, 1L, 1))
        );

        assertEquals(100L, snap.plannedCrafts());
        assertEquals(40L, snap.completedCrafts());
        assertEquals(1L, snap.inFlightCrafts());
        assertEquals(59L, snap.pendingCrafts());
        assertEquals(snap.plannedCrafts(), snap.completedCrafts() + snap.inFlightCrafts() + snap.pendingCrafts());
        assertEquals(0.405F, snap.completedRatio(), 1e-4F);
        assertEquals(0.41F, snap.dispatchedRatio(), 1e-4F);
        // 10 ticks for current + 59 * 20 ticks for pending = 1190 ticks
        assertEquals(1190, snap.summary().estimatedRemainingTicks());
    }

    @Test
    void singleLaneMultiParallelWeightsProgressByActiveBatch(MinecraftServer server) {
        AEItemKey gold = AEItemKey.of(Items.GOLD_INGOT);
        // 200 planned: 64 completed, 64 active in 1 parallel lane at 50%, 72 pending.
        EcoMachineProgress mp = EcoMachineProgress.single(
            EcoProgressLane.running(Component.literal("#1"), 0.5F, 64L, 64L, 0L, 50, 100.0F, null)
        );
        EcoDispatchSnapshot snap = EcoDispatchAggregator.aggregatePattern(
            null,
            gold,
            1L,
            200L,
            128L,
            72L,
            64L,
            150L,
            0,
            List.of(new MachineObservation(Component.literal("Parallel Machine"), null, null, mp, 64L, 1))
        );

        assertEquals(64L, snap.completedCrafts());
        assertEquals(64L, snap.inFlightCrafts());
        assertEquals(72L, snap.pendingCrafts());
        assertEquals(32.0F, snap.summary().liveEquivalentCrafts(), 1e-4F);
        assertEquals(0.48F, snap.completedRatio(), 1e-4F);
        assertEquals(0.64F, snap.dispatchedRatio(), 1e-4F);
        assertEquals(64L, snap.summary().activeBatchCrafts());
        assertEquals(0.64F, snap.summary().throughputPerTick(), 1e-4F);
        // 50 ticks current + ceil(72 / 0.64) = 50 + 113 = 163 ticks
        assertEquals(163, snap.summary().estimatedRemainingTicks());
    }

    @Test
    void multiLaneFactoryPartialStallKeepsRunningStatePinsStalledLaneAndUsesMakespanEta(MinecraftServer server) {
        AEItemKey diamond = AEItemKey.of(Items.DIAMOND);
        List<EcoProgressLane> lanes = new ArrayList<>();
        // Slot #1 has heavy uneven queue (10 queued behind active), slots #2..#8 have 1 queued, slot #9 stalled.
        lanes.add(EcoProgressLane.running(Component.literal("#1"), 0.5F, 1L, 1L, 10L, 20, 40.0F, null));
        for (int i = 2; i <= 8; i++) {
            lanes.add(EcoProgressLane.running(Component.literal("#" + i), 0.5F, 1L, 1L, 1L, 20, 40.0F, null));
        }
        lanes.add(EcoProgressLane.stalled(Component.literal("#9"), 0.0F, 1L, 2L, Component.literal("Output conflict")));

        EcoMachineProgress mp = EcoMachineProgress.multi(9, 0L, lanes, null);
        EcoDispatchSnapshot snap = EcoDispatchAggregator.aggregatePattern(
            null,
            diamond,
            1L,
            64L,
            64L,
            0L,
            28L,
            200L,
            0,
            List.of(new MachineObservation(Component.literal("Ultimate Enriching Factory"), null, null, mp, 28L, 9))
        );

        assertEquals(EcoDispatchState.RUNNING, snap.summary().state());
        assertTrue(snap.summary().hasPartialIssue());
        assertEquals(9, snap.summary().activeLanes());
        assertEquals(8, snap.summary().runningLanes());
        assertEquals(1, snap.summary().stalledLanes());
        assertEquals(9, snap.summary().totalLaneCapacity());
        // Stalled lane #9 is pinned first in display lanes
        assertEquals(EcoDispatchState.STALLED, snap.summary().lanes().getFirst().state());
        assertEquals("#9", snap.summary().lanes().getFirst().label().getString());
        // Slot #1 makespan = 20 + 10 * 40 = 420 ticks; extra 3 crafts (stalled slot's 1+2) / (8/40 = 0.2/t) = 15 ticks -> 435 ticks
        assertEquals(435, snap.summary().estimatedRemainingTicks());
    }

    @Test
    void multiLaneMultiParallelClusterCollapsesDisplayLanesOverTwelve(MinecraftServer server) {
        AEItemKey redstone = AEItemKey.of(Items.REDSTONE);
        List<EcoProgressLane> workers = new ArrayList<>();
        for (int i = 1; i <= 15; i++) {
            workers.add(EcoProgressLane.running(Component.literal("#" + i), 0.75F, 16384L, 16384L, 0L, 5, 20.0F, null));
        }
        workers.add(EcoProgressLane.waitingOutput(Component.literal("#16"), 16384L, 0L, Component.literal("Waiting Output")));

        EcoMachineProgress mp = EcoMachineProgress.multi(32, 0L, workers, null);
        long total = 16L * 16384L;
        EcoDispatchSnapshot snap = EcoDispatchAggregator.aggregatePattern(
            null,
            redstone,
            1L,
            total,
            total,
            0L,
            total,
            15L,
            0,
            List.of(new MachineObservation(Component.literal("ECO - F9"), null, null, mp, total, 32))
        );

        assertEquals(16, snap.summary().activeLanes());
        assertEquals(32, snap.summary().totalLaneCapacity());
        assertEquals(total, snap.summary().activeBatchCrafts());
        assertEquals(EcoDispatchAggregator.MAX_DISPLAY_LANES, snap.summary().lanes().size());
        // Waiting output lane pinned first, tail lane summarizes remaining 5 workers
        assertEquals(EcoDispatchState.WAITING_OUTPUT, snap.summary().lanes().getFirst().state());
        assertEquals(5L * 16384L, snap.summary().lanes().getLast().activeBatch());
    }

    @Test
    void oneTickExponentialMachineComputesThroughputEtaAndCompletedRatio(MinecraftServer server) {
        AEItemKey coal = AEItemKey.of(Items.COAL);
        EcoMachineProgress mp = EcoMachineProgress.single(
            EcoProgressLane.running(null, -1.0F, 256L, 256L, 144L, 2, 1.0F, null)
        );
        EcoDispatchSnapshot snap = EcoDispatchAggregator.aggregatePattern(
            null,
            coal,
            1L,
            1000L,
            1000L,
            0L,
            400L,
            5L,
            0,
            List.of(new MachineObservation(Component.literal("Chemical Infuser"), null, null, mp, 400L, 1))
        );

        assertEquals(600L, snap.completedCrafts());
        assertEquals(400L, snap.inFlightCrafts());
        assertEquals(0.6F, snap.completedRatio(), 1e-4F);
        assertEquals(1.0F, snap.dispatchedRatio(), 1e-4F);
        assertEquals(256.0F, snap.summary().throughputPerTick(), 1e-4F);
        // 2 ticks current + ceil(144/256) = 3 ticks
        assertEquals(3, snap.summary().estimatedRemainingTicks());
    }

    @Test
    void multipleMachinesForSamePatternMergeIntoOneGroupedSnapshotWithStalledFirst(MinecraftServer server) {
        AEItemKey copper = AEItemKey.of(Items.COPPER_INGOT);
        GlobalPos pos1 = GlobalPos.of(Level.OVERWORLD, new BlockPos(10, 64, 1));
        GlobalPos pos2 = GlobalPos.of(Level.OVERWORLD, new BlockPos(11, 64, 1));
        GlobalPos pos3 = GlobalPos.of(Level.OVERWORLD, new BlockPos(12, 64, 1));

        List<MachineObservation> obs = List.of(
            new MachineObservation(
                Component.literal("Inscriber"),
                pos1,
                copper,
                EcoMachineProgress.single(EcoProgressLane.runningSingle(0.6F, 2L, 8, 20.0F, null)),
                3L,
                1
            ),
            new MachineObservation(
                Component.literal("Inscriber"),
                pos2,
                copper,
                EcoMachineProgress.single(EcoProgressLane.stalled(null, -1.0F, 1L, 0L, Component.literal("No recipe"))),
                1L,
                1
            ),
            new MachineObservation(
                Component.literal("Inscriber"),
                pos3,
                copper,
                EcoMachineProgress.single(EcoProgressLane.runningSingle(0.2F, 2L, 16, 20.0F, null)),
                3L,
                1
            )
        );

        EcoDispatchSnapshot snap = EcoDispatchAggregator.aggregatePattern(
            null,
            copper,
            1L,
            20L,
            10L,
            10L,
            7L,
            100L,
            1,
            obs
        );

        assertEquals(3, snap.machineCount());
        assertEquals(EcoDispatchState.RUNNING, snap.summary().state());
        assertTrue(snap.summary().hasPartialIssue());
        assertEquals(pos2, snap.primaryMachinePos());
        assertEquals(4, snap.summary().totalLaneCapacity());
        assertEquals(3, snap.summary().lanes().size());
        assertEquals(EcoDispatchState.STALLED, snap.summary().lanes().getFirst().state());
        assertTrue(snap.summary().lanes().getFirst().label().getString().contains("11,64,1"));
    }
}
