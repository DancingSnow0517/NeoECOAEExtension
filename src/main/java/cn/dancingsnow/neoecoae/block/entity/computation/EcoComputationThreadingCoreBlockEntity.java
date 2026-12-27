package cn.dancingsnow.neoecoae.block.entity.computation;

import appeng.api.networking.crafting.ICraftingPlan;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.KeyCounter;
import cn.dancingsnow.neoecoae.api.tier.EcoTierSpec;
import cn.dancingsnow.neoecoae.block.computation.EcoComputationThreadingCoreBlock;
import cn.dancingsnow.neoecoae.computation.EcoCraftingCpu;
import it.unimi.dsi.fastutil.objects.Object2LongMap;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

/**
 * Tiered ECO Computation Threading Core block entity owning {@code tier.cpuThreads()} concurrent
 * {@link EcoCraftingCpu} execution slots.
 *
 * <p>Preserves active jobs across multiblock rebuilds/chunk unloads in deferred snapshots and
 * guarantees lossless item return or drop on permanent block removal.</p>
 */
public final class EcoComputationThreadingCoreBlockEntity extends ComputationMemberBlockEntity {
    private final Supplier<EcoTierSpec> tierSupplier;
    private final @Nullable EcoCraftingCpu[] cpus;
    private final @Nullable CompoundTag[] deferredCpus;

    public EcoComputationThreadingCoreBlockEntity(
        BlockEntityType<?> type,
        BlockPos pos,
        BlockState state,
        Supplier<EcoTierSpec> tierSupplier
    ) {
        super(type, pos, state);
        this.tierSupplier = tierSupplier;
        int slots = tierSupplier.get().cpuThreads();
        this.cpus = new EcoCraftingCpu[slots];
        this.deferredCpus = new CompoundTag[slots];
        this.getMainNode().setIdlePowerUsage(tierSupplier.get().componentIdlePower());
    }

    public EcoTierSpec tier() {
        return tierSupplier.get();
    }

    public int threadSlotCount() {
        return cpus.length;
    }

    public List<EcoCraftingCpu> activeCpus() {
        List<EcoCraftingCpu> result = new ArrayList<>();
        for (EcoCraftingCpu cpu : cpus) {
            if (cpu != null) {
                result.add(cpu);
            }
        }
        return result;
    }

    public boolean isWorking() {
        for (EcoCraftingCpu cpu : cpus) {
            if (cpu != null && cpu.isBusy()) {
                return true;
            }
        }
        return false;
    }

    public @Nullable EcoCraftingCpu spawnCpu(EcoComputationSystemBlockEntity host, ICraftingPlan plan) {
        for (int i = 0; i < cpus.length; i++) {
            if (cpus[i] == null && deferredCpus[i] == null) {
                EcoCraftingCpu cpu = new EcoCraftingCpu(host, plan);
                cpus[i] = cpu;
                syncWorkingBlockState();
                saveChanges();
                return cpu;
            }
        }
        return null;
    }

    public boolean releaseCpu(EcoCraftingCpu target) {
        for (int i = 0; i < cpus.length; i++) {
            if (cpus[i] == target) {
                cpus[i] = null;
                syncWorkingBlockState();
                saveChanges();
                return true;
            }
        }
        return false;
    }

    public void attachToHost(EcoComputationSystemBlockEntity host) {
        if (level == null || level.isClientSide()) {
            return;
        }
        var registries = level.registryAccess();
        boolean changed = false;
        for (int i = 0; i < deferredCpus.length; i++) {
            CompoundTag tag = deferredCpus[i];
            if (tag == null || cpus[i] != null) {
                continue;
            }
            EcoCraftingCpu cpu = new EcoCraftingCpu(host, null);
            ValueInput input = TagValueInput.create(ProblemReporter.DISCARDING, registries, tag);
            if (cpu.load(input) && cpu.plan() != null) {
                cpus[i] = cpu;
                deferredCpus[i] = null;
                host.registerRestoredCpu(cpu);
                changed = true;
            }
        }
        if (changed) {
            syncWorkingBlockState();
            saveChanges();
        }
    }

