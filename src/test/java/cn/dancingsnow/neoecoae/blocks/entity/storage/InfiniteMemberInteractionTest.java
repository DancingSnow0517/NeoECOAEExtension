package cn.dancingsnow.neoecoae.blocks.entity.storage;

import cn.dancingsnow.neoecoae.api.storage.IECOStorageCell;
import cn.dancingsnow.neoecoae.multiblock.cluster.NEStorageCluster;
import cn.dancingsnow.neoecoae.util.InventoryTestBootstrap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class InfiniteMemberInteractionTest {
    @BeforeAll
    static void bootstrap() {
        InventoryTestBootstrap.initialize();
    }

    private static void field(Object target, String name, Object value) throws Exception {
        Class<?> type = ECOStorageSystemBlockEntity.class;
        while (type != null) {
            try {
                var field = type.getDeclaredField(name);
                field.setAccessible(true);
                field.set(target, value);
                return;
            } catch (NoSuchFieldException e) {
                type = type.getSuperclass();
            }
        }
        throw new NoSuchFieldException(name);
    }

    @Test
    void controllerDropPreservesBothTokensAndMalformedRosterForRecovery() throws Exception {
        UUID domain = UUID.randomUUID(), current = UUID.randomUUID(), pending = UUID.randomUUID();
        var host = mock(ECOStorageSystemBlockEntity.class, CALLS_REAL_METHODS);
        doNothing().when(host).setChanged();
        field(host, "infiniteDomainId", domain);
        field(host, "legacyMigrationSources", new HashSet<UUID>());
        var saved = new CompoundTag();
        saved.putString("infiniteMigrationSourceIds", "invalid");
        var load = ECOStorageSystemBlockEntity.class.getDeclaredMethod("loadLegacyRoster", CompoundTag.class);
        load.setAccessible(true);
        load.invoke(host, saved);
        assertTrue(host.hasMalformedLegacyRoster());
        host.setInfiniteClaimTokens(current, pending);
        ItemStack drop = new ItemStack(Items.DIRT);
        host.applyInfiniteDomainToControllerDrop(drop);
        var tag = drop.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA).copyTag();
        assertEquals(domain, ECOStorageSystemBlockEntity.readControllerDomain(drop));
        assertEquals(current, tag.read("neoecoae_infinite_controller_claim", net.minecraft.core.UUIDUtil.CODEC).orElseThrow());
        assertEquals(pending, tag.read("neoecoae_infinite_controller_pending_claim", net.minecraft.core.UUIDUtil.CODEC).orElseThrow());
        assertEquals(saved.get("infiniteMigrationSourceIds"), tag.get("infiniteMigrationSourceIds"));
    }

    @Test
    void infiniteInterfaceStorageIncludesSpecialCells() {
        var host = mock(ECOStorageSystemBlockEntity.class);
        when(host.storageHostMode()).thenReturn(cn.dancingsnow.neoecoae.storage.infinite.ECOStorageHostMode.FORMED_INFINITE);
        when(host.canUseHostDomainStorage()).thenReturn(true);
        when(host.canInsertIntoInfiniteDomain()).thenReturn(true);
        var tier = mock(cn.dancingsnow.neoecoae.api.IECOTier.class);
        when(host.getTier()).thenReturn(tier);
        var engine = mock(cn.dancingsnow.neoecoae.storage.infinite.ECOInfiniteStorageEngine.class);
        var domain = mock(appeng.api.storage.MEStorage.class);
        when(host.getInfiniteEngine()).thenReturn(engine);
        when(host.createInfiniteStorageView(engine)).thenReturn(domain);
        var cluster = mock(NEStorageCluster.class);
        var drive = mock(ECODriveBlockEntity.class);
        var cell = mock(IECOStorageCell.class);
        when(host.getCluster()).thenReturn(cluster);
        when(host.isFormed()).thenReturn(true);
        when(cluster.getDrives()).thenReturn(List.of(drive));
        when(drive.isInstalledStorageAvailable()).thenReturn(true);
        when(drive.getCellInventory()).thenReturn(cell);
        when(cell.getTier()).thenReturn(tier);
        when(host.getBlockState()).thenReturn(net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
        var storage = new ECOStorageInterfaceTransfer(host).getStorageInterfaceHostStorage();
        var key = appeng.api.stacks.AEItemKey.of(Items.COBBLESTONE);
        var source = appeng.api.networking.security.IActionSource.empty();
        when(cell.extract(key, 64, appeng.api.config.Actionable.SIMULATE, source)).thenReturn(64L);
        assertNotNull(storage);
        assertEquals(64, storage.extract(key, 64, appeng.api.config.Actionable.SIMULATE, source));
        verify(domain).extract(key, 64, appeng.api.config.Actionable.SIMULATE, source);
    }

    @Test void builtInComponentsUseTheirOwnCountAndCannotBeTaken() {
        var host = mock(ECOStorageSystemBlockEntity.class, CALLS_REAL_METHODS);
        doReturn(63, 64).when(host).getBuiltInInfiniteComponentCount();
        assertFalse(host.hasRequiredInfiniteComponents());
        assertTrue(host.hasRequiredInfiniteComponents());
        assertFalse(host.canExtractInfiniteComponents());
        var stack = mock(ItemStack.class);
        when(stack.is(cn.dancingsnow.neoecoae.all.NETags.Items.INFINITE_CELL_COMPONENTS)).thenReturn(true);
        when(stack.getCount()).thenReturn(63, 64);
        assertFalse(host.hasRequiredInfiniteComponents(stack));
        assertTrue(host.hasRequiredInfiniteComponents(stack));
    }
}
