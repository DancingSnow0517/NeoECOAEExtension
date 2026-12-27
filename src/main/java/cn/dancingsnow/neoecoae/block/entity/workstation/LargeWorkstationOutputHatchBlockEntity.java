package cn.dancingsnow.neoecoae.block.entity.workstation;

import appeng.api.networking.IGridNode;
import appeng.api.networking.IGridNodeListener;
import appeng.api.networking.ticking.IGridTickable;
import appeng.api.networking.ticking.TickRateModulation;
import appeng.api.networking.ticking.TickingRequest;
import cn.dancingsnow.neoecoae.util.AdjacentFluidHandlers;
import com.lowdragmc.lowdraglib2.syncdata.annotation.Persisted;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.ResourceHandlerUtil;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.fluid.FluidStacksResourceHandler;
import net.neoforged.neoforge.transfer.resource.ResourceStack;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;
import org.jspecify.annotations.Nullable;

/**
 * Fluid/coolant output hatch for the Large Integrated Working Station (256,000 mB buffer).
 * Automatically ejects buffered fluid into adjacent external {@code Capabilities.Fluid.BLOCK} handlers
 * (such as AE2 ME Interfaces, pipes, or tanks) via AE2's sleep-aware {@link IGridTickable}.
 */
public final class LargeWorkstationOutputHatchBlockEntity extends LargeWorkstationMemberBlockEntity
    implements IGridTickable {
    public static final int CAPACITY = 256_000;

    private final AdjacentFluidHandlers adjacentFluids = new AdjacentFluidHandlers(
        () -> !isRemoved(),
        this::wakeGrid
    );

    @Persisted(key = "tank")
    private final FluidStacksResourceHandler tank = new FluidStacksResourceHandler(1, CAPACITY) {
        @Override
        protected void onContentsChanged(int index, FluidStack previousContents) {
            setChanged();
            wakeGrid();
            LargeIntegratedWorkingStationBlockEntity controller = findController();
            if (controller != null) {
                controller.wakeGrid();
            }
        }
    };

    private final ResourceHandler<FluidResource> extractOnlyView = new ResourceHandler<>() {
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
            return 0;
        }

        @Override
        public int extract(int index, FluidResource resource, int amount, TransactionContext transaction) {
            return tank.extract(0, resource, amount, transaction);
        }
    };

    public LargeWorkstationOutputHatchBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
        this.getMainNode().addService(IGridTickable.class, this);
    }

    public FluidStacksResourceHandler internalTank() {
        return tank;
    }

    public ResourceHandler<FluidResource> getExposedFluidHandler(@Nullable Direction side) {
        return extractOnlyView;
    }

    public int ejectTo(ResourceHandler<FluidResource> target) {
        int available = (int) Math.min(Integer.MAX_VALUE, tank.getAmountAsLong(0));
        if (available <= 0) {
            return 0;
        }
        ResourceStack<FluidResource> moved = ResourceHandlerUtil.moveFirst(
            tank,
            target,
            resource -> true,
            available,
            null
        );
        return moved == null ? 0 : moved.amount();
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
        if (tank.getAmountAsLong(0) <= 0L) {
            return TickRateModulation.SLEEP;
        }
        int internalMask = currentInternalFaceMask();
        int moved = 0;
        for (int faces = adjacentFluids.candidateFaces(serverLevel) & ~internalMask; faces != 0; faces &= faces - 1) {
            Direction face = AdjacentFluidHandlers.firstFace(faces);
            ResourceHandler<FluidResource> target = adjacentFluids.get(serverLevel, worldPosition, face);
            if (target == null) {
                continue;
            }
            int transferred = ejectTo(target);
            if (transferred > 0) {
                moved += transferred;
                if (tank.getAmountAsLong(0) <= 0L) {
                    return TickRateModulation.SLEEP;
                }
            }
        }
        if (moved > 0) {
            return TickRateModulation.FASTER;
        }
        if (!adjacentFluids.hasExternalCandidates(serverLevel, internalMask)) {
            return TickRateModulation.SLEEP;
        }
        return TickRateModulation.SLOWER;
    }

    private boolean shouldBeAwake() {
        if (tank.getAmountAsLong(0) <= 0L) {
            return false;
        }
        if (level instanceof ServerLevel serverLevel) {
            return adjacentFluids.hasExternalCandidates(serverLevel, currentInternalFaceMask());
        }
        return true;
    }

    private int currentInternalFaceMask() {
        LargeIntegratedWorkingStationBlockEntity controller = findController();
        return controller == null ? 0 : controller.internalFaceMask(worldPosition);
    }
}
