package cn.dancingsnow.neoecoae.item.storage;

import appeng.api.config.FuzzyMode;
import appeng.api.ids.AEComponents;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.api.storage.cells.CellState;
import appeng.api.upgrades.IUpgradeInventory;
import appeng.api.upgrades.UpgradeInventories;
import appeng.core.AEConfig;
import appeng.items.contents.CellConfig;
import appeng.items.storage.StorageCellTooltipComponent;
import appeng.util.ConfigInventory;
import cn.dancingsnow.neoecoae.api.storage.EcoCellType;
import cn.dancingsnow.neoecoae.api.storage.EcoStorageCell;
import cn.dancingsnow.neoecoae.api.storage.IEcoStorageCellItem;
import cn.dancingsnow.neoecoae.api.tier.EcoTierSpec;
import cn.dancingsnow.neoecoae.content.NEDataComponents;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.SequencedSet;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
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
 * Reusable base class for unbounded ECO storage matrices backed by {@link EcoInfiniteKeyStorage}.
 *
 * <ul>
 *   <li>Construct with a fixed {@code Supplier<SequencedSet<AEKey>>} for immutable infinite resource
 *       matrices (e.g., Cobblestone / Water / Lava, or addon-defined ordered resource sets).</li>
 *   <li>Use {@link #creative} for a player-partitioned Creative Storage Matrix whose supplied key set
 *       comes dynamically from AE2's {@link CellConfig} in slot order.</li>
 * </ul>
 */
public class EcoInfiniteKeyCellItem extends Item implements IEcoStorageCellItem {
    private static final int UPGRADE_SLOTS = 4;
    private static final int DEFAULT_MAX_TOOLTIP_CONTENT = 5;

    private final Supplier<EcoTierSpec> tierSupplier;
    private final Supplier<? extends EcoCellType> cellTypeSupplier;
    private final Function<ItemStack, SequencedSet<AEKey>> keysProvider;
    private final boolean creativePartitioned;

    /**
     * Creates an immutable fixed-resource infinite storage matrix for {@code fixedKeysSupplier}.
     */
    public EcoInfiniteKeyCellItem(
        Properties properties,
        Supplier<EcoTierSpec> tierSupplier,
        Supplier<? extends EcoCellType> cellTypeSupplier,
        Supplier<? extends SequencedSet<AEKey>> fixedKeysSupplier
    ) {
        this(
            properties,
            tierSupplier,
            cellTypeSupplier,
            stack -> copyOrdered(fixedKeysSupplier.get()),
            false
        );
    }

    protected EcoInfiniteKeyCellItem(
        Properties properties,
        Supplier<EcoTierSpec> tierSupplier,
        Supplier<? extends EcoCellType> cellTypeSupplier,
        Function<ItemStack, SequencedSet<AEKey>> keysProvider,
        boolean creativePartitioned
    ) {
        super(properties.stacksTo(1).component(NEDataComponents.CELL_PRIORITY.get(), 0));
        this.tierSupplier = tierSupplier;
        this.cellTypeSupplier = cellTypeSupplier;
        this.keysProvider = keysProvider;
        this.creativePartitioned = creativePartitioned;
    }

    /**
     * Builds an unmodifiable ordered key set preserving the exact argument order.
     */
    public static SequencedSet<AEKey> orderedKeys(AEKey... keys) {
        SequencedSet<AEKey> ordered = new LinkedHashSet<>(keys.length);
        Collections.addAll(ordered, keys);
        return Collections.unmodifiableSequencedSet(ordered);
    }

    private static SequencedSet<AEKey> copyOrdered(Set<AEKey> keys) {
        if (keys.isEmpty()) {
            return Collections.unmodifiableSequencedSet(new LinkedHashSet<>());
        }
        return Collections.unmodifiableSequencedSet(new LinkedHashSet<>(keys));
    }

    /**
     * Creates a configurable Creative Storage Matrix whose supplied keys come from {@link CellConfig}.
     */
    public static EcoInfiniteKeyCellItem creative(
        Properties properties,
        Supplier<EcoTierSpec> tierSupplier,
        Supplier<? extends EcoCellType> cellTypeSupplier
    ) {
        return new EcoInfiniteKeyCellItem(
            properties,
            tierSupplier,
            cellTypeSupplier,
            stack -> {
                ConfigInventory config = CellConfig.create(stack);
                SequencedSet<AEKey> ordered = new LinkedHashSet<>();
                for (int i = 0; i < config.size(); i++) {
                    AEKey key = config.getKey(i);
                    if (key != null) {
                        ordered.add(key);
                    }
                }
                return Collections.unmodifiableSequencedSet(ordered);
            },
            true
        );
    }

    public boolean isCreativePartitioned() {
        return creativePartitioned;
    }

    public SequencedSet<AEKey> suppliedKeys(ItemStack stack) {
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
    public Optional<TooltipComponent> getTooltipImage(ItemStack stack) {
        boolean showUpgrades = true;
        boolean showContent = true;
        int maxShown = DEFAULT_MAX_TOOLTIP_CONTENT;
        AEConfig config = AEConfig.instance();
        if (config != null) {
            try {
                showUpgrades = config.isTooltipShowCellUpgrades();
                showContent = config.isTooltipShowCellContent();
                maxShown = Math.max(0, config.getTooltipMaxCellContentShown());
            } catch (IllegalStateException ignored) {
                // Client ModConfigSpec is not loaded on dedicated servers or headless server tests.
            }
        }

        List<ItemStack> upgrades = new ArrayList<>();
        if (!isCreativePartitioned() && showUpgrades) {
            for (ItemStack upgrade : getUpgrades(stack)) {
                if (!upgrade.isEmpty()) {
                    upgrades.add(upgrade);
                }
            }
        }

        List<GenericStack> content = Collections.emptyList();
        boolean hasMoreContent = false;
        if (showContent) {
            SequencedSet<AEKey> keys = suppliedKeys(stack);
            if (!keys.isEmpty()) {
                if (maxShown > 0) {
                    content = new ArrayList<>(Math.min(keys.size(), maxShown));
                    for (AEKey key : keys) {
                        if (content.size() >= maxShown) {
                            hasMoreContent = true;
                            break;
                        }
                        content.add(new GenericStack(key, 1L));
                    }
                } else {
                    hasMoreContent = true;
                }
            }
        }

        if (upgrades.isEmpty() && content.isEmpty() && !hasMoreContent) {
            return Optional.empty();
        }
        return Optional.of(new StorageCellTooltipComponent(upgrades, content, hasMoreContent, false));
    }

    @Override
    public void appendHoverText(
        ItemStack stack,
        TooltipContext context,
        TooltipDisplay tooltipDisplay,
        Consumer<Component> lines,
        TooltipFlag flag
    ) {
        int offset = openCell(stack, null).priority();
        if (offset != 0) {
            String formatted = offset > 0 ? "+" + offset : Integer.toString(offset);
            lines.accept(Component.translatable("tooltip.neoecoae.cell.priority", formatted)
                .withStyle(ChatFormatting.GRAY));
        }
    }
}
