package cn.dancingsnow.neoecoae.blocks.entity.computation;

import cn.dancingsnow.neoecoae.integration.ae2.keyreuse.ECOKeyFactory;
import appeng.api.networking.crafting.ICraftingPlan;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;
import appeng.crafting.inv.ListCraftingInventory;
import cn.dancingsnow.neoecoae.api.IECOTier;
import cn.dancingsnow.neoecoae.crafting.execution.ECOCraftingCPU;
import cn.dancingsnow.neoecoae.crafting.execution.worker.ECOCraftingJobLifecycle;
import cn.dancingsnow.neoecoae.multiblock.cluster.NEComputationCluster;
import it.unimi.dsi.fastutil.objects.Object2LongMap;
import lombok.Getter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import cn.dancingsnow.neoecoae.util.LegacyNbt;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.util.Arrays;
import java.util.List;
import cn.dancingsnow.neoecoae.config.NEConfig;

public class ECOComputationThreadingCoreBlockEntity extends cn.dancingsnow.neoecoae.blocks.entity.NEBlockEntity<cn.dancingsnow.neoecoae.multiblock.cluster.NEComputationCluster, ECOComputationThreadingCoreBlockEntity> {
    private static final Logger LOGGER = LoggerFactory.getLogger(ECOComputationThreadingCoreBlockEntity.class);
    @Getter
    private final IECOTier tier;
    @Getter
    private final ECOCraftingCPU[] cpus;
    private final CompoundTag[] deferredInit;
    private final java.util.BitSet packedExactInventories = new java.util.BitSet();

    public ECOComputationThreadingCoreBlockEntity(
        BlockEntityType<?> type,
        BlockPos pos,
        BlockState blockState,
        IECOTier tier
    ) {
        super(type, pos, blockState, cn.dancingsnow.neoecoae.multiblock.calculator.NEComputationClusterCalculator::new);
        this.tier = tier;
        cpus = new ECOCraftingCPU[tier.getCPUThreads()];
        deferredInit = new CompoundTag[tier.getCPUThreads()];
    }

    @Nullable
    public ECOCraftingCPU spawn(ICraftingPlan plan) {
        for (int i = 0; i < cpus.length; i++) {
            if (cpus[i] == null) {
                ECOCraftingCPU cpu = new ECOCraftingCPU(cluster, plan, this);
                cpus[i] = cpu;
                markForUpdate();
                return cpu;
            }
        }
        return null;
    }

    public boolean isWorking() {
        for (ECOCraftingCPU cpu : cpus) {
            if (cpu == null) continue;
            return true;
        }
        return false;
    }

    @Override
    public void saveAdditional(ValueOutput data) {
        super.saveAdditional(data);
        HolderLookup.Provider registries = LegacyNbt.registries(this);
        for (int i = 0; i < cpus.length; i++) {
            ECOCraftingCPU cpu = cpus[i];
            if (cpu != null) {
                CompoundTag tag = new CompoundTag();
                cpu.writeToNBT(tag, registries);
                data.store("CPU" + i, CompoundTag.CODEC, tag);
            } else if (deferredInit[i] != null) {
                data.store("CPU" + i, CompoundTag.CODEC, deferredInit[i].copy());
            }
        }
    }

    @Override
    public void onChunkUnloaded() {
        releaseExactRefillSchedules();
        super.onChunkUnloaded();
    }

    @Override
    public void setRemoved() {
        releaseExactRefillSchedules();
        super.setRemoved();
    }

    private void releaseExactRefillSchedules() {
        for (ECOCraftingCPU cpu : cpus) {
            if (cpu != null) cpu.getLogic().releaseExactRefillSchedule();
        }
    }

