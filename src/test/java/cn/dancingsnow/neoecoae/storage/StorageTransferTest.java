package cn.dancingsnow.neoecoae.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import appeng.api.behaviors.EmptyingAction;
import appeng.api.config.Actionable;
import appeng.api.networking.energy.IEnergyService;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.MEStorage;
import appeng.core.localization.ButtonToolTips;
import appeng.core.localization.Tooltips;
import appeng.items.storage.StorageCellTooltipComponent;
import appeng.util.ConfigInventory;
import cn.dancingsnow.neoecoae.api.storage.EcoStorageCell;
import cn.dancingsnow.neoecoae.content.storage.StorageContent;
import cn.dancingsnow.neoecoae.ui.kit.EcoFilterSlot;
import cn.dancingsnow.neoecoae.util.EcoStorageTransferEngine;
import cn.dancingsnow.neoecoae.util.StorageFilterSlots;
import com.mojang.serialization.JsonOps;
import it.unimi.dsi.fastutil.objects.Object2LongLinkedOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2LongMap;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Map;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.testframework.junit.EphemeralTestServerProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

@ExtendWith(EphemeralTestServerProvider.class)
final class StorageTransferTest {
    private static final IActionSource SOURCE = IActionSource.empty();

    @Test
    void filterEmptyAllowsAllAndConfiguredMatchesExactKeysAndRoundTripsCodec(MinecraftServer server) {
        AEKey iron = AEItemKey.of(Items.IRON_INGOT);
        AEKey gold = AEItemKey.of(Items.GOLD_INGOT);
        AEKey water = AEFluidKey.of(Fluids.WATER);

        assertTrue(StorageFilterSlots.EMPTY.isEmpty());
        assertTrue(StorageFilterSlots.EMPTY.test(iron));
        assertTrue(StorageFilterSlots.EMPTY.test(water));

        StorageFilterSlots configured = StorageFilterSlots.EMPTY
            .withSlot(0, iron)
            .withSlot(5, water);
        assertTrue(configured.isConfigured());
        assertTrue(configured.test(iron));
        assertTrue(configured.test(water));
        assertFalse(configured.test(gold));

        var ops = server.registryAccess().createSerializationContext(JsonOps.INSTANCE);
        var encoded = StorageFilterSlots.CODEC.encodeStart(ops, configured).getOrThrow();
        StorageFilterSlots decoded = StorageFilterSlots.CODEC.parse(ops, encoded).getOrThrow();
        assertEquals(configured, decoded);
        assertEquals(iron, decoded.get(0));
        assertEquals(water, decoded.get(5));

        StorageFilterSlots cleared = configured.withSlot(0, null).withSlot(5, null);
        assertTrue(cleared.isEmpty());
        assertTrue(cleared.test(gold));
    }

    @Test
    void inputTransferIntoRealStandardCellConservesItemsAndHonorsFilter(MinecraftServer server) {
        AEKey iron = AEItemKey.of(Items.IRON_INGOT);
        AEKey gold = AEItemKey.of(Items.GOLD_INGOT);

        MemoryStorage network = new MemoryStorage(Long.MAX_VALUE);
        network.put(iron, 128L);
        network.put(gold, 64L);

        ItemStack cellStack = new ItemStack(StorageContent.ECO_ITEM_CELL_16M.get());
        EcoStorageCell realCell = StorageContent.ECO_ITEM_CELL_16M.get().openCell(cellStack, null);
        assertNotNull(realCell);

        EcoStorageTransferEngine engine = new EcoStorageTransferEngine();
        StorageFilterSlots onlyIron = StorageFilterSlots.of(Map.of(0, iron));

        long moved = engine.transfer(
            network, null, infiniteEnergy(), realCell,
            true, false, false, SOURCE, onlyIron, 1L, 1, 64L
        );

        assertEquals(128L, moved);
        assertEquals(0L, network.amount(iron));
        assertEquals(128L, realCell.exactAmount(iron).toLongClamped());
        assertEquals(64L, network.amount(gold));
        assertEquals(0L, realCell.exactAmount(gold).toLongClamped());
    }

    @Test
    void partialInsertRollsBackCleanlyWithZeroLoss(MinecraftServer server) {
        AEKey diamond = AEItemKey.of(Items.DIAMOND);
        MemoryStorage network = new MemoryStorage(Long.MAX_VALUE);
        network.put(diamond, 200L);
        // Simulate accepts 200, actual modulate caps at 50 -> engine must roll back 150 to source.
        MEStorage flakyDest = new PartialModulateStorage(50L);

        EcoStorageTransferEngine engine = new EcoStorageTransferEngine();
        long moved = engine.transfer(
            network, null, infiniteEnergy(), flakyDest,
            true, false, false, SOURCE, StorageFilterSlots.EMPTY, 1L, 1, 64L
        );

        assertEquals(50L, moved);
        assertEquals(150L, network.amount(diamond));
    }

