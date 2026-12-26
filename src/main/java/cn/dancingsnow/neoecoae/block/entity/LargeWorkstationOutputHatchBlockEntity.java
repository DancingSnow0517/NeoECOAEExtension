package cn.dancingsnow.neoecoae.block.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.fluid.FluidStacksResourceHandler;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;
import org.jspecify.annotations.Nullable;

/**
 * Fluid/coolant output hatch for the Large Integrated Working Station (256,000 mB buffer).
 */
public final class LargeWorkstationOutputHatchBlockEntity extends LargeWorkstationMemberBlockEntity {
    public static final int CAPACITY = 256_000;

    private final FluidStacksResourceHandler tank = new FluidStacksResourceHandler(1, CAPACITY) {
        @Override
        protected void onContentsChanged(int index, FluidStack previousContents) {
            setChanged();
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
            return tank.getCapacityAsLong(0, resource);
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
    }

    public FluidStacksResourceHandler internalTank() {
        return tank;
    }

    public ResourceHandler<FluidResource> getExposedFluidHandler(@Nullable Direction side) {
        return extractOnlyView;
    }

    @Override
    public void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        tank.serialize(output.child("tank"));
    }

    @Override
    public void loadTag(ValueInput input) {
        super.loadTag(input);
        tank.deserialize(input.childOrEmpty("tank"));
    }
}
