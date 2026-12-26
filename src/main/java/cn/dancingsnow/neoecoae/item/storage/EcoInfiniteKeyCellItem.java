package cn.dancingsnow.neoecoae.item.storage;

import appeng.api.config.FuzzyMode;
import appeng.api.ids.AEComponents;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.api.storage.cells.CellState;
import appeng.api.upgrades.IUpgradeInventory;
import appeng.api.upgrades.UpgradeInventories;
import appeng.items.contents.CellConfig;
import appeng.util.ConfigInventory;
import cn.dancingsnow.neoecoae.api.storage.EcoCellType;
import cn.dancingsnow.neoecoae.api.storage.EcoStorageCell;
import cn.dancingsnow.neoecoae.api.storage.IEcoStorageCellItem;
import cn.dancingsnow.neoecoae.api.tier.EcoTierSpec;
import cn.dancingsnow.neoecoae.content.NEDataComponents;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import org.jspecify.annotations.Nullable;

/**
 * Reusable base class for unbounded ECO storage matrices backed by {@link EcoInfiniteKeyStorage}.
 *
 * <ul>
 *   <li>Construct with a fixed {@code Supplier<Set<AEKey>>} for immutable infinite resource matrices
 *       (e.g., Water / Cobblestone / Lava, or addon-defined resource sets without duplicating logic).</li>
 *   <li>Use {@link #creative} for a player-partitioned Creative Storage Matrix whose supplied key set
 *       comes dynamically from AE2's {@link CellConfig}.</li>
 * </ul>
 */
public class EcoInfiniteKeyCellItem extends Item implements IEcoStorageCellItem {
    private static final int UPGRADE_SLOTS = 4;

    private final Supplier<EcoTierSpec> tierSupplier;
    private final Supplier<EcoCellType> cellTypeSupplier;
    private final Function<ItemStack, Set<AEKey>> keysProvider;
    private final boolean creativePartitioned;
    private final String tooltipKeyPrefix;

    /**
     * Creates an immutable fixed-resource infinite storage matrix for {@code fixedKeysSupplier}.
     */
    public EcoInfiniteKeyCellItem(
        Properties properties,
        Supplier<EcoTierSpec> tierSupplier,
        Supplier<EcoCellType> cellTypeSupplier,
        Supplier<Set<AEKey>> fixedKeysSupplier,
        String tooltipKeyPrefix
    ) {
        this(
            properties,
            tierSupplier,
            cellTypeSupplier,
            stack -> Set.copyOf(fixedKeysSupplier.get()),
            false,
            tooltipKeyPrefix
        );
    }

    protected EcoInfiniteKeyCellItem(
        Properties properties,
        Supplier<EcoTierSpec> tierSupplier,
        Supplier<EcoCellType> cellTypeSupplier,
        Function<ItemStack, Set<AEKey>> keysProvider,
        boolean creativePartitioned,
        String tooltipKeyPrefix
    ) {
        super(properties.stacksTo(1).component(NEDataComponents.CELL_PRIORITY.get(), 0));
        this.tierSupplier = tierSupplier;
        this.cellTypeSupplier = cellTypeSupplier;
        this.keysProvider = keysProvider;
        this.creativePartitioned = creativePartitioned;
        this.tooltipKeyPrefix = tooltipKeyPrefix;
    }

    /**
     * Creates a configurable Creative Storage Matrix whose supplied keys come from {@link CellConfig}.
     */
    public static EcoInfiniteKeyCellItem creative(
        Properties properties,
        Supplier<EcoTierSpec> tierSupplier,
        Supplier<EcoCellType> cellTypeSupplier
    ) {
        return new EcoInfiniteKeyCellItem(
            properties,
            tierSupplier,
            cellTypeSupplier,
            stack -> Set.copyOf(CellConfig.create(stack).keySet()),
            true,
            "tooltip.neoecoae.creative_cell"
        );
    }

    public boolean isCreativePartitioned() {
        return creativePartitioned;
    }

    public Set<AEKey> suppliedKeys(ItemStack stack) {
        return keysProvider.apply(stack);
    }

    @Override
    public EcoTierSpec tier() {
        return tierSupplier.get();
    }

    @Override
    public EcoCellType cellType() {
        return cellTypeSupplier.get();
    }

    @Override
    public long totalBytes() {
        return Long.MAX_VALUE;
    }

    @Override
    public int bytesPerType() {
        return 1 << (12 + tier().level());
    }

    @Override
    public double idleDrain() {
        return isCreativePartitioned() ? 0.0D : (double) tier().storageTotalBytes() / (1 << 20);
    }

    @Override
    public boolean isInfinite() {
        return true;
    }

    @Override
    public boolean isInfiniteStorageEligible() {
        return false;
    }

    @Override
    public EcoStorageCell openCell(ItemStack stack, @Nullable Runnable onChanged) {
        return new EcoInfiniteKeyStorage(stack, this, suppliedKeys(stack));
    }

    @Override
    public CellState getStatus(ItemStack stack) {
        if (isCreativePartitioned()) {
            var configured = stack.get(AEComponents.STORAGE_CELL_CONFIG_INV);
            if (configured == null || configured.isEmpty()) {
                return CellState.EMPTY;
            }
            for (GenericStack entry : configured) {
                if (entry != null) {
                    return CellState.NOT_EMPTY;
                }
            }
            return CellState.EMPTY;
        }
        return suppliedKeys(stack).isEmpty() ? CellState.EMPTY : CellState.NOT_EMPTY;
    }

    @Override
    public boolean isEditable(ItemStack stack) {
        return isCreativePartitioned();
    }

    @Override
    public ConfigInventory getConfigInventory(ItemStack stack) {
        if (isCreativePartitioned()) {
            return CellConfig.create(stack);
        }
        Set<AEKey> fixed = suppliedKeys(stack);
        return ConfigInventory.configTypes(Math.max(1, fixed.size()))
            .slotFilter(fixed::contains)
            .build();
    }

    @Override
    public IUpgradeInventory getUpgrades(ItemStack stack) {
        return isCreativePartitioned()
            ? UpgradeInventories.empty()
            : UpgradeInventories.forItem(stack, UPGRADE_SLOTS);
    }

    @Override
    public FuzzyMode getFuzzyMode(ItemStack stack) {
        return FuzzyMode.IGNORE_ALL;
    }

    @Override
    public void setFuzzyMode(ItemStack stack, FuzzyMode mode) {
    }

    @Override
    public void appendHoverText(
        ItemStack stack,
        TooltipContext context,
        TooltipDisplay tooltipDisplay,
        Consumer<Component> lines,
        TooltipFlag flag
    ) {
        if (isCreativePartitioned()) {
            Set<AEKey> keys = suppliedKeys(stack);
            lines.accept(Component.translatable(tooltipKeyPrefix + ".header")
                .withStyle(ChatFormatting.LIGHT_PURPLE));
            lines.accept(Component.translatable(tooltipKeyPrefix + ".configured", keys.size())
                .withStyle(ChatFormatting.GRAY));
        } else {
            lines.accept(Component.translatable(tooltipKeyPrefix + ".contents")
                .withStyle(ChatFormatting.AQUA));
            lines.accept(Component.translatable(tooltipKeyPrefix + ".unbounded")
                .withStyle(ChatFormatting.GRAY));
        }
        int offset = openCell(stack, null).priority();
        if (offset != 0) {
            String formatted = offset > 0 ? "+" + offset : Integer.toString(offset);
            lines.accept(Component.translatable("tooltip.neoecoae.cell.priority", formatted)
                .withStyle(ChatFormatting.GRAY));
        }
    }
}