    @Test
    void ignoreCreativeInputSkipsRealInfiniteCell(MinecraftServer server) {
        AEKey cobblestone = AEItemKey.of(Items.COBBLESTONE);
        ItemStack infiniteStack = new ItemStack(StorageContent.ECO_INFINITE_ITEM_CELL.get());
        EcoStorageCell infiniteCell = StorageContent.ECO_INFINITE_ITEM_CELL.get().openCell(infiniteStack, null);
        assertNotNull(infiniteCell);

        MemoryStorage host = new MemoryStorage(Long.MAX_VALUE);
        EcoStorageTransferEngine engine = new EcoStorageTransferEngine();
        long moved = engine.transfer(
            infiniteCell, null, infiniteEnergy(), host,
            true, true, false, SOURCE, StorageFilterSlots.EMPTY, 1L, 1, 64L
        );

        assertEquals(0L, moved);
        assertEquals(0L, host.amount(cobblestone));
    }

    @Test
    void infiniteCellsPreserveOrderedKeysAndBuildTooltipImages(MinecraftServer server) {
        ItemStack baseStack = new ItemStack(StorageContent.ECO_INFINITE_ITEM_CELL.get());
        List<AEKey> baseKeys = List.copyOf(StorageContent.ECO_INFINITE_ITEM_CELL.get().suppliedKeys(baseStack));
        assertEquals(
            List.of(
                AEItemKey.of(Items.COBBLESTONE),
                AEFluidKey.of(Fluids.WATER),
                AEFluidKey.of(Fluids.LAVA)
            ),
            baseKeys
        );

        TooltipComponent rawBaseTooltip = StorageContent.ECO_INFINITE_ITEM_CELL.get()
            .getTooltipImage(baseStack)
            .orElse(null);
        assertNotNull(rawBaseTooltip);
        assertTrue(rawBaseTooltip instanceof StorageCellTooltipComponent);
        StorageCellTooltipComponent baseTooltip = (StorageCellTooltipComponent) rawBaseTooltip;
        assertEquals(baseKeys, baseTooltip.content().stream().map(GenericStack::what).toList());
        assertFalse(baseTooltip.hasMoreContent());
        assertFalse(baseTooltip.showAmounts());

        ItemStack creativeStack = new ItemStack(StorageContent.ECO_CREATIVE_STORAGE_CELL.get());
        assertTrue(StorageContent.ECO_CREATIVE_STORAGE_CELL.get().getTooltipImage(creativeStack).isEmpty());

        List<AEKey> creativeExpected = List.of(
            AEItemKey.of(Items.COBBLESTONE),
            AEFluidKey.of(Fluids.WATER),
            AEFluidKey.of(Fluids.LAVA),
            AEItemKey.of(Items.IRON_INGOT),
            AEItemKey.of(Items.GOLD_INGOT),
            AEItemKey.of(Items.DIAMOND),
            AEItemKey.of(Items.EMERALD)
        );
        ConfigInventory cfg = StorageContent.ECO_CREATIVE_STORAGE_CELL.get().getConfigInventory(creativeStack);
        for (int i = 0; i < creativeExpected.size(); i++) {
            cfg.setStack(i, new GenericStack(creativeExpected.get(i), 1L));
        }

        assertEquals(
            creativeExpected,
            List.copyOf(StorageContent.ECO_CREATIVE_STORAGE_CELL.get().suppliedKeys(creativeStack))
        );
        TooltipComponent rawCreativeTooltip = StorageContent.ECO_CREATIVE_STORAGE_CELL.get()
            .getTooltipImage(creativeStack)
            .orElse(null);
        assertNotNull(rawCreativeTooltip);
        StorageCellTooltipComponent creativeTooltip = (StorageCellTooltipComponent) rawCreativeTooltip;
        assertEquals(5, creativeTooltip.content().size());
        assertEquals(
            creativeExpected.subList(0, 5),
            creativeTooltip.content().stream().map(GenericStack::what).toList()
        );
        assertTrue(creativeTooltip.hasMoreContent());
        assertFalse(creativeTooltip.showAmounts());
    }