    @Override
    public void updateCluster(@Nullable NEComputationCluster cluster) {
        NEComputationCluster previous = this.cluster;
        if (cluster == null && previous != null) {
            HolderLookup.Provider registries = level != null ? level.registryAccess() : null;
            if (registries != null) {
                for (int i = 0; i < cpus.length; i++) {
                    ECOCraftingCPU cpu = cpus[i];
                    if (cpu == null) {
                        continue;
                    }
                    CompoundTag tag = new CompoundTag();
                    cpu.writeToNBT(tag, registries);
                    deferredInit[i] = tag;
                    previous.deactivate(cpu.getPlan());
                    cpus[i] = null;
                }
                setChanged();
            }
        }
        releaseExactRefillSchedules();
        super.updateCluster(cluster);
        if (cluster != null) {
            // 成型：从存盘数据反序列化出 CPU 放进 cpus[] 并注册到集群
            for (int i = 0; i < deferredInit.length; i++) {
                CompoundTag tag = deferredInit[i];
                if (tag != null) {
                    HolderLookup.Provider registries = level != null ? level.registryAccess() : null;
                    if (registries == null) {
                        continue;
                    }
                    ECOCraftingCPU cpu = new ECOCraftingCPU(cluster, null, this);
                    try {
                        cpu.readFromNBT(tag, registries);
                        if (cpu.getPlan() != null) {
                            ECOCraftingJobLifecycle.resumePersistedJob(level, tag);
                            cpus[i] = cpu;
                            deferredInit[i] = null;
                            cluster.pickup(cpu.getPlan(), cpu);
                        } else {
                            if (NEConfig.ecoDispatchWatchdogDebug) LOGGER.error("Deferred ECO crafting CPU at {} has no valid plan; keeping it quarantined for retry",
                                worldPosition);
                        }
                    } catch (RuntimeException e) {
                        if (NEConfig.ecoDispatchWatchdogDebug) LOGGER.error("Unable to restore deferred ECO crafting CPU at {}; keeping its data for retry",
                            worldPosition, e);
                    }
                }
            }
        }
    }

    @Override
    public void loadTag(ValueInput data) {
        super.loadTag(data);
        Arrays.fill(cpus, null);
        Arrays.fill(deferredInit, null);
        for (int i = 0; i < cpus.length; i++) {
            final int index = i;
            data.read("CPU" + i, CompoundTag.CODEC).ifPresent(tag -> deferredInit[index] = tag);
        }
    }

    /** Ends ownership without dropping inventory; callers retain or drop only the unreturned remainder. */
    public void prepareForPermanentRemoval() {
        if (level == null || level.isClientSide()) return;
        for (int i = 0; i < cpus.length; i++) {
            // Ownership already moved to the core drop; later drop/clear callbacks must not transfer it again.
            if (packedExactInventories.get(i)) continue;
            ECOCraftingCPU cpu = cpus[i];
            if (cpu != null) {
                cpu.getLogic().cancel();
                if (!cpu.getLogic().hasJob()) cpu.getLogic().storeItemsForRemoval();
            }
            if (deferredInit[i] != null) {
                ECOCraftingJobLifecycle.cancelPersistedJob(level, deferredInit[i]);
            }
        }
    }

    @Override
    public void breakCluster() {
        // A previously dismantled core may have deferred jobs but no cluster to notify.
        prepareForPermanentRemoval();
        super.breakCluster();
    }

    @Override
    public void addAdditionalDrops(Level level, BlockPos pos, List<ItemStack> drops) {
        prepareForPermanentRemoval();
        super.addAdditionalDrops(level, pos, drops);
        HolderLookup.Provider registries = level.registryAccess();
        for (int i = 0; i < cpus.length; i++) {
            if (packedExactInventories.get(i)) continue;
            KeyCounter owned = new KeyCounter();
            ECOCraftingCPU cpu = cpus[i];
            if (cpu != null) {
                cpu.getLogic().getOwnedItems(owned);
            } else if (deferredInit[i] != null) {
                collectDeferredOwnedItems(deferredInit[i], registries, owned);
            }
            addOwnedDrops(owned, drops, level, pos);
        }
    }

    @Override
    public void clearContent() {
        // AE2 calls this after collecting drops (also when wrenching). Do not serialize those items again.
        prepareForPermanentRemoval();
        for (ECOCraftingCPU cpu : cpus) {
            if (cpu != null) cpu.getLogic().getInventory().clear();
        }
        Arrays.fill(cpus, null);
        Arrays.fill(deferredInit, null);
        setChanged();
        super.clearContent();
    }

