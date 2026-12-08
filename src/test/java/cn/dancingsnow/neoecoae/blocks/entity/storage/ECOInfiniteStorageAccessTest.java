package cn.dancingsnow.neoecoae.blocks.entity.storage;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.MEStorage;
import cn.dancingsnow.neoecoae.api.storage.ECOBigIntegerStorage;
import cn.dancingsnow.neoecoae.crafting.amount.ExactAmount;
import cn.dancingsnow.neoecoae.crafting.display.terminal.CombinedExactAmountSource;
import cn.dancingsnow.neoecoae.storage.infinite.*;
import cn.dancingsnow.neoecoae.multiblock.cluster.NEStorageCluster;
import cn.dancingsnow.neoecoae.util.InventoryTestBootstrap;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class ECOInfiniteStorageAccessTest {
    @BeforeAll static void bootstrap() { InventoryTestBootstrap.initialize(); }

    @Test void qualificationFreezesAndRemountsTheSameDomainWithoutRevivingAnyOldView(
            @org.junit.jupiter.api.io.TempDir java.nio.file.Path world) throws Exception {
        var host = mock(ECOStorageSystemBlockEntity.class);
        var controller = new ECOInfiniteStorageModeController(host);
        var transfer = new ECOStorageInterfaceTransfer(host);
        var level = mock(ServerLevel.class);
        var server = mock(net.minecraft.server.MinecraftServer.class);
        var diskData = mock(net.minecraft.world.level.storage.SavedDataStorage.class);
        when(server.isSameThread()).thenReturn(true);
        when(server.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT)).thenReturn(world);
        when(server.getDataStorage()).thenReturn(diskData);
        when(diskData.computeIfAbsent(any())).thenReturn(ECOInfiniteStorageData.createNew());
        when(server.getLevel(net.minecraft.world.level.Level.OVERWORLD)).thenReturn(level);
        when(level.getServer()).thenReturn(server);
        when(level.dimension()).thenReturn(net.minecraft.world.level.Level.OVERWORLD);
        when(level.registryAccess()).thenReturn(net.minecraft.core.RegistryAccess.EMPTY);
        when(host.getLevel()).thenReturn(level);
        when(host.getBlockPos()).thenReturn(net.minecraft.core.BlockPos.ZERO);
        when(host.getBlockState()).thenReturn(Blocks.STONE.defaultBlockState());
        when(host.getTier()).thenReturn(cn.dancingsnow.neoecoae.api.ECOTier.L9);
        when(host.isFormed()).thenReturn(true);
        when(host.storageFaults()).thenReturn(new cn.dancingsnow.neoecoae.storage.StorageFaults());
        when(host.storageInterfaceTransfer()).thenReturn(transfer);
        when(host.canUseHostDomainStorage()).thenAnswer(call -> controller.canAccess());
        when(host.getInfiniteEngine()).thenAnswer(call -> controller.getEngine());
        when(host.createInfiniteStorageView(any())).thenAnswer(call -> controller.createStorageView(call.getArgument(0)));
        when(host.isInfiniteDiskOccupied(any())).thenAnswer(call -> controller.occupies(call.getArgument(0)));
        var mode = new java.util.concurrent.atomic.AtomicReference<>(ECOStorageHostMode.UNFORMED);
        when(host.storageHostMode()).thenAnswer(call -> mode.get());
        doAnswer(call -> { mode.set(call.getArgument(0)); return null; }).when(host).setStorageHostMode(any());
        doCallRealMethod().when(host).setInfiniteDomainId(any());
        doCallRealMethod().when(host).setInfiniteClaimTokens(any(), any());
        when(host.infiniteDomainId()).thenCallRealMethod();
        when(host.infiniteClaimToken()).thenCallRealMethod();
        var cluster = mock(NEStorageCluster.class);
        when(host.getCluster()).thenReturn(cluster);
        var drives = new ArrayList<ECODriveBlockEntity>();
        for (int i = 0; i < 12; ++i) {
            var drive = mock(ECODriveBlockEntity.class);
            drives.add(drive);
            when(drive.refreshInfiniteQualification(host)).thenReturn(true);
        }
        when(cluster.getDrives()).thenReturn(drives);
        var last = drives.removeLast();
        try {
            when(host.hasRequiredInfiniteComponents()).thenReturn(true);
            controller.membersChanged();
            assertEquals(1, controller.missingDisks());
            assertNull(host.infiniteDomainId());
            drives.add(last);
            when(host.hasRequiredInfiniteComponents()).thenReturn(false);
            controller.membersChanged();
            assertNull(host.infiniteDomainId());
            when(host.hasRequiredInfiniteComponents()).thenReturn(true);
            controller.membersChanged();
            assertTimeout(java.time.Duration.ofSeconds(8), () -> {
                for (int i = 0; i < 300 && !controller.canAccess(); i++) { Thread.sleep(10); controller.update(); }
                assertTrue(controller.canAccess(), () -> host.storageFaults().toString());
            });
            var id = host.infiniteDomainId();
            assertNotNull(id);
            assertTrue(controller.occupies(last));
            MEStorage domain = controller.createStorageView(controller.getEngine());
            var key = AEItemKey.of(Items.STONE);
            var source = IActionSource.empty();
            var quantity = BigInteger.ONE.shiftLeft(80).add(BigInteger.ONE);
            assertEquals(quantity, ECOBigIntegerStorage.insert(domain, key, quantity, Actionable.MODULATE, source));
            MEStorage combined = transfer.getStorageInterfaceHostStorage();
            assertNotNull(combined);
            drives.remove(last);
            controller.membersChanged();
            assertFalse(controller.occupies(last));
            assertOfflineView(domain, key);
            assertOfflineView(combined, key);
            var replacement = mock(ECODriveBlockEntity.class);
            drives.add(replacement);
            when(replacement.refreshInfiniteQualification(host)).thenReturn(true);
            controller.membersChanged();
            assertTrue(controller.canAccess());
            assertEquals(id, host.infiniteDomainId());
            assertEquals(quantity, controller.getEngine().getAmount(key).toBigInteger());
            assertOfflineView(domain, key);
            assertOfflineView(combined, key);
            var fresh = controller.createStorageView(controller.getEngine());
            assertEquals(1L, fresh.extract(key, 1, Actionable.MODULATE, source));
            when(host.hasRequiredInfiniteComponents()).thenReturn(false);
            controller.membersChanged();
            assertOfflineView(fresh, key);
            when(host.hasRequiredInfiniteComponents()).thenReturn(true);
            controller.membersChanged();
            assertTrue(controller.canAccess());
            var reissued = controller.createStorageView(controller.getEngine());
            controller.release();
            assertOfflineView(reissued, key);
            assertEquals(0, ECOInfiniteStorageDomains.mountedHosts(server, id));
        } finally {
            ECOInfiniteStorageDomains.onServerStopped(server);
        }
    }

    private static void assertOfflineView(MEStorage storage, AEKey key) {
        var source = IActionSource.empty();
        for (var mode : Actionable.values()) {
            assertEquals(0, storage.insert(key, 1, mode, source));
            assertEquals(0, storage.extract(key, 1, mode, source));
            assertEquals(BigInteger.ZERO, ECOBigIntegerStorage.insert(storage, key,
                    BigInteger.valueOf(Long.MAX_VALUE).add(BigInteger.ONE), mode, source));
        }
        assertTrue(storage.getAvailableStacks().isEmpty());
        assertFalse(storage.isPreferredStorageFor(key, source));
        var exactSource = (CombinedExactAmountSource) storage;
        Map<AEKey, ExactAmount> exact = new HashMap<>();
        exactSource.neoecoae$visitExactAmounts(exact::put);
        assertTrue(exact.isEmpty());
        var visible = new KeyCounter();
        exactSource.neoecoae$listWithExactAmounts(visible, exact::put);
        assertTrue(visible.isEmpty());
        assertTrue(exact.isEmpty());
    }

}
