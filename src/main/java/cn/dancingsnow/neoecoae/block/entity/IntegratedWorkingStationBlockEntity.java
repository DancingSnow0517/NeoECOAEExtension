package cn.dancingsnow.neoecoae.block.entity;

import appeng.api.behaviors.ExternalStorageStrategy;
import appeng.api.config.Actionable;
import appeng.api.config.PowerMultiplier;
import appeng.api.config.Setting;
import appeng.api.config.Settings;
import appeng.api.config.YesNo;
import appeng.api.inventories.ISegmentedInventory;
import appeng.api.inventories.InternalInventory;
import appeng.api.networking.IGridNode;
import appeng.api.networking.energy.IEnergyService;
import appeng.api.networking.energy.IEnergySource;
import appeng.api.networking.security.IActionSource;
import appeng.api.networking.ticking.IGridTickable;
import appeng.api.networking.ticking.TickRateModulation;
import appeng.api.networking.ticking.TickingRequest;
import appeng.api.orientation.BlockOrientation;
import appeng.api.orientation.RelativeSide;
import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKeyType;
import appeng.api.storage.MEStorage;
import appeng.api.upgrades.IUpgradeInventory;
import appeng.api.upgrades.IUpgradeableObject;
import appeng.api.upgrades.UpgradeInventories;
import appeng.api.util.AECableType;
import appeng.api.util.IConfigManager;
import appeng.api.util.IConfigurableObject;
import appeng.blockentity.grid.AENetworkedPoweredBlockEntity;
import appeng.core.definitions.AEItems;
import appeng.me.storage.CompositeStorage;
import appeng.parts.automation.StackWorldBehaviors;
import appeng.util.SettingsFrom;
import appeng.util.inv.AppEngInternalInventory;
import appeng.util.inv.CombinedInternalInventory;
import appeng.util.inv.FilteredInternalInventory;
import appeng.util.inv.filter.AEItemFilters;
import cn.dancingsnow.neoecoae.api.component.AutoExportSides;
import cn.dancingsnow.neoecoae.block.IntegratedWorkingStationBlock;
import cn.dancingsnow.neoecoae.content.NEDataComponents;
import cn.dancingsnow.neoecoae.content.NERecipes;
import cn.dancingsnow.neoecoae.content.workstation.WorkstationContent;
import cn.dancingsnow.neoecoae.recipe.IntegratedWorkingStationRecipe;
import cn.dancingsnow.neoecoae.ui.workstation.IntegratedWorkstationViewModel;
import cn.dancingsnow.neoecoae.util.WorkstationSpeedCurve;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.common.crafting.SizedIngredient;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.fluid.FluidStacksResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;
import org.jspecify.annotations.Nullable;

/**
 * Standalone Integrated Working Station block entity.
 * Strictly isolated from the multiblock Large Integrated Working Station (never a base class).
 */
