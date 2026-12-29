package cn.dancingsnow.neoecoae.integration.common;

import appeng.api.upgrades.Upgrades;
import appeng.core.definitions.AEItems;
import appeng.core.localization.GuiText;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;

/**
 * Shared common-side registration utilities for optional storage-cell integrations.
 */
public final class IntegrationCellHelpers {
    private IntegrationCellHelpers() {
    }

    /**
     * Registers standard AE2 storage-cell upgrade cards on {@code cells} during {@link FMLCommonSetupEvent}.
     */
    public static void registerCellUpgrades(
        IEventBus modBus,
        List<? extends Supplier<? extends Item>> cells,
        boolean allowFuzzy,
        boolean allowEqualDistribution
    ) {
        if (cells.isEmpty()) {
            return;
        }
        List<Supplier<? extends Item>> copy = List.copyOf(cells);
        modBus.addListener((FMLCommonSetupEvent event) -> event.enqueueWork(() -> {
            String group = GuiText.StorageCells.getTranslationKey();
            for (Supplier<? extends Item> cellSupplier : copy) {
                Item cell = cellSupplier.get();
                Upgrades.add(AEItems.INVERTER_CARD, cell, 1, group);
                Upgrades.add(AEItems.VOID_CARD, cell, 1, group);
                if (allowEqualDistribution) {
                    Upgrades.add(AEItems.EQUAL_DISTRIBUTION_CARD, cell, 1, group);
                }
                if (allowFuzzy) {
                    Upgrades.add(AEItems.FUZZY_CARD, cell, 1, group);
                }
            }
        }));
    }
}
