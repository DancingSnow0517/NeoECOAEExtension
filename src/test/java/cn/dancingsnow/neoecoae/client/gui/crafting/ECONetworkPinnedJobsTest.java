package cn.dancingsnow.neoecoae.client.gui.crafting;

import static appeng.core.network.clientbound.CraftingJobStatusPacket.Status.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import appeng.api.stacks.AEItemKey;
import appeng.core.AEConfig;
import cn.dancingsnow.neoecoae.util.InventoryTestBootstrap;
import java.util.UUID;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class ECONetworkPinnedJobsTest {
    @BeforeAll static void bootstrap() { InventoryTestBootstrap.initialize(); }
    @AfterEach void reset() { ECONetworkPinnedJobs.clear(); }

    @Test void sameProductCanBePendingOnTwoNetworksAndFinishIndependently() {
        var key = AEItemKey.of(Items.IRON_INGOT);
        UUID first = UUID.randomUUID(), second = UUID.randomUUID(), unbound = UUID.randomUUID();
        try (var config = mockStatic(AEConfig.class)) {
            var settings = mock(AEConfig.class);
            config.when(AEConfig::instance).thenReturn(settings);
            when(settings.isPinAutoCraftedItems()).thenReturn(true);
            ECONetworkPinnedJobs.bindJobNetwork(first, 10L);
            ECONetworkPinnedJobs.handleJobStatus(first, key, STARTED);
            assertTrue(ECONetworkPinnedJobs.isPinned(10, key));
            assertFalse(ECONetworkPinnedJobs.isPinned(20, key));
            assertFalse(ECONetworkPinnedJobs.pendingInTerminal(20, key, true));
            assertFalse(ECONetworkPinnedJobs.pendingInTerminal(0, key, true));
            ECONetworkPinnedJobs.bindJobNetwork(second, 20L);
            ECONetworkPinnedJobs.handleJobStatus(second, key, STARTED);
            ECONetworkPinnedJobs.handleJobStatus(first, key, FINISHED);
            ECONetworkPinnedJobs.markPrunable(10, key);
            ECONetworkPinnedJobs.markPrunable(20, key);
            ECONetworkPinnedJobs.prune();
            assertFalse(ECONetworkPinnedJobs.isPinned(10, key));
            assertTrue(ECONetworkPinnedJobs.isPinned(20, key));
            assertFalse(ECONetworkPinnedJobs.hasBoundNetwork(first));
            assertTrue(ECONetworkPinnedJobs.pendingInTerminal(20, key, true));
            ECONetworkPinnedJobs.handleJobStatus(unbound, key, STARTED);
            assertTrue(ECONetworkPinnedJobs.pendingInTerminal(0, key, true));
            assertFalse(ECONetworkPinnedJobs.hasBoundNetwork(unbound));
            ECONetworkPinnedJobs.handleJobStatus(unbound, key, CANCELLED);
            assertFalse(ECONetworkPinnedJobs.pendingInTerminal(10, key, true));
            ECONetworkPinnedJobs.handleJobStatus(second, key, CANCELLED);
            assertFalse(ECONetworkPinnedJobs.pendingInTerminal(20, key, false));
            ECONetworkPinnedJobs.clear();
            assertFalse(ECONetworkPinnedJobs.hasPins(20));
            assertFalse(ECONetworkPinnedJobs.hasBoundNetwork(second));
        }
    }
}