public final class IntegratedWorkingStationBlockEntity extends AENetworkedPoweredBlockEntity
    implements IGridTickable, IUpgradeableObject, IConfigurableObject, IntegratedWorkstationViewModel {

    public static final int INPUT_SLOTS = 9;
    public static final int OUTPUT_SLOTS = 1;
    public static final int UPGRADE_SLOTS = 4;
    public static final int TANK_CAPACITY = 64_000;
    public static final int MAX_POWER_STORAGE = 16_000_000;

    private final IUpgradeInventory upgrades;
    private final IConfigManager configManager;

    private final AppEngInternalInventory inputInv = new AppEngInternalInventory(this, INPUT_SLOTS, 64);
    private final AppEngInternalInventory outputInv = new AppEngInternalInventory(this, OUTPUT_SLOTS, 64);
    private final InternalInventory combinedInv = new CombinedInternalInventory(inputInv, outputInv);
    private final InternalInventory exposedInv = new CombinedInternalInventory(
        new FilteredInternalInventory(inputInv, AEItemFilters.INSERT_ONLY),
        new FilteredInternalInventory(outputInv, AEItemFilters.EXTRACT_ONLY)
    );

    private final FluidStacksResourceHandler inputTank = new FluidStacksResourceHandler(1, TANK_CAPACITY) {
        @Override
        protected void onContentsChanged(int index, FluidStack previousContents) {
            onTankChanged();
        }
    };

    private final FluidStacksResourceHandler outputTank = new FluidStacksResourceHandler(1, TANK_CAPACITY) {
        @Override
        protected void onContentsChanged(int index, FluidStack previousContents) {
            onTankChanged();
        }
    };

    private final ResourceHandler<FluidResource> exposedFluidHandler = new ExposedFluidHandler();

    private boolean working = false;
    private boolean autoExport = false;
    private AutoExportSides allowOutputs = AutoExportSides.all();

    private boolean recipeDirty = true;
    private @Nullable Identifier activeRecipeId;
    private @Nullable IntegratedWorkingStationRecipe cachedRecipe;
    private int activeTotalSteps;
    private int activeTotalEnergy;
    private int progressStep;
    private double paidEnergy;

    private final Map<Direction, Map<AEKeyType, ExternalStorageStrategy>> exportStrategies =
        new EnumMap<>(Direction.class);

    public IntegratedWorkingStationBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState blockState) {
        super(type, pos, blockState);
        this.getMainNode().setIdlePowerUsage(0).addService(IGridTickable.class, this);
        this.setInternalMaxPower(MAX_POWER_STORAGE);
        this.upgrades = UpgradeInventories.forMachine(
            WorkstationContent.INTEGRATED_WORKING_STATION.get(),
            UPGRADE_SLOTS,
            this::onUpgradesChanged
        );
        this.configManager = IConfigManager.builder(this::onConfigChanged)
            .registerSetting(Settings.AUTO_EXPORT, YesNo.NO)
            .build();
        this.setPowerSides(getGridConnectableSides(getOrientation()));
    }

    @Override
    public boolean isValidBlockState(BlockState state) {
        return super.isValidBlockState(state)
            && (!state.hasProperty(IntegratedWorkingStationBlock.FORMED)
                || !state.getValue(IntegratedWorkingStationBlock.FORMED));
    }

    /**
     * Ejects standalone items and upgrades before morphing into the formed 3x2x2 Large Working Station so
     * zero items are ever lost, and returns stored AE power to hand off to the new large controller BE.
     */
    public double prepareMorphToLarge(ServerLevel serverLevel) {
        double carriedEnergy = getAECurrentPower();
        List<ItemStack> drops = new ArrayList<>();
        for (ItemStack stack : inputInv) {
            if (!stack.isEmpty()) {
                drops.add(stack.copy());
            }
        }
        for (ItemStack stack : outputInv) {
            if (!stack.isEmpty()) {
                drops.add(stack.copy());
            }
        }
        for (ItemStack stack : upgrades) {
            if (!stack.isEmpty()) {
                drops.add(stack.copy());
            }
        }
        inputInv.clear();
        outputInv.clear();
        upgrades.clear();
        for (ItemStack drop : drops) {
            net.minecraft.world.Containers.dropItemStack(
                serverLevel,
                worldPosition.getX() + 0.5,
                worldPosition.getY() + 0.5,
                worldPosition.getZ() + 0.5,
                drop
            );
        }
        return carriedEnergy;
    }

    public void acceptCarriedEnergyFromDisband(double carriedEnergy) {
        if (carriedEnergy > 0.0) {
            injectAEPower(Math.min(carriedEnergy, MAX_POWER_STORAGE), Actionable.MODULATE);
        }
    }

    @Override
    public Set<Direction> getGridConnectableSides(BlockOrientation orientation) {
        return EnumSet.allOf(Direction.class);
    }

    @Override
    public void onReady() {
        super.onReady();
        this.setPowerSides(getGridConnectableSides(getOrientation()));
        this.onGridConnectableSidesChanged();
    }

    @Override
    public AECableType getCableConnectionType(Direction dir) {
        return AECableType.COVERED;
    }

    public ResourceHandler<FluidResource> getExposedFluidHandler(@Nullable Direction side) {
        return exposedFluidHandler;
    }

    @Override
    public InternalInventory getInternalInventory() {
        return combinedInv;
    }

    @Override
    protected InternalInventory getExposedInventoryForSide(Direction facing) {
        return exposedInv;
    }

    @Override
    public @Nullable InternalInventory getSubInventory(Identifier id) {
        if (id.equals(ISegmentedInventory.STORAGE)) {
            return combinedInv;
        }
        if (id.equals(ISegmentedInventory.UPGRADES)) {
            return upgrades;
        }
        return super.getSubInventory(id);
    }

    @Override
    public IUpgradeInventory getUpgrades() {
        return upgrades;
    }

    @Override
    public IConfigManager getConfigManager() {
        return configManager;
    }

    public boolean isWorking() {
        return working;
    }

    private void setWorking(boolean working) {
        if (this.working == working) {
            return;
        }
        this.working = working;
        updateWorkingBlockState(working);
        markForUpdate();
    }

    private void updateWorkingBlockState(boolean working) {
        if (this.level == null || this.notLoaded() || this.isRemoved()) {
            return;
        }
        BlockState current = this.level.getBlockState(this.worldPosition);
        if (current.getBlock() instanceof IntegratedWorkingStationBlock) {
            BlockState updated = current.setValue(IntegratedWorkingStationBlock.WORKING, working);
            if (updated != current) {
                this.level.setBlock(this.worldPosition, updated, Block.UPDATE_CLIENTS);
            }
        }
    }

    private void wakeGrid() {
        getMainNode().ifPresent((grid, node) -> grid.getTickManager().wakeDevice(node));
    }

    private void onUpgradesChanged() {
        saveChanges();
        wakeGrid();
    }

    private void onTankChanged() {
        this.recipeDirty = true;
        saveChanges();
        markForUpdate();
        wakeGrid();
    }

    @Override
    public void onChangeInventory(AppEngInternalInventory inv, int slot) {
        this.recipeDirty = true;
        wakeGrid();
    }

    private void onConfigChanged(IConfigManager manager, Setting<?> setting) {
        if (setting == Settings.AUTO_EXPORT) {
            this.autoExport = manager.getSetting(Settings.AUTO_EXPORT) == YesNo.YES;
            wakeGrid();
        }
        saveChanges();
    }

    // -------------------------------------------------------------------------
    // Persistence & AE2 Memory Card settings
    // -------------------------------------------------------------------------

    @Override
    protected void saveVisualState(ValueOutput output) {
        super.saveVisualState(output);
        output.putBoolean("working", this.working);
    }

    @Override
    protected void loadVisualState(ValueInput input) {
        super.loadVisualState(input);
        setWorking(input.getBooleanOr("working", false));
    }

    @Override
    public void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        inputTank.serialize(output.child("inputTank"));
        outputTank.serialize(output.child("outputTank"));
        upgrades.writeToNBT(output, "upgrades");
        configManager.writeToNBT(output);
        output.store("allowOutputs", AutoExportSides.CODEC, allowOutputs);
        if (activeRecipeId != null && (progressStep > 0 || paidEnergy > 0.0)) {
            ValueOutput job = output.child("job");
            job.putString("recipe", activeRecipeId.toString());
            job.putInt("steps", activeTotalSteps);
            job.putInt("energy", activeTotalEnergy);
            job.putDouble("paid", paidEnergy);
            job.putInt("progress", progressStep);
        }
    }

    @Override
    public void loadTag(ValueInput input) {
        super.loadTag(input);
        inputTank.deserialize(input.childOrEmpty("inputTank"));
        outputTank.deserialize(input.childOrEmpty("outputTank"));
        upgrades.readFromNBT(input, "upgrades");
        configManager.readFromNBT(input);
        this.autoExport = configManager.getSetting(Settings.AUTO_EXPORT) == YesNo.YES;
        this.allowOutputs = input.read("allowOutputs", AutoExportSides.CODEC).orElse(AutoExportSides.all());
        resetActiveJob();
        input.child("job").ifPresent(job -> {
            Identifier parsedId = job.getString("recipe").map(Identifier::tryParse).orElse(null);
            int steps = job.getIntOr("steps", 0);
            int energy = job.getIntOr("energy", 0);
            double paid = job.getDoubleOr("paid", 0.0);
            int progress = job.getIntOr("progress", 0);
            if (parsedId != null
                && steps > 0
                && energy >= 0
                && progress >= 0 && progress <= steps
                && Double.isFinite(paid) && paid >= 0.0 && paid <= energy) {
                this.activeRecipeId = parsedId;
                this.activeTotalSteps = steps;
                this.activeTotalEnergy = energy;
                this.paidEnergy = paid;
                this.progressStep = progress;
            }
        });
    }

    @Override
    public void addAdditionalDrops(Level level, BlockPos pos, List<ItemStack> drops) {
        super.addAdditionalDrops(level, pos, drops);
        for (ItemStack upgrade : upgrades) {
            if (!upgrade.isEmpty()) {
                drops.add(upgrade);
            }
        }
    }

    @Override
    public void clearContent() {
        super.clearContent();
        clearInputFluid();
        clearOutputFluid();
        upgrades.clear();
    }

    @Override
    public void exportSettings(SettingsFrom mode, DataComponentMap.Builder builder, @Nullable Player player) {
        super.exportSettings(mode, builder, player);
        if (mode == SettingsFrom.MEMORY_CARD) {
            builder.set(NEDataComponents.AUTO_EXPORT_SIDES.get(), allowOutputs);
        }
    }

    @Override
    public void importSettings(SettingsFrom mode, DataComponentMap input, @Nullable Player player) {
        super.importSettings(mode, input, player);
        if (mode == SettingsFrom.MEMORY_CARD) {
            AutoExportSides imported = input.get(NEDataComponents.AUTO_EXPORT_SIDES.get());
            if (imported != null) {
                this.allowOutputs = imported;
                exportStrategies.clear();
                saveChanges();
                markForUpdate();
            }
        }
    }

    // -------------------------------------------------------------------------
    // Crafting & Auto-export tick loop
    // -------------------------------------------------------------------------

    private FluidStack currentInputFluid() {
        FluidResource resource = inputTank.getResource(0);
        int amount = inputTank.getAmountAsInt(0);
        return resource.isEmpty() || amount <= 0 ? FluidStack.EMPTY : resource.toStack(amount);
    }

    private FluidStack currentOutputFluid() {
        FluidResource resource = outputTank.getResource(0);
        int amount = outputTank.getAmountAsInt(0);
        return resource.isEmpty() || amount <= 0 ? FluidStack.EMPTY : resource.toStack(amount);
    }

    private @Nullable RecipeHolder<IntegratedWorkingStationRecipe> findRecipe(ServerLevel serverLevel) {
        List<ItemStack> inputs = new ArrayList<>(INPUT_SLOTS);
        for (int i = 0; i < INPUT_SLOTS; i++) {
            inputs.add(inputInv.getStackInSlot(i));
        }
        var recipeInput = new IntegratedWorkingStationRecipe.Input(inputs, currentInputFluid());
        return serverLevel.recipeAccess()
            .getRecipeFor(NERecipes.INTEGRATED_WORKING_STATION.type().get(), recipeInput, serverLevel)
            .orElse(null);
    }

    private void resetActiveJob() {
        this.activeRecipeId = null;
        this.cachedRecipe = null;
        this.activeTotalSteps = 0;
        this.activeTotalEnergy = 0;
        this.progressStep = 0;
        this.paidEnergy = 0.0;
        this.recipeDirty = true;
    }

    private void refreshRecipe(ServerLevel serverLevel) {
        RecipeHolder<IntegratedWorkingStationRecipe> holder = findRecipe(serverLevel);
        Identifier foundId = holder == null ? null : holder.id().identifier();
        if (!Objects.equals(foundId, activeRecipeId)) {
            resetActiveJob();
            this.activeRecipeId = foundId;
            if (holder != null) {
                this.activeTotalSteps = WorkstationSpeedCurve.totalSteps(holder.value().processingTicks());
                this.activeTotalEnergy = holder.value().energy();
            }
            saveChanges();
        }
        this.cachedRecipe = holder == null ? null : holder.value();
        this.recipeDirty = false;
    }

    private boolean canFitOutputs(@Nullable IntegratedWorkingStationRecipe recipe) {
        if (recipe == null || (!recipe.hasItemOutput() && !recipe.hasFluidOutput())) {
            return false;
        }
        if (recipe.hasItemOutput()) {
            ItemStack itemOut = recipe.createItemOutput();
            if (!outputInv.insertItem(0, itemOut, true).isEmpty()) {
                return false;
            }
        }
        if (recipe.hasFluidOutput()) {
            FluidStack fluidOut = recipe.createFluidOutput();
            try (Transaction tx = Transaction.openRoot()) {
                int inserted = outputTank.insert(0, FluidResource.of(fluidOut), fluidOut.getAmount(), tx);
                if (inserted != fluidOut.getAmount()) {
                    return false;
                }
            }
        }
        return true;
    }

    private boolean hasAutoExportWork() {
        return autoExport && (!outputInv.getStackInSlot(0).isEmpty() || outputTank.getAmountAsInt(0) > 0);
    }

    @Override
    public TickingRequest getTickingRequest(IGridNode node) {
        boolean sleep = activeRecipeId == null && !hasAutoExportWork() && !canFitOutputs(cachedRecipe);
        return new TickingRequest(1, 20, sleep);
    }

    @Override
    public TickRateModulation tickingRequest(IGridNode node, int ticksSinceLastCall) {
        if (!(this.level instanceof ServerLevel serverLevel)) {
            return TickRateModulation.SLEEP;
        }
        if (recipeDirty || cachedRecipe == null || activeRecipeId == null) {
            refreshRecipe(serverLevel);
        }

        IntegratedWorkingStationRecipe task = cachedRecipe;
        if (canFitOutputs(task)) {
            setWorking(true);
            getMainNode().ifPresent(grid -> advanceProcessing(grid.getEnergyService()));
            if (progressStep >= activeTotalSteps && activeTotalSteps > 0 && !recipeDirty && canFitOutputs(task)) {
                completeRecipe(task);
            }
        } else {
            setWorking(false);
        }

        boolean pushed = pushOutResults(serverLevel);
        if (pushed) {
            return TickRateModulation.URGENT;
        }
        if (recipeDirty) {
            refreshRecipe(serverLevel);
        }
        if (canFitOutputs(cachedRecipe)) {
            return TickRateModulation.URGENT;
        }
        return hasAutoExportWork() ? TickRateModulation.SLOWER : TickRateModulation.SLEEP;
    }

    private void advanceProcessing(IEnergyService energyService) {
        int speed = WorkstationSpeedCurve.stepsPerTick(upgrades.getInstalledUpgrades(AEItems.SPEED_CARD));
        int targetStep = progressStep + Math.min(speed, activeTotalSteps - progressStep);
        long targetCost = WorkstationSpeedCurve.cumulativeEnergyForStep(activeTotalEnergy, targetStep, activeTotalSteps);
        double drawn = targetCost > paidEnergy
            ? drawPower(energyService, targetCost - paidEnergy)
            : 0.0;
        if (drawn > 0.0) {
            paidEnergy = Math.min(targetCost, paidEnergy + drawn);
        }
        int funded = WorkstationSpeedCurve.fundedStep(
            paidEnergy, targetCost, targetStep, activeTotalEnergy, activeTotalSteps
        );
        if (funded != progressStep || drawn > 0.0) {
            progressStep = funded;
            saveChanges();
        }
    }

    private double drawPower(IEnergyService gridEnergy, double requested) {
        IEnergySource source = this;
        double available = extractAEPower(requested, Actionable.SIMULATE, PowerMultiplier.CONFIG);
        if (available < requested) {
            double network = gridEnergy.extractAEPower(requested, Actionable.SIMULATE, PowerMultiplier.CONFIG);
            if (network < requested - 0.01) {
                network -= 10.0 * gridEnergy.getIdlePowerUsage();
            }
            if (network > available) {
                source = gridEnergy;
                available = network;
            }
        }
        return available > 0.0
            ? source.extractAEPower(Math.min(requested, available), Actionable.MODULATE, PowerMultiplier.CONFIG)
            : 0.0;
    }

    private void completeRecipe(IntegratedWorkingStationRecipe recipe) {
        // Double-check fluid consumption + fluid output atomically in a single transaction.
        ItemStack itemOutput = recipe.createItemOutput();
        FluidStack fluidOutput = recipe.createFluidOutput();

        try (Transaction tx = Transaction.openRoot()) {
            if (recipe.inputFluid().isPresent()) {
                int reqAmount = recipe.inputFluid().get().amount();
                FluidResource inRes = inputTank.getResource(0);
                if (inRes.isEmpty() || inputTank.extract(0, inRes, reqAmount, tx) != reqAmount) {
                    return;
                }
            }
            if (!fluidOutput.isEmpty()) {
                FluidResource outRes = FluidResource.of(fluidOutput);
                if (outputTank.insert(0, outRes, fluidOutput.getAmount(), tx) != fluidOutput.getAmount()) {
                    return;
                }
            }
            if (!itemOutput.isEmpty() && !outputInv.insertItem(0, itemOutput, true).isEmpty()) {
                return;
            }

            // Consume item inputs now that all output slots and fluid mutations are verified.
            for (SizedIngredient requirement : recipe.inputItems()) {
                int remaining = requirement.count();
                for (int slot = 0; slot < INPUT_SLOTS && remaining > 0; slot++) {
                    ItemStack stack = inputInv.getStackInSlot(slot);
                    if (!stack.isEmpty() && requirement.ingredient().test(stack)) {
                        int take = Math.min(remaining, stack.getCount());
                        stack.shrink(take);
                        inputInv.setItemDirect(slot, stack);
                        remaining -= take;
                    }
                }
            }
            if (!itemOutput.isEmpty()) {
                outputInv.insertItem(0, itemOutput, false);
            }
            tx.commit();
        }

        resetActiveJob();
        saveChanges();
        setWorking(false);
    }

    private boolean pushOutResults(ServerLevel serverLevel) {
        if (!hasAutoExportWork()) {
            return false;
        }
        IActionSource source = IActionSource.ofMachine(this);
        for (RelativeSide relativeSide : allowOutputs.sides()) {
            Direction worldDir = getOrientation().getSide(relativeSide);
            CompositeStorage target = getExportTarget(serverLevel, worldDir);
            if (target == null) {
                continue;
            }
            boolean moved = false;

            ItemStack outItem = outputInv.getStackInSlot(0);
            if (!outItem.isEmpty()) {
                AEItemKey itemKey = AEItemKey.of(outItem);
                if (itemKey != null) {
                    ItemStack extracted = outputInv.extractItem(0, outItem.getCount(), false);
                    if (!extracted.isEmpty()) {
                        long inserted = target.insert(itemKey, extracted.getCount(), Actionable.MODULATE, source);
                        int remainder = extracted.getCount() - (int) inserted;
                        if (remainder > 0) {
                            outputInv.insertItem(0, extracted.copyWithCount(remainder), false);
                        }
                        moved |= inserted > 0;
                    }
                }
            }

            FluidStack outFluid = currentOutputFluid();
            if (!outFluid.isEmpty()) {
                AEFluidKey fluidKey = AEFluidKey.of(outFluid);
                if (fluidKey != null) {
                    int drained = 0;
                    FluidResource res = FluidResource.of(outFluid);
                    try (Transaction tx = Transaction.openRoot()) {
                        drained = outputTank.extract(0, res, outFluid.getAmount(), tx);
                        if (drained > 0) {
                            long inserted = target.insert(fluidKey, drained, Actionable.MODULATE, source);
                            int remainder = drained - (int) inserted;
                            if (remainder > 0) {
                                outputTank.insert(0, res, remainder, tx);
                            }
                            tx.commit();
                            moved |= inserted > 0;
                        }
                    }
                }
            }

            if (moved) {
                return true;
            }
        }
        return false;
    }

    private @Nullable CompositeStorage getExportTarget(ServerLevel serverLevel, Direction dir) {
        Map<AEKeyType, ExternalStorageStrategy> strategies = exportStrategies.computeIfAbsent(
            dir,
            d -> StackWorldBehaviors.createExternalStorageStrategies(
                serverLevel, this.worldPosition.relative(d), d.getOpposite()
            )
        );
        Map<AEKeyType, MEStorage> storages = new IdentityHashMap<>(2);
        for (var entry : strategies.entrySet()) {
            MEStorage wrapper = entry.getValue().createWrapper(false, () -> {
            });
            if (wrapper != null) {
                storages.put(entry.getKey(), wrapper);
            }
        }
        return storages.isEmpty() ? null : new CompositeStorage(storages);
    }

    // -------------------------------------------------------------------------
    // IntegratedWorkstationViewModel implementation (pure read/command API)
    // -------------------------------------------------------------------------

    @Override
    public BlockPos blockPosition() {
        return worldPosition;
    }

    @Override
    public Direction frontFacing() {
        BlockState state = getBlockState();
        return state.hasProperty(IntegratedWorkingStationBlock.FACING)
            ? state.getValue(IntegratedWorkingStationBlock.FACING)
            : Direction.NORTH;
    }

    @Override
    public void tryFormLargeMultiblock() {
        if (level instanceof ServerLevel serverLevel) {
            IntegratedWorkingStationBlock.tryFormAtController(serverLevel, worldPosition);
        }
    }

    @Override
    public ResourceHandler<FluidResource> inputFluid() {
        return inputTank;
    }

    @Override
    public ResourceHandler<FluidResource> outputFluid() {
        return outputTank;
    }

    @Override
    public ResourceHandler<ItemResource> items() {
        return combinedInv.toResourceHandler();
    }

    @Override
    public ResourceHandler<ItemResource> upgrades() {
        return upgrades.toResourceHandler();
    }

    @Override
    public int displayProgress() {
        return WorkstationSpeedCurve.displayProgress(progressStep, activeTotalSteps);
    }

    @Override
    public int maxDisplayProgress() {
        return WorkstationSpeedCurve.DEFAULT_DISPLAY_STEPS;
    }

    @Override
    public void clearInputFluid() {
        inputTank.set(0, FluidResource.EMPTY, 0);
    }

    @Override
    public void clearOutputFluid() {
        outputTank.set(0, FluidResource.EMPTY, 0);
    }

    @Override
    public boolean isAutoExportEnabled() {
        return autoExport;
    }

    @Override
    public void setAutoExportEnabled(boolean enabled) {
        this.autoExport = enabled;
        configManager.putSetting(Settings.AUTO_EXPORT, enabled ? YesNo.YES : YesNo.NO);
    }

    @Override
    public void syncClientAutoExport(boolean enabled) {
        if (this.level != null && this.level.isClientSide()) {
            this.autoExport = enabled;
        }
    }

    @Override
    public boolean isOutputAllowed(RelativeSide side) {
        return allowOutputs.contains(side);
    }

    @Override
    public void toggleOutputSide(RelativeSide side) {
        this.allowOutputs = this.allowOutputs.withToggled(side);
        exportStrategies.remove(getOrientation().getSide(side));
        saveChanges();
        markForUpdate();
        wakeGrid();
    }

    @Override
    public void syncClientOutputSide(RelativeSide side, boolean enabled) {
        if (this.level != null && this.level.isClientSide()) {
            this.allowOutputs = this.allowOutputs.withSide(side, enabled);
        }
    }

    @Override
    public ItemStack adjacentBlockIcon(RelativeSide side) {
        if (this.level == null) {
            return ItemStack.EMPTY;
        }
        BlockPos neighborPos = this.worldPosition.relative(getOrientation().getSide(side));
        if (!this.level.hasChunkAt(neighborPos)) {
            return ItemStack.EMPTY;
        }
        return new ItemStack(this.level.getBlockState(neighborPos).getBlock().asItem());
    }

    /**
     * External fluid capability view: index 0 is insert-only input tank, index 1 is extract-only output tank.
     */
    private final class ExposedFluidHandler implements ResourceHandler<FluidResource> {
        @Override
        public int size() {
            return 2;
        }

        @Override
        public FluidResource getResource(int index) {
            return index == 0 ? inputTank.getResource(0) : outputTank.getResource(0);
        }

        @Override
        public long getAmountAsLong(int index) {
            return index == 0 ? inputTank.getAmountAsLong(0) : outputTank.getAmountAsLong(0);
        }

        @Override
        public long getCapacityAsLong(int index, FluidResource resource) {
            return index == 0 ? inputTank.getCapacityAsLong(0, resource) : outputTank.getCapacityAsLong(0, resource);
        }

        @Override
        public boolean isValid(int index, FluidResource resource) {
            return index == 0 ? inputTank.isValid(0, resource) : outputTank.isValid(0, resource);
        }

        @Override
        public int insert(int index, FluidResource resource, int amount, TransactionContext transaction) {
            return index == 0 ? inputTank.insert(0, resource, amount, transaction) : 0;
        }

        @Override
        public int extract(int index, FluidResource resource, int amount, TransactionContext transaction) {
            return index == 1 ? outputTank.extract(0, resource, amount, transaction) : 0;
        }
    }
}
