package cn.dancingsnow.neoecoae.util;

import com.mojang.serialization.Codec;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.TransferPreconditions;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.transaction.SnapshotJournal;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

import java.util.Objects;
import java.util.function.LongSupplier;

public final class ECOLongFluidResourceHandler extends SnapshotJournal<ECOLongFluidResourceHandler.Snapshot>
    implements ResourceHandler<FluidResource> {

    record Snapshot(FluidResource resource, long amount) {}

    private final LongSupplier capacity;
    private final Runnable onChanged;
    private FluidResource resource = FluidResource.EMPTY;
    private long amount;

    public ECOLongFluidResourceHandler() {
        this(() -> Long.MAX_VALUE, () -> {});
    }

    public ECOLongFluidResourceHandler(LongSupplier capacity, Runnable onChanged) {
        this.capacity = Objects.requireNonNull(capacity);
        this.onChanged = Objects.requireNonNull(onChanged);
    }

    @Override
    public int size() {
        return 1;
    }

    @Override
    public FluidResource getResource(int index) {
        Objects.checkIndex(index, 1);
        return resource;
    }

    @Override
    public long getAmountAsLong(int index) {
        Objects.checkIndex(index, 1);
        return amount;
    }

    @Override
    public long getCapacityAsLong(int index, FluidResource candidate) {
        Objects.checkIndex(index, 1);
        return Math.max(0L, capacity.getAsLong());
    }

    @Override
    public boolean isValid(int index, FluidResource candidate) {
        Objects.checkIndex(index, 1);
        return !candidate.isEmpty();
    }

    @Override
    public int insert(int index, FluidResource candidate, int requested, TransactionContext transaction) {
        Objects.checkIndex(index, 1);
        return (int) insertLong(candidate, requested, transaction);
    }

    public long insertLong(FluidResource candidate, long requested, TransactionContext transaction) {
        checkRequest(candidate, requested);
        if (amount != 0 && !resource.equals(candidate)) return 0;
        long accepted = Math.min(requested, getCapacityAsLong(0, candidate) - amount);
        if (accepted <= 0) return 0;
        updateSnapshots(transaction);
        resource = candidate;
        amount += accepted;
        return accepted;
    }

    @Override
    public int extract(int index, FluidResource candidate, int requested, TransactionContext transaction) {
        Objects.checkIndex(index, 1);
        return (int) extractLong(candidate, requested, transaction);
    }

    public long extractLong(FluidResource candidate, long requested, TransactionContext transaction) {
        checkRequest(candidate, requested);
        if (requested == 0 || !resource.equals(candidate)) return 0;
        long removed = Math.min(requested, amount);
        updateSnapshots(transaction);
        amount -= removed;
        if (amount == 0) resource = FluidResource.EMPTY;
        return removed;
    }

    private static void checkRequest(FluidResource candidate, long requested) {
        TransferPreconditions.checkNonEmpty(candidate);
        if (requested < 0) throw new IllegalArgumentException("Negative fluid amount: " + requested);
    }

    @Override
    protected Snapshot createSnapshot() {
        return new Snapshot(resource, amount);
    }

    @Override
    protected void revertToSnapshot(Snapshot snapshot) {
        resource = snapshot.resource();
        amount = snapshot.amount();
    }

    @Override
    protected void onRootCommit(Snapshot original) {
        if (amount != original.amount() || !resource.equals(original.resource())) onChanged.run();
    }

    public void serialize(ValueOutput output) {
        if (amount == 0) {
            output.discard("Fluid");
        } else {
            output.store("Fluid", FluidStack.CODEC, resource.toStack(getAmountAsInt(0)));
        }
        output.putLong("StoredAmount", amount);
    }

    public static FluidStack readOptionalFluid(ValueInput input, String key) {
        var raw = input.read(key, Codec.PASSTHROUGH);
        if (raw.isEmpty()) return FluidStack.EMPTY;
        return FluidStack.OPTIONAL_CODEC.parse(raw.get())
            .getOrThrow(error -> new IllegalArgumentException("Invalid " + key + ": " + error));
    }

    public void deserialize(ValueInput input) {
        if (isInTransaction()) throw new IllegalStateException("Cannot load fluid during transfer");
        FluidStack stack = readOptionalFluid(input, "Fluid");
        long stored = input.keySet().contains("StoredAmount")
            ? input.getLong("StoredAmount").orElseThrow(() -> new IllegalArgumentException("Invalid StoredAmount"))
            : stack.getAmount();
        if (stored < 0 || (stored == 0) != stack.isEmpty()) {
            throw new IllegalArgumentException("Invalid stored fluid: " + stored);
        }
        resource = stored == 0 ? FluidResource.EMPTY : FluidResource.of(stack);
        amount = stored;
    }
}
