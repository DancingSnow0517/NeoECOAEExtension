package cn.dancingsnow.neoecoae.util;

import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.TransferPreconditions;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.fluid.FluidStacksResourceHandler;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

import java.util.Objects;

public class ECOSingleFluidHandler extends FluidStacksResourceHandler {
    private final Runnable onChanged;
    private final ResourceHandler<FluidResource> extraction = new ResourceHandler<>() {
        @Override
        public int size() { return ECOSingleFluidHandler.this.size(); }

        @Override
        public FluidResource getResource(int index) { return ECOSingleFluidHandler.this.getResource(index); }

        @Override
        public long getAmountAsLong(int index) { return ECOSingleFluidHandler.this.getAmountAsLong(index); }

        @Override
        public long getCapacityAsLong(int index, FluidResource resource) {
            return ECOSingleFluidHandler.this.getCapacityAsLong(index, resource);
        }

        @Override
        public boolean isValid(int index, FluidResource resource) {
            return ECOSingleFluidHandler.this.isValid(index, resource);
        }

        @Override
        public int insert(int index, FluidResource resource, int amount, TransactionContext transaction) {
            Objects.checkIndex(index, size());
            TransferPreconditions.checkNonEmptyNonNegative(resource, amount);
            return 0;
        }

        @Override
        public int extract(int index, FluidResource resource, int amount, TransactionContext transaction) {
            return ECOSingleFluidHandler.this.extract(index, resource, amount, transaction);
        }
    };

    public ECOSingleFluidHandler(int capacity, Runnable onChanged) {
        super(1, capacity);
        this.onChanged = Objects.requireNonNull(onChanged);
    }

    public ResourceHandler<FluidResource> extractOnly() { return extraction; }

    @Override
    protected void onContentsChanged(int index, FluidStack previousContents) {
        onChanged.run();
    }

    @Override
    public void serialize(ValueOutput output) {
        FluidStack stack = stacks.get(0);
        if (stack.isEmpty()) output.discard("Fluid");
        else output.store("Fluid", FluidStack.CODEC, stack);
    }

    @Override
    public void deserialize(ValueInput input) {
        stacks.set(0, ECOLongFluidResourceHandler.readOptionalFluid(input, "Fluid"));
    }
}
