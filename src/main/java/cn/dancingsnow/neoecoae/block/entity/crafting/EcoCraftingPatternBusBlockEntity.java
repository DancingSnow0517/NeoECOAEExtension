package cn.dancingsnow.neoecoae.block.entity.crafting;

import appeng.api.config.Setting;
import appeng.api.config.Settings;
import appeng.api.config.YesNo;
import appeng.api.crafting.IPatternDetails;
import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.implementations.blockentities.PatternContainerGroup;
import appeng.api.inventories.BaseInternalInventory;
import appeng.api.inventories.InternalInventory;
import appeng.api.networking.IGrid;
import appeng.api.networking.crafting.ICraftingProvider;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;
import appeng.api.util.IConfigManager;
import appeng.api.util.IConfigurableObject;
import appeng.blockentity.crafting.IMolecularAssemblerSupportedPattern;
import appeng.helpers.patternprovider.PatternContainer;
import appeng.menu.AutoCraftingMenu;
import appeng.util.inv.AppEngInternalInventory;
import appeng.util.inv.InternalInventoryHost;
import appeng.util.inv.filter.IAEItemFilter;
import cn.dancingsnow.neoecoae.api.crafting.EcoMachineProgress;
import cn.dancingsnow.neoecoae.api.crafting.IEcoBatchCraftingProvider;
import cn.dancingsnow.neoecoae.api.crafting.IEcoCraftingProgressProvider;
import cn.dancingsnow.neoecoae.api.crafting.IEcoPatternStorage;
import cn.dancingsnow.neoecoae.computation.engine.exec.CompiledExecutionPlan;
import cn.dancingsnow.neoecoae.config.NEServerConfig;
import cn.dancingsnow.neoecoae.content.crafting.CraftingContent;
import cn.dancingsnow.neoecoae.crafting.EcoCraftingCoolingController;
import cn.dancingsnow.neoecoae.ui.crafting.CraftingPatternManagerPanel;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.syncdata.annotation.DescSynced;
import com.lowdragmc.lowdraglib2.syncdata.annotation.Persisted;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;
import org.jspecify.annotations.Nullable;

/**
 * ECO - FD Smart Pattern Bus storing molecular-assembler crafting patterns and exposing them to AE2
 * via {@link ICraftingProvider} and {@link PatternContainer}.
 */
