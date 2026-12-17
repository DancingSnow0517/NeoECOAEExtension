package cn.dancingsnow.neoecoae.blocks.entity.crafting;

import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;

import java.util.function.Predicate;

@SuppressWarnings("removal")
final class ECOFluidTankView extends FluidTank {
    private final ResourceHandler<FluidResource> storage;
    private final IFluidHandler handler;

    ECOFluidTankView(ResourceHandler<FluidResource> storage) {
        super(storage.getCapacityAsInt(0, FluidResource.EMPTY));
        this.storage = storage;
        this.handler = IFluidHandler.of(storage);
    }

    @Override
    public int getTanks() { return handler.getTanks(); }

    @Override
    public FluidStack getFluid() { return handler.getFluidInTank(0); }

    @Override
    public int getFluidAmount() { return storage.getAmountAsInt(0); }

    @Override
    public int getCapacity() { return handler.getTankCapacity(0); }

    @Override
    public boolean isEmpty() { return storage.getAmountAsLong(0) == 0; }

    @Override
    public int getSpace() {
        long space = storage.getCapacityAsLong(0, storage.getResource(0)) - storage.getAmountAsLong(0);
        return Math.clamp(space, 0, Integer.MAX_VALUE);
    }

    @Override
    public boolean isFluidValid(FluidStack stack) {
        return handler.isFluidValid(0, stack);
    }

    @Override
    public int fill(FluidStack resource, FluidAction action) {
        return handler.fill(resource, action);
    }

    @Override
    public FluidStack drain(FluidStack resource, FluidAction action) {
        return handler.drain(resource, action);
    }

    @Override
    public FluidStack drain(int maxDrain, FluidAction action) {
        return handler.drain(maxDrain, action);
    }

    @Override
    public void serialize(ValueOutput output) {
        throw new UnsupportedOperationException("Storage persistence belongs to the hatch");
    }

    @Override
    public void deserialize(ValueInput input) {
        throw new UnsupportedOperationException("Storage persistence belongs to the hatch");
    }

    @Override
    public void setFluid(FluidStack stack) {
        throw new UnsupportedOperationException("Use fill or drain instead of replacing hatch contents");
    }

    @Override
    public FluidTank setCapacity(int capacity) {
        throw new UnsupportedOperationException("Capacity is controlled by the hatch");
    }

    @Override
    public FluidTank setValidator(Predicate<FluidStack> validator) {
        throw new UnsupportedOperationException("Validation is controlled by the hatch");
    }
}
