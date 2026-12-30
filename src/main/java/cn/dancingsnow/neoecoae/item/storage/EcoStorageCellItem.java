package cn.dancingsnow.neoecoae.item.storage;

import appeng.api.config.FuzzyMode;
import appeng.api.ids.AEComponents;
import appeng.api.storage.cells.CellState;
import appeng.api.upgrades.IUpgradeInventory;
import appeng.api.upgrades.UpgradeInventories;
import appeng.core.localization.Tooltips;
import appeng.items.contents.CellConfig;
import appeng.util.ConfigInventory;
import cn.dancingsnow.neoecoae.api.storage.EcoStorageCell;
import cn.dancingsnow.neoecoae.api.storage.IEcoStorageCellItem;
import cn.dancingsnow.neoecoae.api.storage.KeyedEcoCellType;
import cn.dancingsnow.neoecoae.api.tier.EcoTierSpec;
import cn.dancingsnow.neoecoae.content.NEDataComponents;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import org.jspecify.annotations.Nullable;

/**
 * Standard L4 / L6 / L9 ECO Storage Matrix item (16M / 64M / 256M Item or Fluid).
 */
public class EcoStorageCellItem extends Item implements IEcoStorageCellItem {
    public static final int UPGRADE_SLOTS = 4;

    private final Supplier<EcoTierSpec> tierSupplier;
    private final Supplier<? extends KeyedEcoCellType> cellTypeSupplier;

    public EcoStorageCellItem(
        Properties properties,
        Supplier<EcoTierSpec> tierSupplier,
        Supplier<? extends KeyedEcoCellType> cellTypeSupplier
    ) {
        super(properties.stacksTo(1).component(NEDataComponents.CELL_PRIORITY.get(), 0));
        this.tierSupplier = tierSupplier;
        this.cellTypeSupplier = cellTypeSupplier;
    }

    @Override
    public EcoTierSpec tier() {
        return tierSupplier.get();
    }

    @Override
    public KeyedEcoCellType cellType() {
        return cellTypeSupplier.get();
    }

    @Override
    public long totalBytes() {
        return tier().storageTotalBytes();
    }

    @Override
    public int bytesPerType() {
        return 1 << (12 + tier().level());
    }

    @Override
    public double idleDrain() {
        return (double) totalBytes() / (1 << 20);
    }

    @Override
    public boolean isInfinite() {
        return false;
    }

    @Override
    public boolean isInfiniteStorageEligible() {
        return true;
    }

    @Override
    public EcoStorageCell openCell(ItemStack stack, @Nullable Runnable onChanged) {
        return new EcoStandardCellInventory(stack, this, onChanged);
    }

    @Override
    public CellState getStatus(ItemStack stack) {
        return EcoStandardCellInventory.inspectStatus(stack, this);
    }

    @Override
    public ConfigInventory getConfigInventory(ItemStack stack) {
        return CellConfig.create(Set.of(cellType().keyType()), stack);
    }

    @Override
    public IUpgradeInventory getUpgrades(ItemStack stack) {
        return UpgradeInventories.forItem(stack, UPGRADE_SLOTS);
    }

    @Override
    public FuzzyMode getFuzzyMode(ItemStack stack) {
        FuzzyMode mode = stack.get(AEComponents.STORAGE_CELL_FUZZY_MODE);
        return mode == null ? FuzzyMode.IGNORE_ALL : mode;
    }

    @Override
    public void setFuzzyMode(ItemStack stack, FuzzyMode mode) {
        stack.set(AEComponents.STORAGE_CELL_FUZZY_MODE, mode);
    }

    @Override
    public void appendHoverText(
        ItemStack stack,
        TooltipContext context,
        TooltipDisplay tooltipDisplay,
        Consumer<Component> lines,
        TooltipFlag flag
    ) {
        EcoStorageCell cell = openCell(stack, null);
        lines.accept(Tooltips.bytesUsed(cell.usedBytes(), cell.totalBytes()));
        lines.accept(Tooltips.typesUsed(cell.usedTypes(), cell.totalTypes()));
        if (cell.priority() != 0) {
            String formatted = cell.priority() > 0 ? "+" + cell.priority() : Integer.toString(cell.priority());
            lines.accept(Component.translatable("tooltip.neoecoae.cell.priority", formatted)
                .withStyle(ChatFormatting.GRAY));
        }
    }
}