public final class EcoCraftingPatternBusBlockEntity extends CraftingMemberBlockEntity
    implements InternalInventoryHost, IEcoBatchCraftingProvider, IEcoCraftingProgressProvider,
        IEcoPatternStorage, IConfigurableObject, PatternContainer {
    public static final int ROW_SIZE = 9;
    public static final int COL_SIZE = 7;
    public static final int SLOTS_PER_PAGE = NEServerConfig.PATTERN_BUS_SLOTS_PER_PAGE;
    public static final int MAX_SLOTS = SLOTS_PER_PAGE * NEServerConfig.PATTERN_BUS_MAX_PAGES;

    private final AppEngInternalInventory backingInventory = new AppEngInternalInventory(this, MAX_SLOTS);
    private final InternalInventory activeView = new ActiveSliceInventory();
    private final IConfigManager configManager;
    private final List<IPatternDetails> cachedPatterns = new ArrayList<>();
    private boolean patternsDirty = true;

    @Persisted(key = "priority")
    @DescSynced
    private int priority = 0;

    @DescSynced
    private YesNo syncedShowInTerminal = YesNo.YES;

    public EcoCraftingPatternBusBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
        this.configManager = IConfigManager.builder(this::onConfigChanged)
            .registerSetting(Settings.PATTERN_ACCESS_TERMINAL, YesNo.YES)
            .build();
        this.backingInventory.setFilter(new IAEItemFilter() {
            @Override
            public boolean allowInsert(InternalInventory inv, int slot, ItemStack stack) {
                return slot >= 0 && slot < activeSlotCount() && isSupportedPattern(stack);
            }
        });
        this.getMainNode()
            .setIdlePowerUsage(16.0D)
            .addService(ICraftingProvider.class, this)
            .addService(IEcoPatternStorage.class, this);
    }

    public int activeSlotCount() {
        return Math.clamp(NEServerConfig.patternBusSlotCount(), SLOTS_PER_PAGE, MAX_SLOTS);
    }

    public InternalInventory patternInventory() {
        return activeView;
    }

    @Override
    public IConfigManager getConfigManager() {
        return configManager;
    }

    public int getPriority() {
        return priority;
    }

    public void setPriority(int newValue) {
        if (this.priority == newValue) {
            return;
        }
        this.priority = newValue;
        saveChanges();
        markForUpdate();
        if (level != null && !level.isClientSide()) {
            ICraftingProvider.requestUpdate(getMainNode());
        }
    }

    public void changePriority(int delta) {
        long next = Math.clamp((long) this.priority + delta, Integer.MIN_VALUE, Integer.MAX_VALUE);
        setPriority((int) next);
    }

    @Override
    public int getPatternPriority() {
        return priority;
    }

    public YesNo getShowInAccessTerminal() {
        if (level != null && level.isClientSide()) {
            return syncedShowInTerminal;
        }
        return configManager.getSetting(Settings.PATTERN_ACCESS_TERMINAL);
    }

    public void togglePatternAccessTerminal() {
        configManager.putSetting(
            Settings.PATTERN_ACCESS_TERMINAL,
            getShowInAccessTerminal() == YesNo.YES ? YesNo.NO : YesNo.YES
        );
    }

    private void onConfigChanged(IConfigManager manager, Setting<?> setting) {
        syncedShowInTerminal = configManager.getSetting(Settings.PATTERN_ACCESS_TERMINAL);
        saveChanges();
        markForUpdate();
    }

    @Override
    public boolean isVisibleInTerminal() {
        return getShowInAccessTerminal() == YesNo.YES;
    }

    public boolean isSupportedPattern(ItemStack stack) {
        if (stack.isEmpty() || !PatternDetailsHelper.isEncodedPattern(stack)) {
            return false;
        }
        if (level == null) {
            return true;
        }
        return PatternDetailsHelper.decodePattern(stack, level) instanceof IMolecularAssemblerSupportedPattern;
    }

    @Override
    public boolean canAcceptPattern(ItemStack stack) {
        if (!isSupportedPattern(stack)) {
            return false;
        }
        EcoCraftingSystemBlockEntity controller = findController();
        return controller != null && controller.isMultiblockFormed();
    }

    @Override
    public boolean containsPattern(ItemStack pattern) {
        if (pattern.isEmpty()) {
            return false;
        }
        int limit = activeSlotCount();
        for (int i = 0; i < limit; i++) {
            ItemStack existing = backingInventory.getStackInSlot(i);
            if (!existing.isEmpty() && ItemStack.isSameItemSameComponents(existing, pattern)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Inserts a molecular-assembler pattern into the first free slot if not already present in the
     * cluster/logical-network pattern domain.
     */
    @Override
    public boolean insertPattern(ItemStack stack) {
        if (!isSupportedPattern(stack)) {
            return false;
        }
        EcoCraftingSystemBlockEntity controller = findController();
        if (controller != null) {
            for (EcoCraftingPatternBusBlockEntity bus : controller.patternDomainBuses()) {
                if (bus.containsPattern(stack)) {
                    return false;
                }
            }
        } else if (containsPattern(stack)) {
            return false;
        }
        ItemStack remainder = activeView.addItems(stack.copyWithCount(1));
        return remainder.isEmpty();
    }

    private void rebuildPatternCache() {
        cachedPatterns.clear();
        patternsDirty = false;
        if (level == null) {
            return;
        }
        int limit = activeSlotCount();
        for (int i = 0; i < limit; i++) {
            ItemStack stack = backingInventory.getStackInSlot(i);
            if (stack.isEmpty()) {
                continue;
            }
            IPatternDetails decoded = PatternDetailsHelper.decodePattern(stack, level);
            if (decoded instanceof IMolecularAssemblerSupportedPattern) {
                cachedPatterns.add(decoded);
            }
        }
    }

    @Override
    public List<IPatternDetails> getAvailablePatterns() {
        if (patternsDirty) {
            rebuildPatternCache();
        }
        return cachedPatterns;
    }

    @Override
    public boolean isBusy() {
        EcoCraftingSystemBlockEntity controller = findController();
        return controller == null || !controller.hasAvailableDispatchWorker();
    }

    @Override
    public boolean pushPattern(IPatternDetails patternDetails, KeyCounter[] inputHolder) {
        if (!(patternDetails instanceof IMolecularAssemblerSupportedPattern assemblerPattern)) {
            return false;
        }
        EcoCraftingSystemBlockEntity controller = findController();
        if (controller == null || !controller.isMultiblockFormed()) {
            return false;
        }
        EcoCraftingWorkerBlockEntity worker = controller.findAvailableDispatchWorker();
        if (worker == null) {
            return false;
        }
        return worker.pushPattern(assemblerPattern, inputHolder);
    }

    @Override
    public long maxBatchSize(IPatternDetails patternDetails) {
        if (!(patternDetails instanceof IMolecularAssemblerSupportedPattern)) {
            return 0L;
        }
        EcoCraftingSystemBlockEntity controller = findController();
        if (controller == null || !controller.isMultiblockFormed()) {
            return 0L;
        }
        int perWorker = controller.batchPerWorkerCapacity();
        if (perWorker <= 0) {
            return 0L;
        }
        return controller.hasAvailableDispatchWorker() ? perWorker : 0L;
    }

    @Override
    public long totalParallelCapacity(IPatternDetails patternDetails) {
        if (!(patternDetails instanceof IMolecularAssemblerSupportedPattern)) {
            return 0L;
        }
        EcoCraftingSystemBlockEntity controller = findController();
        if (controller == null || !controller.isMultiblockFormed()) {
            return 0L;
        }
        int perWorker = controller.batchPerWorkerCapacity();
        if (perWorker <= 0) {
            return 0L;
        }
        long totalWorkers = controller.dispatchCandidateWorkers().size();
        return CompiledExecutionPlan.saturatingMul(totalWorkers, perWorker);
    }

    @Override
    public long pushPatternBatch(IPatternDetails patternDetails, KeyCounter[] unitInputs, long maxBatchCount) {
        if (!(patternDetails instanceof IMolecularAssemblerSupportedPattern assemblerPattern)
            || maxBatchCount <= 0L
            || level == null) {
            return 0L;
        }
        EcoCraftingSystemBlockEntity controller = findController();
        if (controller == null || !controller.isMultiblockFormed()) {
            return 0L;
        }
        int perWorkerCap = controller.batchPerWorkerCapacity();
        if (perWorkerCap <= 0) {
            return 0L;
        }

        // Assemble a single representative craft ONCE for the entire batch dispatch.
        TransientCraftingContainer grid = new TransientCraftingContainer(new AutoCraftingMenu(), 3, 3);
        assemblerPattern.fillCraftingGrid(unitInputs, grid::setItem);
        var craftInput = grid.asCraftInput();
        ItemStack result = assemblerPattern.assemble(craftInput, level);
        if (result.isEmpty()) {
            return 0L;
        }

        List<GenericStack> unitOutputs = new ArrayList<>();
        addUnitItemStack(unitOutputs, result);
        NonNullList<ItemStack> remainingItems = assemblerPattern.getRemainingItems(craftInput);
        for (ItemStack rem : remainingItems) {
            addUnitItemStack(unitOutputs, rem);
        }
        List<GenericStack> unitGridInputs = new ArrayList<>();
        for (int i = 0; i < grid.getContainerSize(); i++) {
            addUnitItemStack(unitGridInputs, grid.getItem(i));
        }
        if (unitOutputs.isEmpty()) {
            return 0L;
        }

        long maxSafeScale = perWorkerCap;
        for (GenericStack s : unitOutputs) {
            if (s.amount() > 0L) {
                maxSafeScale = Math.min(maxSafeScale, Long.MAX_VALUE / s.amount());
            }
        }
        for (GenericStack s : unitGridInputs) {
            if (s.amount() > 0L) {
                maxSafeScale = Math.min(maxSafeScale, Long.MAX_VALUE / s.amount());
            }
        }
        boolean virtual = controller.isFullVirtualCraftingMode();
        if (controller.isActiveCooling() && !virtual) {
            maxSafeScale = Math.min(
                maxSafeScale,
                Integer.MAX_VALUE / EcoCraftingCoolingController.NORMAL_COOLANT_PER_CRAFT
            );
        }
        if (maxSafeScale <= 0L) {
            return 0L;
        }

        // Fill ONE free FX worker lane per batch push so the CPU executor can fairly interleave
        // multiple parallel branches across all FX workers in the same tick.
        EcoCraftingWorkerBlockEntity worker = controller.findAvailableDispatchWorker();
        if (worker == null) {
            return 0L;
        }
        long workerBatch = Math.min(maxBatchCount, maxSafeScale);
        if (worker.startBatch(
            patternDetails.getDefinition(),
            scaleStacks(unitOutputs, workerBatch),
            scaleStacks(unitGridInputs, workerBatch),
            workerBatch,
            virtual
        )) {
            return workerBatch;
        }
        // If active cooling is running low, fall back to a smaller coolant-affordable batch once.
        if (controller.isActiveCooling() && !virtual) {
            long coolantMax = Math.min(
                workerBatch - 1L,
                (long) controller.localAvailableCoolant(
                    Integer.MAX_VALUE,
                    controller.capabilitySnapshot().effectiveOverclock()
                ) / EcoCraftingCoolingController.NORMAL_COOLANT_PER_CRAFT
            );
            if (coolantMax > 0L && worker.startBatch(
                patternDetails.getDefinition(),
                scaleStacks(unitOutputs, coolantMax),
                scaleStacks(unitGridInputs, coolantMax),
                coolantMax,
                false
            )) {
                return coolantMax;
            }
        }
        return 0L;
    }

    @Override
    public @Nullable EcoMachineProgress queryPatternProgress(IPatternDetails pattern) {
        EcoCraftingSystemBlockEntity controller = findController();
        return controller != null ? controller.queryPatternProgress(pattern) : null;
    }

    @Override
    public int laneCapacity() {
        EcoCraftingSystemBlockEntity controller = findController();
        return controller != null ? controller.laneCapacity() : 1;
    }

    @Override
    public @Nullable Component craftingMachineName() {
        EcoCraftingSystemBlockEntity controller = findController();
        return controller != null ? controller.craftingMachineName() : getBlockState().getBlock().getName();
    }

    @Override
    public @Nullable ItemStack craftingMachineIcon() {
        EcoCraftingSystemBlockEntity controller = findController();
        if (controller != null) {
            return new ItemStack(controller.getBlockState().getBlock().asItem());
        }
        return new ItemStack(getBlockState().getBlock().asItem());
    }

    @Override
    public @Nullable Object craftingMachineKey() {
        EcoCraftingSystemBlockEntity controller = findController();
        return controller != null ? controller.craftingMachineKey() : null;
    }

    private static void addUnitItemStack(List<GenericStack> out, ItemStack stack) {
        if (stack.isEmpty()) {
            return;
        }
        AEItemKey key = AEItemKey.of(stack);
        if (key != null) {
            out.add(new GenericStack(key, stack.getCount()));
        }
    }

    private static List<GenericStack> scaleStacks(List<GenericStack> stacks, long factor) {
        List<GenericStack> scaled = new ArrayList<>(stacks.size());
        for (GenericStack s : stacks) {
            scaled.add(new GenericStack(s.what(), s.amount() * factor));
        }
        return scaled;
    }

    @Override
    public @Nullable IGrid getGrid() {
        return getMainNode().getGrid();
    }

    @Override
    public InternalInventory getTerminalPatternInventory() {
        return activeView;
    }

    @Override
    public long getTerminalSortOrder() {
        return getBlockPos().asLong();
    }

    @Override
    public PatternContainerGroup getTerminalGroup() {
        EcoCraftingSystemBlockEntity controller = findController();
        if (controller != null) {
            Block block = controller.getBlockState().getBlock();
            if (block != Blocks.AIR) {
                return new PatternContainerGroup(AEItemKey.of(block.asItem()), block.getName(), List.of());
            }
        }
        return new PatternContainerGroup(
            AEItemKey.of(CraftingContent.CRAFTING_PATTERN_BUS.get().asItem()),
            CraftingContent.CRAFTING_PATTERN_BUS.get().getName(),
            List.of()
        );
    }

    @Override
    public void saveChangedInventory(AppEngInternalInventory inv) {
        saveChanges();
    }

    @Override
    public void onChangeInventory(AppEngInternalInventory inv, int slot) {
        patternsDirty = true;
        if (level != null && !level.isClientSide()) {
            ICraftingProvider.requestUpdate(getMainNode());
        }
    }

    public ModularUI createUI(Player player) {
        return CraftingPatternManagerPanel.createForPatternBus(this, player);
    }

    @Override
    protected void onControllerChanged(@Nullable BlockPos previous, @Nullable BlockPos current) {
        super.onControllerChanged(previous, current);
        if (level != null && !level.isClientSide()) {
            ICraftingProvider.requestUpdate(getMainNode());
        }
    }

    @Override
    public void onReady() {
        super.onReady();
        patternsDirty = true;
        ICraftingProvider.requestUpdate(getMainNode());
    }

    @Override
    public void addAdditionalDrops(Level level, BlockPos pos, List<ItemStack> drops) {
        super.addAdditionalDrops(level, pos, drops);
        for (int i = 0; i < backingInventory.size(); i++) {
            ItemStack stack = backingInventory.getStackInSlot(i);
            if (!stack.isEmpty()) {
                drops.add(stack.copy());
            }
        }
    }

    @Override
    public void clearContent() {
        super.clearContent();
        backingInventory.clear();
        patternsDirty = true;
    }

    @Override
    public void saveCustomPersistedData(ValueOutput out, boolean forDrop) {
        super.saveCustomPersistedData(out, forDrop);
        configManager.writeToNBT(out);
        if (!forDrop) {
            backingInventory.writeToNBT(out, "patterns");
        }
    }

    @Override
    public void loadCustomPersistedData(ValueInput in) {
        super.loadCustomPersistedData(in);
        configManager.readFromNBT(in);
        syncedShowInTerminal = configManager.getSetting(Settings.PATTERN_ACCESS_TERMINAL);
        backingInventory.readFromNBT(in, "patterns");
        patternsDirty = true;
    }

    private final class ActiveSliceInventory extends BaseInternalInventory {
        @Override
        public int size() {
            return activeSlotCount();
        }

        @Override
        public ItemStack getStackInSlot(int slotIndex) {
            return slotIndex >= 0 && slotIndex < size()
                ? backingInventory.getStackInSlot(slotIndex)
                : ItemStack.EMPTY;
        }

        @Override
        public void setItemDirect(int slotIndex, ItemStack stack) {
            if (slotIndex >= 0 && slotIndex < size()) {
                backingInventory.setItemDirect(slotIndex, stack);
            }
        }

        @Override
        public int getSlotLimit(int slot) {
            return 1;
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return slot >= 0 && slot < size() && isSupportedPattern(stack);
        }

        @Override
        protected ResourceHandler<ItemResource> createResourceHandler() {
            ResourceHandler<ItemResource> delegate = backingInventory.toResourceHandler();
            return new ResourceHandler<>() {
                @Override
                public int size() {
                    return ActiveSliceInventory.this.size();
                }

                @Override
                public ItemResource getResource(int index) {
                    Objects.checkIndex(index, size());
                    return delegate.getResource(index);
                }

                @Override
                public long getAmountAsLong(int index) {
                    Objects.checkIndex(index, size());
                    return delegate.getAmountAsLong(index);
                }

                @Override
                public long getCapacityAsLong(int index, ItemResource resource) {
                    Objects.checkIndex(index, size());
                    return delegate.getCapacityAsLong(index, resource);
                }

                @Override
                public boolean isValid(int index, ItemResource resource) {
                    Objects.checkIndex(index, size());
                    return delegate.isValid(index, resource);
                }

                @Override
                public int insert(int index, ItemResource resource, int amount, TransactionContext transaction) {
                    Objects.checkIndex(index, size());
                    return delegate.insert(index, resource, amount, transaction);
                }

                @Override
                public int extract(int index, ItemResource resource, int amount, TransactionContext transaction) {
                    Objects.checkIndex(index, size());
                    return delegate.extract(index, resource, amount, transaction);
                }
            };
        }
    }
}
