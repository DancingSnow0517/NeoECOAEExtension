package cn.dancingsnow.neoecoae.integration.dataenergistics;

import appeng.items.materials.MaterialItem;
import cn.dancingsnow.neoecoae.all.NECreativeTabs;
import cn.dancingsnow.neoecoae.api.ECOTier;
import com.tterrag.registrate.providers.ProviderType;
import com.tterrag.registrate.util.entry.ItemEntry;
import com.tterrag.registrate.util.nullness.NonNullBiConsumer;
import net.minecraft.world.item.Rarity;

import static cn.dancingsnow.neoecoae.NeoECOAE.REGISTRATE;

/** Names are supplied by NELangGenerator, including runs without Data Energistics. */
public class NEDataItems {
    static {
        REGISTRATE.defaultCreativeTab(NECreativeTabs.ECO);
    }

    public static final ItemEntry<MaterialItem> ECO_DATA_CELL_HOUSING = REGISTRATE
        .item("eco_data_cell_housing", MaterialItem::new)
        .setData(ProviderType.LANG, NonNullBiConsumer.noop())
        .model((ctx, prov) -> {})
        .register();

    public static final ItemEntry<ECODataStorageCellItem> ECO_DATA_CELL_16M = REGISTRATE
        .item("eco_data_storage_cell_16m", p -> new ECODataStorageCellItem(
            p,
            ECOTier.L4
        ))
        .properties(p -> p.stacksTo(1).rarity(Rarity.UNCOMMON))
        .setData(ProviderType.LANG, NonNullBiConsumer.noop())
        .model((ctx, prov) -> {})
        .register();

    public static final ItemEntry<ECODataStorageCellItem> ECO_DATA_CELL_64M = REGISTRATE
        .item("eco_data_storage_cell_64m", p -> new ECODataStorageCellItem(
            p,
            ECOTier.L6
        ))
        .properties(p -> p.stacksTo(1).rarity(Rarity.RARE))
        .setData(ProviderType.LANG, NonNullBiConsumer.noop())
        .model((ctx, prov) -> {})
        .register();

    public static final ItemEntry<ECODataStorageCellItem> ECO_DATA_CELL_256M = REGISTRATE
        .item("eco_data_storage_cell_256m", p -> new ECODataStorageCellItem(
            p,
            ECOTier.L9
        ))
        .properties(p -> p.stacksTo(1).rarity(Rarity.EPIC))
        .setData(ProviderType.LANG, NonNullBiConsumer.noop())
        .model((ctx, prov) -> {})
        .register();

    public static void register() {
    }
}