    public void detachFromHost() {
        if (level == null || level.isClientSide()) {
            return;
        }
        var registries = level.registryAccess();
        boolean changed = false;
        for (int i = 0; i < cpus.length; i++) {
            EcoCraftingCpu cpu = cpus[i];
            if (cpu == null) {
                continue;
            }
            if (cpu.isBusy()) {
                TagValueOutput out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, registries);
                cpu.save(out);
                deferredCpus[i] = out.buildResult();
            }
            cpus[i] = null;
            changed = true;
        }
        if (changed) {
            syncWorkingBlockState();
            saveChanges();
        }
    }

    public void syncWorkingBlockState() {
        if (level == null || level.isClientSide()) {
            return;
        }
        BlockState state = getBlockState();
        if (!state.hasProperty(EcoComputationThreadingCoreBlock.WORKING)) {
            return;
        }
        boolean working = isWorking();
        if (state.getValue(EcoComputationThreadingCoreBlock.WORKING) != working) {
            level.setBlock(worldPosition, state.setValue(EcoComputationThreadingCoreBlock.WORKING, working), Block.UPDATE_CLIENTS);
        }
    }

    public void prepareForPermanentRemoval() {
        if (level == null || level.isClientSide()) {
            return;
        }
        for (int i = 0; i < cpus.length; i++) {
            EcoCraftingCpu cpu = cpus[i];
            if (cpu != null) {
                cpu.logic().cancel();
                cpu.logic().storeItems();
            }
        }
    }

    @Override
    public void addAdditionalDrops(Level level, BlockPos pos, List<ItemStack> drops) {
        prepareForPermanentRemoval();
        super.addAdditionalDrops(level, pos, drops);
        KeyCounter owned = new KeyCounter();
        for (EcoCraftingCpu cpu : cpus) {
            if (cpu != null) {
                cpu.logic().collectOwnedItems(owned);
            }
        }
        var registries = level.registryAccess();
        for (CompoundTag deferred : deferredCpus) {
            if (deferred == null) {
                continue;
            }
            EcoComputationSystemBlockEntity host = findController();
            if (host != null) {
                EcoCraftingCpu temp = new EcoCraftingCpu(host, null);
                ValueInput in = TagValueInput.create(ProblemReporter.DISCARDING, registries, deferred);
                if (temp.load(in)) {
                    temp.logic().collectOwnedItems(owned);
                }
            }
        }
        for (Object2LongMap.Entry<AEKey> entry : owned) {
            if (!(entry.getKey() instanceof AEItemKey itemKey)) {
                continue;
            }
            long remaining = entry.getLongValue();
            int maxStack = Math.max(1, itemKey.getItem().getDefaultMaxStackSize());
            while (remaining > 0L) {
                int split = (int) Math.min(remaining, maxStack);
                drops.add(itemKey.toStack(split));
                remaining -= split;
            }
        }
    }

    @Override
    public void clearContent() {
        prepareForPermanentRemoval();
        for (EcoCraftingCpu cpu : cpus) {
            if (cpu != null) {
                cpu.logic().inventory().clear();
            }
        }
        Arrays.fill(cpus, null);
        Arrays.fill(deferredCpus, null);
        super.clearContent();
    }

    @Override
    public void saveCustomPersistedData(ValueOutput out, boolean forDrop) {
        super.saveCustomPersistedData(out, forDrop);
        if (forDrop) {
            return;
        }
        for (int i = 0; i < cpus.length; i++) {
            EcoCraftingCpu cpu = cpus[i];
            if (cpu != null && cpu.isBusy()) {
                cpu.save(out.child("cpu_" + i));
            } else if (deferredCpus[i] != null) {
                out.store("deferred_" + i, CompoundTag.CODEC, deferredCpus[i]);
            }
        }
    }

    @Override
    public void loadCustomPersistedData(ValueInput in) {
        super.loadCustomPersistedData(in);
        Arrays.fill(cpus, null);
        Arrays.fill(deferredCpus, null);
        if (level == null) {
            for (int i = 0; i < deferredCpus.length; i++) {
                final int slot = i;
                in.read("deferred_" + slot, CompoundTag.CODEC).ifPresent(tag -> deferredCpus[slot] = tag.copy());
            }
            return;
        }
        var registries = level.registryAccess();
        for (int i = 0; i < deferredCpus.length; i++) {
            final int slot = i;
            in.read("deferred_" + slot, CompoundTag.CODEC).ifPresent(tag -> deferredCpus[slot] = tag.copy());
            if (deferredCpus[slot] == null) {
                in.child("cpu_" + slot).ifPresent(cpuIn -> {
                    EcoComputationSystemBlockEntity host = findController();
                    if (host != null) {
                        EcoCraftingCpu cpu = new EcoCraftingCpu(host, null);
                        if (cpu.load(cpuIn) && cpu.plan() != null) {
                            TagValueOutput copyOut = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, registries);
                            cpu.save(copyOut);
                            deferredCpus[slot] = copyOut.buildResult();
                        }
                    }
                });
            }
        }
    }
}