    /** Preserve exact-order leftovers as one portable inventory snapshot on the existing core drop. */
    public void packExactInventories(ItemStack drop) {
        if (level == null || level.isClientSide()) return;
        var recovery = new CompoundTag();
        for (int i = 0; i < cpus.length; i++) {
            var cpu = cpus[i];
            boolean exact = cpu != null ? cpu.getLogic().exactInventory().isEnabled()
                : deferredInit[i] != null && (deferredInit[i].getBooleanOr("ecoExactInventory", false)
                    || deferredInit[i].getCompoundOrEmpty("job").getBooleanOr("exactOrder", false));
            if (!exact) continue;
            CompoundTag saved;
            if (cpu != null) {
                cpu.getLogic().cancel();
                saved = new CompoundTag();
                cpu.writeToNBT(saved, level.registryAccess());
            } else {
                saved = deferredInit[i].copy();
                ECOCraftingJobLifecycle.cancelPersistedJob(level, saved);
            }
            saved.remove("job");
            recovery.put("CPU" + i, saved);
            packedExactInventories.set(i);
        }
        if (!recovery.isEmpty()) {
            net.minecraft.world.item.component.CustomData.update(net.minecraft.core.component.DataComponents.CUSTOM_DATA,
                drop, data -> data.put("ecoExactCpuRecovery", recovery));
        }
    }

    public void restoreExactInventories(ItemStack stack) {
        var data = stack.getOrDefault(net.minecraft.core.component.DataComponents.CUSTOM_DATA,
            net.minecraft.world.item.component.CustomData.EMPTY).copyTag().getCompoundOrEmpty("ecoExactCpuRecovery");
        for (int i = 0; i < deferredInit.length; i++) {
            if (data.contains("CPU" + i) && cpus[i] == null && deferredInit[i] == null) {
                deferredInit[i] = data.getCompoundOrEmpty("CPU" + i).copy();
            }
        }
        setChanged();
        if (cluster != null) updateCluster(cluster);
    }

    private static void collectDeferredOwnedItems(
        CompoundTag cpuTag,
        HolderLookup.Provider registries,
        KeyCounter out
    ) {
        ListCraftingInventory inventory = new ListCraftingInventory(ignored -> {});
        inventory.deserialize(LegacyNbt.input(registries, cpuTag).childrenListOrEmpty("inventory"));
        out.addAll(inventory.list);

        CompoundTag jobTag = cpuTag.getCompoundOrEmpty("job");
        long buffered = Math.max(0L, jobTag.getLongOr("bufferedFinalOutput", 0L));
        if (buffered <= 0L) {
            return;
        }
        try {
            GenericStack finalOutput = ECOKeyFactory.readTag(registries, jobTag.getCompoundOrEmpty("finalOutput"));
            if (finalOutput != null) {
                out.add(finalOutput.what(), buffered);
            }
        } catch (RuntimeException e) {
            if (NEConfig.ecoDispatchWatchdogDebug) LOGGER.error("Unable to decode buffered output from deferred ECO crafting CPU", e);
        }
    }

    private static void addOwnedDrops(KeyCounter owned, List<ItemStack> drops, Level level, BlockPos pos) {
        for (Object2LongMap.Entry<AEKey> entry : owned) {
            if (entry.getKey() instanceof AEItemKey itemKey) {
                long amount = entry.getLongValue();
                while (amount > 0L) {
                    int taken = (int) Math.min(amount, itemKey.getMaxStackSize());
                    amount -= taken;
                    drops.add(itemKey.toStack(taken));
                }
            } else {
                entry.getKey().addDrops(entry.getLongValue(), drops, level, pos);
            }
        }
    }

    public void deactivate(ECOCraftingCPU cpu) {
        for (int i = 0; i < cpus.length; i++) {
            if (cpus[i] == cpu) {
                cpus[i] = null;
            }
        }
        markForUpdate();
    }
}