    @Test
    void outputBatchingDefersSmallStacksUntilIntervalOrFlushThreshold(MinecraftServer server) {
        AEKey coal = AEItemKey.of(Items.COAL);
        MemoryStorage network = new MemoryStorage(Long.MAX_VALUE);
        MemoryStorage host = new MemoryStorage(Long.MAX_VALUE);
        host.put(coal, 10L);

        EcoStorageTransferEngine engine = new EcoStorageTransferEngine();
        // Tick 1: first output is due immediately -> moves 10 and schedules next output at tick 11.
        assertEquals(10L, engine.transfer(
            network, null, infiniteEnergy(), host,
            false, false, false, SOURCE, StorageFilterSlots.EMPTY, 1L, 10, 64L
        ));
        assertEquals(10L, network.amount(coal));

        // Tick 5: small stack (12 < threshold 64) waits until tick 11.
        host.put(coal, 12L);
        assertEquals(0L, engine.transfer(
            network, null, infiniteEnergy(), host,
            false, false, false, SOURCE, StorageFilterSlots.EMPTY, 5L, 10, 64L
        ));
        assertEquals(12L, host.amount(coal));

        // Tick 6: large stack (64 >= threshold 64) flushes early.
        host.put(coal, 64L);
        assertEquals(64L, engine.transfer(
            network, null, infiniteEnergy(), host,
            false, false, false, SOURCE, StorageFilterSlots.EMPTY, 6L, 10, 64L
        ));
        assertEquals(74L, network.amount(coal));
        assertEquals(0L, host.amount(coal));
    }

    @Test
    void waterBucketResolvesFluidEmptyingActionAndZeroAmountDisplay(MinecraftServer server) {
        ItemStack waterBucket = new ItemStack(Items.WATER_BUCKET);
        EmptyingAction emptying = EcoFilterSlot.resolveEmptyingAction(waterBucket, null);
        assertNotNull(emptying);
        assertEquals(AEFluidKey.of(Fluids.WATER), emptying.what());
        var tooltip = Tooltips.getEmptyingTooltip(ButtonToolTips.SetAction, waterBucket, emptying);
        assertEquals(2, tooltip.size());

        ItemStack display = EcoFilterSlot.toDisplayStack(AEFluidKey.of(Fluids.WATER));
        GenericStack unwrapped = GenericStack.unwrapItemStack(display);
        assertNotNull(unwrapped);
        assertEquals(AEFluidKey.of(Fluids.WATER), unwrapped.what());
        assertEquals(0L, unwrapped.amount());
    }

    private static IEnergyService infiniteEnergy() {
        return (IEnergyService) Proxy.newProxyInstance(
            IEnergyService.class.getClassLoader(),
            new Class<?>[]{IEnergyService.class},
            (proxy, method, args) -> switch (method.getName()) {
                case "extractAEPower" -> args[0];
                case "getStoredPower", "getMaxStoredPower", "getEnergyDemand" -> 1_000_000_000.0D;
                case "isNetworkPowered" -> true;
                default -> 0.0D;
            }
        );
    }

    private static final class MemoryStorage implements MEStorage {
        private final Object2LongLinkedOpenHashMap<AEKey> map = new Object2LongLinkedOpenHashMap<>();
        private final long cap;

        private MemoryStorage(long cap) {
            this.cap = cap;
        }

        void put(AEKey key, long amount) {
            map.put(key, amount);
        }

        long amount(AEKey key) {
            return map.getLong(key);
        }

        @Override
        public long insert(AEKey what, long amount, Actionable mode, IActionSource source) {
            long current = map.getLong(what);
            long accepted = Math.min(amount, Math.max(0L, cap - current));
            if (mode == Actionable.MODULATE && accepted > 0L) {
                map.put(what, current + accepted);
            }
            return accepted;
        }

        @Override
        public long extract(AEKey what, long amount, Actionable mode, IActionSource source) {
            long current = map.getLong(what);
            long taken = Math.min(amount, current);
            if (mode == Actionable.MODULATE && taken > 0L) {
                long rem = current - taken;
                if (rem <= 0L) {
                    map.removeLong(what);
                } else {
                    map.put(what, rem);
                }
            }
            return taken;
        }

        @Override
        public void getAvailableStacks(KeyCounter out) {
            for (Object2LongMap.Entry<AEKey> entry : map.object2LongEntrySet()) {
                if (entry.getLongValue() > 0L) {
                    out.add(entry.getKey(), entry.getLongValue());
                }
            }
        }

        @Override
        public Component getDescription() {
            return Component.literal("memory");
        }
    }

    private static final class PartialModulateStorage implements MEStorage {
        private final long modulateCap;

        private PartialModulateStorage(long modulateCap) {
            this.modulateCap = modulateCap;
        }

        @Override
        public long insert(AEKey what, long amount, Actionable mode, IActionSource source) {
            return mode == Actionable.SIMULATE ? amount : Math.min(amount, modulateCap);
        }

        @Override
        public long extract(AEKey what, long amount, Actionable mode, IActionSource source) {
            return 0L;
        }

        @Override
        public void getAvailableStacks(KeyCounter out) {
        }

        @Override
        public Component getDescription() {
            return Component.literal("partial");
        }
    }
}
