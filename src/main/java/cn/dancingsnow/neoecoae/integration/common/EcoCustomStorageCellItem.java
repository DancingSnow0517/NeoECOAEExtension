package cn.dancingsnow.neoecoae.integration.common;

import appeng.api.config.FuzzyMode;
import appeng.api.ids.AEComponents;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.api.storage.cells.CellState;
import appeng.api.upgrades.IUpgradeInventory;
import appeng.api.upgrades.UpgradeInventories;
import appeng.core.AEConfig;
import appeng.core.localization.Tooltips;
import appeng.items.contents.CellConfig;
import appeng.items.storage.StorageCellTooltipComponent;
import appeng.util.ConfigInventory;
import cn.dancingsnow.neoecoae.api.math.ExactAmount;
import cn.dancingsnow.neoecoae.api.storage.EcoStorageCell;
import cn.dancingsnow.neoecoae.api.storage.IEcoStorageCellItem;
import cn.dancingsnow.neoecoae.api.storage.KeyedEcoCellType;
import cn.dancingsnow.neoecoae.api.tier.EcoTierSpec;
import cn.dancingsnow.neoecoae.content.NEDataComponents;
import cn.dancingsnow.neoecoae.item.storage.EcoStandardCellInventory;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import org.jspecify.annotations.Nullable;

/**
 * Reusable configurable base class for integration ECO Storage Matrix items (both finite high-byte
 * cells such as Quantum matrices and unbounded-capacity finite-type cells such as Digital Singularity).
 */
public class EcoCustomStorageCellItem extends Item implements IEcoStorageCellItem {
    public static final int DEFAULT_UPGRADE_SLOTS = 4;

    private final Supplier<EcoTierSpec> tierSupplier;
    private final Supplier<? extends KeyedEcoCellType> cellTypeSupplier;
    private final long totalBytes;
    private final int bytesPerType;
    private final double idleDrain;
    private final int upgradeSlots;
    private final boolean unboundedCapacity;
    private final boolean infiniteStorageEligible;

    public EcoCustomStorageCellItem(
        Properties properties,
        Supplier<EcoTierSpec> tierSupplier,
        Supplier<? extends KeyedEcoCellType> cellTypeSupplier,
        long totalBytes,
        int bytesPerType,
        double idleDrain,
        boolean unboundedCapacity,
        boolean infiniteStorageEligible
    ) {
        this(
            properties,
            tierSupplier,
            cellTypeSupplier,
            totalBytes,
            bytesPerType,
            idleDrain,
            DEFAULT_UPGRADE_SLOTS,
            unboundedCapacity,
            infiniteStorageEligible
        );
    }

    public EcoCustomStorageCellItem(
        Properties properties,
        Supplier<EcoTierSpec> tierSupplier,
        Supplier<? extends KeyedEcoCellType> cellTypeSupplier,
        long totalBytes,
        int bytesPerType,
        double idleDrain,
        int upgradeSlots,
        boolean unboundedCapacity,
        boolean infiniteStorageEligible
    ) {
        super(properties.stacksTo(1).component(NEDataComponents.CELL_PRIORITY.get(), 0));
        this.tierSupplier = tierSupplier;
        this.cellTypeSupplier = cellTypeSupplier;
        this.totalBytes = unboundedCapacity ? Long.MAX_VALUE : totalBytes;
        this.bytesPerType = bytesPerType;
        this.idleDrain = idleDrain;
        this.upgradeSlots = upgradeSlots;
        this.unboundedCapacity = unboundedCapacity;
        this.infiniteStorageEligible = !unboundedCapacity && infiniteStorageEligible;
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
        return totalBytes;
    }

    @Override
    public int bytesPerType() {
        return bytesPerType;
    }

    @Override
    public double idleDrain() {
        return idleDrain;
    }

    @Override
    public boolean isInfinite() {
        return false;
    }

    @Override
    public boolean isUnboundedCapacity() {
        return unboundedCapacity;
    }

    @Override
    public boolean isInfiniteStorageEligible() {
        return infiniteStorageEligible;
    }

    @Override
    public EcoStorageCell openCell(ItemStack stack, @Nullable Runnable onChanged) {
        return unboundedCapacity
            ? new EcoUnboundedStorageCell(stack, this, onChanged)
            : new EcoStandardCellInventory(stack, this, onChanged);
    }

    @Override
    public CellState getStatus(ItemStack stack) {
        return unboundedCapacity
            ? EcoUnboundedStorageCell.inspectStatus(stack, this)
            : EcoStandardCellInventory.inspectStatus(stack, this);
    }

    @Override
    public ConfigInventory getConfigInventory(ItemStack stack) {
        return CellConfig.create(Set.of(cellType().keyType()), stack, Math.min(63, cellType().maxTypes()));
    }

    @Override
    public IUpgradeInventory getUpgrades(ItemStack stack) {
        return UpgradeInventories.forItem(stack, upgradeSlots);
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
        if (!unboundedCapacity) {
            lines.accept(Tooltips.bytesUsed(cell.usedBytes(), cell.totalBytes()));
        }
        lines.accept(Tooltips.typesUsed(cell.usedTypes(), cell.totalTypes()));
        if (cell.priority() != 0) {
            String formatted = cell.priority() > 0 ? "+" + cell.priority() : Integer.toString(cell.priority());
            lines.accept(Component.translatable("tooltip.neoecoae.cell.priority", formatted)
                .withStyle(ChatFormatting.GRAY));
        }
        if (unboundedCapacity && cell instanceof EcoUnboundedStorageCell unbounded) {
            for (var entry : unbounded.exactEntries().entrySet()) {
                ExactAmount amt = entry.getValue();
                if (!amt.fitsInLong()) {
                    lines.accept(entry.getKey().getDisplayName().copy()
                        .append(": " + amt)
                        .withStyle(ChatFormatting.GRAY));
                }
            }
        }
    }

    @Override
    public Optional<TooltipComponent> getTooltipImage(ItemStack stack) {
        if (!AEConfig.instance().isTooltipShowCellContent()) {
            return Optional.empty();
        }
        EcoStorageCell cell = openCell(stack, null);
        var available = cell.getAvailableStacks();
        List<GenericStack> content = new ArrayList<>();
        for (var entry : available) {
            content.add(new GenericStack(entry.getKey(), entry.getLongValue()));
        }
        ConfigInventory config = getConfigInventory(stack);
        for (int i = 0; i < config.size(); i++) {
            AEKey key = config.getKey(i);
            if (key != null && available.get(key) <= 0L) {
                content.add(new GenericStack(key, 0L));
            }
        }
        if (content.isEmpty()) {
            return Optional.empty();
        }
        content.sort(Comparator.comparingLong(GenericStack::amount).reversed());
        int maxShown = Math.max(1, AEConfig.instance().getTooltipMaxCellContentShown());
        boolean hasMore = content.size() > maxShown;
        if (hasMore) {
            content.subList(maxShown, content.size()).clear();
        }
        List<ItemStack> upgrades = new ArrayList<>();
        if (AEConfig.instance().isTooltipShowCellUpgrades()) {
            getUpgrades(stack).forEach(upgrades::add);
        }
        return Optional.of(new StorageCellTooltipComponent(upgrades, content, hasMore, true));
    }
}
