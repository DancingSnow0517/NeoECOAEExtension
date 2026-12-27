package cn.dancingsnow.neoecoae.block.entity.crafting;

import appeng.api.config.Actionable;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.api.networking.IGridNodeListener;
import appeng.api.networking.security.IActionSource;
import appeng.api.networking.ticking.IGridTickable;
import appeng.api.networking.ticking.TickRateModulation;
import appeng.api.networking.ticking.TickingRequest;
import appeng.api.stacks.AEFluidKey;
import appeng.api.storage.MEStorage;
import appeng.api.upgrades.IUpgradeInventory;
import appeng.api.upgrades.IUpgradeableObject;
import appeng.api.upgrades.UpgradeInventories;
import cn.dancingsnow.neoecoae.content.core.CoreItems;
import cn.dancingsnow.neoecoae.recipe.CoolingRecipe;
import cn.dancingsnow.neoecoae.ui.crafting.CraftingFluidHatchPanel;
import cn.dancingsnow.neoecoae.util.AdjacentFluidHandlers;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.syncdata.annotation.DescSynced;
import com.lowdragmc.lowdraglib2.syncdata.annotation.Persisted;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.ResourceHandlerUtil;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.fluid.FluidStacksResourceHandler;
import net.neoforged.neoforge.transfer.resource.ResourceStack;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;
import org.jspecify.annotations.Nullable;

/**
 * Coolant fluid input hatch for the ECO Crafting Subsystem (32,000 mB buffer).
 * Supports sleep-aware auto-pull from adjacent fluid handlers, or direct ME network fluid stocking
 * when a {@code Network Pull Card} upgrade is installed.
 */
