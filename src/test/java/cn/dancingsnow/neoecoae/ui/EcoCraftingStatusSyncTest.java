package cn.dancingsnow.neoecoae.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import cn.dancingsnow.neoecoae.api.crafting.EcoDispatchState;
import cn.dancingsnow.neoecoae.network.EcoCraftingStatusSyncPayload;
import cn.dancingsnow.neoecoae.network.EcoCraftingStatusSyncPayload.ClientState;
import cn.dancingsnow.neoecoae.network.EcoCraftingStatusSyncPayload.CpuEntry;
import cn.dancingsnow.neoecoae.network.EcoCraftingStatusSyncPayload.DispatchEntry;
import cn.dancingsnow.neoecoae.network.EcoCraftingStatusSyncPayload.Header;
import cn.dancingsnow.neoecoae.network.EcoCraftingStatusSyncPayload.LaneEntry;
import cn.dancingsnow.neoecoae.network.EcoCraftingStatusSyncPayload.Snapshot;
import cn.dancingsnow.neoecoae.network.EcoCraftingStatusSyncPayload.StatusDelta;
import cn.dancingsnow.neoecoae.network.EcoCraftingStatusSyncPayload.StatusEntry;
import io.netty.buffer.Unpooled;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.connection.ConnectionType;
import net.neoforged.testframework.junit.EphemeralTestServerProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

@ExtendWith(EphemeralTestServerProvider.class)
final class EcoCraftingStatusSyncTest {
    private static EcoCraftingStatusSyncPayload roundTrip(
        MinecraftServer server,
        EcoCraftingStatusSyncPayload payload
    ) {
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(
            Unpooled.buffer(),
            server.registryAccess(),
            ConnectionType.NEOFORGE
        );
        try {
            EcoCraftingStatusSyncPayload.STREAM_CODEC.encode(buf, payload);
            EcoCraftingStatusSyncPayload decoded = EcoCraftingStatusSyncPayload.STREAM_CODEC.decode(buf);
            assertEquals(0, buf.readableBytes(), "Payload codec must consume all written bytes");
            return decoded;
        } finally {
            buf.release();
        }
    }

    @Test
    void incrementalSyncRoundTripsAndMergesUpsertsRemovalsAndResets(MinecraftServer server) {
        AEKey gold = AEItemKey.of(Items.GOLD_INGOT);
        AEKey diamond = AEItemKey.of(Items.DIAMOND);
        AEKey redstone = AEItemKey.of(Items.REDSTONE);
        AEKey iron = AEItemKey.of(Items.IRON_INGOT);

        ClientState state = new ClientState(42);
        assertFalse(state.hasSynced());

        // 1. Initial full sync
        Header header1 = EcoCraftingStatusSyncPayload.createHeader(
            1, true, true, false, false, true,
            new GenericStack(diamond, 1L), 100L, 60L, 5_000_000_000L,
            65536L, 16, 1
        );
        CpuEntry cpu1 = new CpuEntry(
            1, true, 3, true, false, 65536L, 16,
            Component.literal("ECO-L9 Cluster"),
            new GenericStack(diamond, 1L), 100L, 60L
        );
        StatusEntry goldEntry = new StatusEntry(gold, 0L, 4L, 10L, 0L, false, 0.5F);
        StatusEntry redstoneEntry = new StatusEntry(redstone, 20L, 0L, 50L, 0L, false, -1.0F);
        StatusEntry ironEntry = new StatusEntry(iron, 30L, 0L, 0L, 0L, false, -1.0F);
        DispatchEntry dispatch1 = new DispatchEntry(
            gold,
            1L,
            20L,
            6L,
            4L,
            10L,
            4L,
            12L,
            2,
            Component.literal("Inscriber"),
            new BlockPos(30, 56, 1),
            iron,
            EcoDispatchState.RUNNING,
            1.5F,
            0.1F,
            2L,
            140,
            2,
            1,
            1,
            0,
            2,
            Component.literal("No recipe"),
            List.of(
                new LaneEntry(
                    Component.literal("Inscriber (30,56,1)"),
                    EcoDispatchState.STALLED,
                    -1.0F,
                    1L,
                    0L,
                    -1,
                    Component.literal("No recipe")
                ),
                new LaneEntry(
                    Component.literal("Inscriber (31,56,1)"),
                    EcoDispatchState.RUNNING,
                    0.5F,
                    1L,
                    2L,
                    10,
                    Component.empty()
                )
            )
        );

        EcoCraftingStatusSyncPayload fullPayload = roundTrip(
            server,
            new EcoCraftingStatusSyncPayload(
                42,
                header1,
                Optional.of(List.of(cpu1)),
                StatusDelta.full(List.of(ironEntry, redstoneEntry, goldEntry)),
                Optional.of(List.of(dispatch1))
            )
        );
        Snapshot snap1 = state.apply(fullPayload);
        assertTrue(state.hasSynced());
        assertTrue(snap1.cpusChanged());
        assertTrue(snap1.entriesChanged());
        assertTrue(snap1.dispatchesChanged());
        assertEquals(1, snap1.cpus().size());
        assertEquals(1, snap1.dispatches().size());
        DispatchEntry decodedDispatch = snap1.dispatches().getFirst();
        assertEquals(EcoDispatchState.RUNNING, decodedDispatch.state());
        assertTrue(decodedDispatch.hasPartialIssue());
        assertEquals(20L, decodedDispatch.plannedCrafts());
        assertEquals(6L, decodedDispatch.completedCrafts());
        assertEquals(4L, decodedDispatch.inFlightCrafts());
        assertEquals(10L, decodedDispatch.pendingCrafts());
        assertEquals(2, decodedDispatch.lanes().size());
        assertEquals(EcoDispatchState.STALLED, decodedDispatch.lanes().getFirst().state());
        assertEquals(0.5F, decodedDispatch.lanes().get(1).progress(), 0.01F);
        // Sorted by remaining craft count (active + pending + waitingSeed) desc, then stored desc:
        // redstone (50) -> gold (14) -> iron (0, stored 30)
        assertEquals(List.of(redstone, gold, iron), snap1.entries().stream().map(StatusEntry::what).toList());

        // 2. Incremental update: gold updates, iron removed, diamond added as waiting-seed; cpus & dispatches unchanged
        Header header2 = EcoCraftingStatusSyncPayload.createHeader(
            1, true, true, false, false, true,
            new GenericStack(diamond, 1L), 100L, 50L, 6_000_000_000L,
            65536L, 16, 1
        );
        StatusEntry goldUpdated = new StatusEntry(gold, 2L, 2L, 8L, 0L, false, 0.75F);
        StatusEntry diamondSeed = new StatusEntry(diamond, 0L, 0L, 0L, 1L, true, -1.0F);

        EcoCraftingStatusSyncPayload deltaPayload = roundTrip(
            server,
            new EcoCraftingStatusSyncPayload(
                42,
                header2,
                Optional.empty(),
                StatusDelta.incremental(List.of(goldUpdated, diamondSeed), List.of(iron)),
                Optional.empty()
            )
        );
        Snapshot snap2 = state.apply(deltaPayload);
        assertFalse(snap2.cpusChanged());
        assertTrue(snap2.entriesChanged());
        assertFalse(snap2.dispatchesChanged());
        // Unchanged CPUs and dispatches preserved
        assertEquals(List.of(cpu1), snap2.cpus());
        assertEquals(List.of(dispatch1), snap2.dispatches());
        // Sorted order: redstone (50) -> gold (10) -> diamond (1); iron removed
        assertEquals(List.of(redstone, gold, diamond), snap2.entries().stream().map(StatusEntry::what).toList());
        assertEquals(2L, snap2.entries().get(1).activeAmount());
        assertEquals(0.75F, snap2.entries().get(1).dispatchProgress(), 1e-6F);

        // 3. Full reset on CPU switch clears previous entries completely
        Header header3 = EcoCraftingStatusSyncPayload.createHeader(
            2, false, false, false, false, true,
            null, 0L, 0L, 0L,
            16384L, 4, 0
        );
        EcoCraftingStatusSyncPayload resetPayload = roundTrip(
            server,
            new EcoCraftingStatusSyncPayload(
                42,
                header3,
                Optional.empty(),
                StatusDelta.full(List.of()),
                Optional.of(List.of())
            )
        );
        Snapshot snap3 = state.apply(resetPayload);
        assertTrue(snap3.entriesChanged());
        assertTrue(snap3.entries().isEmpty());
        assertTrue(snap3.dispatchesChanged());
        assertTrue(snap3.dispatches().isEmpty());
        assertEquals(2, snap3.selectedCpuSerial());
    }

    @Test
    void statusSortingMatchesVanillaAndDoesNotJumpOnDispatch(MinecraftServer server) {
        AEKey bigScheduled = AEItemKey.of(Items.IRON_INGOT);
        AEKey bigStoredSmallScheduled = AEItemKey.of(Items.GOLD_INGOT);
        AEKey smallActive = AEItemKey.of(Items.DIAMOND);
        AEKey pureStored = AEItemKey.of(Items.REDSTONE);

        List<StatusEntry> beforeDispatch = List.of(
            new StatusEntry(pureStored, 14_000L, 0L, 0L, 0L, false, -1.0F),
            new StatusEntry(smallActive, 0L, 0L, 20L, 0L, false, -1.0F),
            new StatusEntry(bigStoredSmallScheduled, 5_692L, 0L, 584L, 0L, false, -1.0F),
            new StatusEntry(bigScheduled, 2L, 0L, 2_092L, 0L, false, -1.0F)
        );
        List<StatusEntry> afterDispatch = List.of(
            new StatusEntry(pureStored, 14_000L, 0L, 0L, 0L, false, -1.0F),
            new StatusEntry(smallActive, 0L, 4L, 16L, 0L, false, 0.25F),
            new StatusEntry(bigStoredSmallScheduled, 5_692L, 0L, 584L, 0L, false, -1.0F),
            new StatusEntry(bigScheduled, 2L, 0L, 2_092L, 0L, false, -1.0F)
        );

        List<AEKey> expected = List.of(bigScheduled, bigStoredSmallScheduled, smallActive, pureStored);
        assertEquals(
            expected,
            beforeDispatch.stream().sorted(EcoCraftingStatusSyncPayload.STATUS_ENTRY_ORDER).map(StatusEntry::what).toList()
        );
        assertEquals(
            expected,
            afterDispatch.stream().sorted(EcoCraftingStatusSyncPayload.STATUS_ENTRY_ORDER).map(StatusEntry::what).toList()
        );
    }
}