public final class EcoFluidInputHatchBlockEntity extends CraftingMemberBlockEntity
    implements IGridTickable, IUpgradeableObject {
    public static final int CAPACITY = 32_000;
    public static final int DEFAULT_TARGET_AMOUNT = 16_000;

    private final AdjacentFluidHandlers adjacentFluids = new AdjacentFluidHandlers(
        () -> !isRemoved(),
        this::wakeGrid
    );
    private final IActionSource actionSource = IActionSource.ofMachine(this);
    private final IUpgradeInventory upgrades;

    @Persisted(key = "marked_fluid")
    @DescSynced
    private FluidStack markedFluid = FluidStack.EMPTY;

    @Persisted(key = "target_amount")
    @DescSynced
    private int targetAmount = DEFAULT_TARGET_AMOUNT;

    @Persisted(key = "tank")
    private final FluidStacksResourceHandler tank = new FluidStacksResourceHandler(1, CAPACITY) {
        @Override
        public boolean isValid(int index, FluidResource resource) {
            return isCoolant(resource);
        }

        @Override
        protected void onContentsChanged(int index, FluidStack previousContents) {
            setChanged();
            wakeGrid();
            EcoCraftingSystemBlockEntity controller = findController();
            if (controller != null) {
                controller.wakeGrid();
            }
        }
    };

    private final ResourceHandler<FluidResource> insertOnlyView = new ResourceHandler<>() {
        @Override
        public int size() {
            return 1;
        }

        @Override
        public FluidResource getResource(int index) {
            return tank.getResource(0);
        }

        @Override
        public long getAmountAsLong(int index) {
            return tank.getAmountAsLong(0);
        }

        @Override
        public long getCapacityAsLong(int index, FluidResource resource) {
            return Math.max(tank.getCapacityAsLong(0, resource), tank.getAmountAsLong(0));
        }

        @Override
        public boolean isValid(int index, FluidResource resource) {
            return tank.isValid(0, resource);
        }

        @Override
        public int insert(int index, FluidResource resource, int amount, TransactionContext transaction) {
            return tank.insert(0, resource, amount, transaction);
        }

        @Override
        public int extract(int index, FluidResource resource, int amount, TransactionContext transaction) {
            return 0;
        }
    };

    public EcoFluidInputHatchBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
        this.upgrades = UpgradeInventories.forMachine(state.getBlock(), 1, this::onUpgradesChanged);
        this.getMainNode().addService(IGridTickable.class, this);
    }

    public FluidStacksResourceHandler internalTank() {
        return tank;
    }

    public ResourceHandler<FluidResource> getExposedFluidHandler(@Nullable Direction side) {
        return insertOnlyView;
    }

    @Override
    public IUpgradeInventory getUpgrades() {
        return upgrades;
    }

    public boolean hasNetworkPullCard() {
        return upgrades.getInstalledUpgrades(CoreItems.NETWORK_PULL_CARD.get()) > 0;
    }

    public FluidStack markedFluid() {
        return markedFluid.copy();
    }

    public void setMarkedFluid(FluidStack fluid) {
        this.markedFluid = fluid.isEmpty() ? FluidStack.EMPTY : fluid.copyWithAmount(1);
        saveChanges();
        wakeGrid();
    }

    public int targetAmount() {
        return targetAmount;
    }

    public void setTargetAmount(int amount) {
        this.targetAmount = Math.clamp(amount, 0, CAPACITY);
        saveChanges();
        wakeGrid();
    }

    public boolean isCoolant(FluidResource resource) {
        if (resource.isEmpty()) {
            return false;
        }
        if (!(level instanceof ServerLevel serverLevel)) {
            return true;
        }
        return CoolingRecipe.findForInput(serverLevel, resource) != null;
    }

    public int remainingSpace() {
        long capacity = tank.getCapacityAsLong(0, tank.getResource(0));
        long stored = tank.getAmountAsLong(0);
        return (int) Math.clamp(capacity - stored, 0L, Integer.MAX_VALUE);
    }

    public int pullFrom(ResourceHandler<FluidResource> source, ServerLevel serverLevel) {
        return pullFrom(source, serverLevel.recipeAccess());
    }

    public int pullFrom(ResourceHandler<FluidResource> source, RecipeManager recipes) {
        int space = remainingSpace();
        if (space <= 0) {
            return 0;
        }
        FluidResource current = tank.getResource(0);
        Predicate<FluidResource> filter = current.isEmpty()
            ? resource -> CoolingRecipe.findForInput(recipes, resource) != null
            : current::equals;
        ResourceStack<FluidResource> moved = ResourceHandlerUtil.moveFirst(source, tank, filter, space, null);
        return moved == null ? 0 : moved.amount();
    }

    /**
     * Atomically stocks {@link #markedFluid} up to {@link #targetAmount} from an AE2 network storage.
     *
     * @return mB pulled into the internal tank
     */
    public int pullFromNetwork(MEStorage storage) {
        if (markedFluid.isEmpty() || targetAmount <= 0) {
            return 0;
        }
        FluidResource targetResource = FluidResource.of(markedFluid);
        FluidResource current = tank.getResource(0);
        int stored = tank.getAmountAsInt(0);
        if (stored > 0 && !current.isEmpty() && !current.equals(targetResource)) {
            return 0;
        }
        int desired = Math.min(targetAmount, CAPACITY);
        int deficit = Math.min(desired - stored, remainingSpace());
        if (deficit <= 0) {
            return 0;
        }
        AEFluidKey key = AEFluidKey.of(markedFluid);
        long available = storage.extract(key, deficit, Actionable.SIMULATE, actionSource);
        if (available <= 0L) {
            return 0;
        }
        int toPull = (int) Math.min(deficit, available);
        int inserted;
        try (Transaction tx = Transaction.openRoot()) {
            inserted = tank.insert(0, targetResource, toPull, tx);
            if (inserted <= 0) {
                return 0;
            }
            long extracted = storage.extract(key, inserted, Actionable.MODULATE, actionSource);
            if (extracted < inserted) {
                if (extracted > 0L) {
                    storage.insert(key, extracted, Actionable.MODULATE, actionSource);
                }
                return 0;
            }
            tx.commit();
        }
        return inserted;
    }

    public ModularUI createUI(Player player) {
        return CraftingFluidHatchPanel.createInput(this, player);
    }

    private void onUpgradesChanged() {
        saveChanges();
        wakeGrid();
    }

    @Override
    protected void onControllerChanged(@Nullable BlockPos previous, @Nullable BlockPos current) {
        wakeGrid();
    }

    @Override
    public void onMainNodeStateChanged(IGridNodeListener.State reason) {
        wakeGrid();
    }

    @Override
    public TickingRequest getTickingRequest(IGridNode node) {
        return new TickingRequest(1, 20, !shouldBeAwake());
    }

    @Override
    public TickRateModulation tickingRequest(IGridNode node, int ticksSinceLastCall) {
        if (!(level instanceof ServerLevel serverLevel)) {
            return TickRateModulation.SLEEP;
        }
        if (hasNetworkPullCard()) {
            IGrid grid = getMainNode().getGrid();
            if (grid == null || !getMainNode().isActive() || markedFluid.isEmpty() || targetAmount <= 0) {
                return TickRateModulation.SLEEP;
            }
            int pulled = pullFromNetwork(grid.getStorageService().getInventory());
            return pulled > 0 ? TickRateModulation.FASTER : TickRateModulation.SLOWER;
        }
        if (remainingSpace() <= 0) {
            return TickRateModulation.SLEEP;
        }
        int internalMask = currentInternalFaceMask();
        int moved = 0;
        for (int faces = adjacentFluids.candidateFaces(serverLevel) & ~internalMask; faces != 0; faces &= faces - 1) {
            Direction face = AdjacentFluidHandlers.firstFace(faces);
            ResourceHandler<FluidResource> source = adjacentFluids.get(serverLevel, worldPosition, face);
            if (source == null) {
                continue;
            }
            int transferred = pullFrom(source, serverLevel);
            if (transferred > 0) {
                moved += transferred;
                if (remainingSpace() <= 0) {
                    return TickRateModulation.SLEEP;
                }
            }
        }
        if (moved > 0) {
            return TickRateModulation.FASTER;
        }
        return adjacentFluids.hasExternalCandidates(serverLevel, internalMask)
            ? TickRateModulation.SLOWER
            : TickRateModulation.SLEEP;
    }

    private boolean shouldBeAwake() {
        if (hasNetworkPullCard()) {
            return !markedFluid.isEmpty() && targetAmount > 0 && tank.getAmountAsInt(0) < targetAmount;
        }
        if (remainingSpace() <= 0) {
            return false;
        }
        if (level instanceof ServerLevel serverLevel) {
            return adjacentFluids.hasExternalCandidates(serverLevel, currentInternalFaceMask());
        }
        return true;
    }

    private int currentInternalFaceMask() {
        EcoCraftingSystemBlockEntity controller = findController();
        return controller == null ? 0 : controller.internalFaceMask(worldPosition);
    }

    @Override
    public void addAdditionalDrops(Level level, BlockPos pos, List<ItemStack> drops) {
        super.addAdditionalDrops(level, pos, drops);
        for (ItemStack upgrade : upgrades) {
            if (!upgrade.isEmpty()) {
                drops.add(upgrade.copy());
            }
        }
    }

    @Override
    public void clearContent() {
        super.clearContent();
        upgrades.clear();
    }

    @Override
    public void saveCustomPersistedData(ValueOutput out, boolean forDrop) {
        super.saveCustomPersistedData(out, forDrop);
        if (!forDrop) {
            upgrades.writeToNBT(out, "upgrades");
        }
    }

    @Override
    public void loadCustomPersistedData(ValueInput in) {
        super.loadCustomPersistedData(in);
        upgrades.readFromNBT(in, "upgrades");
    }
}
