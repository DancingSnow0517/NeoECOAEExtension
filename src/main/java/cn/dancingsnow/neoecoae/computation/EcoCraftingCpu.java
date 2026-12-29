package cn.dancingsnow.neoecoae.computation;

import appeng.api.config.CpuSelectionMode;
import appeng.api.networking.IGrid;
import appeng.api.networking.crafting.CraftingJobStatus;
import appeng.api.networking.crafting.ICraftingCPU;
import appeng.api.networking.crafting.ICraftingPlan;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;
import appeng.crafting.CraftingPlan;
import cn.dancingsnow.neoecoae.api.crafting.EcoCraftingProgressApi;
import cn.dancingsnow.neoecoae.api.crafting.EcoDispatchSnapshot;
import java.util.List;
import java.util.Map;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

/**
 * AE2 {@link ICraftingCPU} backed by an ECO Computation Subsystem threading slot (or a lightweight
 * placeholder advertising the cluster's remaining free thread capacity).
 */
public final class EcoCraftingCpu implements ICraftingCPU, EcoCraftingProgressApi.DispatchSnapshotSource {
    private final EcoCraftingCpuHost host;
    private final boolean placeholder;
    private final EcoCraftingCpuLogic logic;
    private @Nullable ICraftingPlan plan;
    private long reservedBytes;

    public EcoCraftingCpu(EcoCraftingCpuHost host, @Nullable ICraftingPlan plan) {
        this(host, plan, false);
    }

    public static EcoCraftingCpu placeholder(EcoCraftingCpuHost host) {
        return new EcoCraftingCpu(host, null, true);
    }

    private EcoCraftingCpu(EcoCraftingCpuHost host, @Nullable ICraftingPlan plan, boolean placeholder) {
        this.host = host;
        this.plan = plan;
        this.placeholder = placeholder;
        this.reservedBytes = plan != null ? Math.max(0L, plan.bytes()) : 0L;
        this.logic = new EcoCraftingCpuLogic(this);
    }

    public EcoCraftingCpuHost host() {
        return host;
    }

    public boolean isPlaceholder() {
        return placeholder;
    }

    public EcoCraftingCpuLogic logic() {
        return logic;
    }

    public @Nullable ICraftingPlan plan() {
        return plan;
    }

    public long reservedBytes() {
        return reservedBytes;
    }

    @Override
    public List<EcoDispatchSnapshot> queryActiveDispatches() {
        return placeholder ? List.of() : logic.queryActiveDispatches();
    }

    @Override
    public boolean isBusy() {
        return !placeholder && (logic.hasJob() || logic.hasOwnedItems());
    }

    @Override
    public @Nullable CraftingJobStatus getJobStatus() {
        if (placeholder) {
            return null;
        }
        GenericStack finalOutput = logic.finalJobOutput();
        if (finalOutput == null) {
            return null;
        }
        long start = logic.startItemCount();
        long remaining = logic.remainingItemCount();
        long progress = Math.max(0L, start - remaining);
        return new CraftingJobStatus(finalOutput, start, progress, logic.elapsedTimeNanos());
    }

    @Override
    public void cancelJob() {
        if (placeholder) {
            return;
        }
        logic.cancel();
        host.onCpuDeactivated(this);
    }

    @Override
    public long getAvailableStorage() {
        if (placeholder || plan == null || !host.isPlanRegistered(plan)) {
            return host.pooledAvailableStorage();
        }
        return reservedBytes;
    }

    @Override
    public int getCoProcessors() {
        return host.pooledCoProcessors();
    }

    @Override
    public @Nullable Component getName() {
        return null;
    }

    @Override
    public CpuSelectionMode getSelectionMode() {
        return host.cpuSelectionMode();
    }

    public boolean isActive() {
        return host.isCpuHostActive();
    }

    public @Nullable Level level() {
        return host.hostLevel();
    }

    public @Nullable IGrid grid() {
        return host.hostGrid();
    }

    public IActionSource actionSource() {
        return host.hostActionSource();
    }

    public void markDirty() {
        host.markCpuDirty(this);
    }

    public void deactivate() {
        if (!placeholder) {
            host.onCpuDeactivated(this);
        }
    }

    public void save(ValueOutput out) {
        logic.save(out);
        if (plan != null) {
            ValueOutput planOut = out.child("plan");
            planOut.store("output", GenericStack.CODEC, plan.finalOutput());
            planOut.putLong("bytes", reservedBytes);
            planOut.putBoolean("simulation", plan.simulation());
            planOut.putBoolean("multiplePaths", plan.multiplePaths());
        }
    }

    public boolean load(ValueInput in) {
        var planInOpt = in.child("plan");
        if (planInOpt.isEmpty()) {
            return false;
        }
        ValueInput planIn = planInOpt.get();
        GenericStack output = planIn.read("output", GenericStack.CODEC).orElse(null);
        if (output == null) {
            return false;
        }
        long bytes = Math.max(0L, planIn.getLongOr("bytes", 0L));
        boolean simulation = planIn.getBooleanOr("simulation", false);
        boolean multiplePaths = planIn.getBooleanOr("multiplePaths", false);
        CraftingPlan restoredPlan = new CraftingPlan(
            output,
            bytes,
            simulation,
            multiplePaths,
            new KeyCounter(),
            new KeyCounter(),
            new KeyCounter(),
            Map.of()
        );
        logic.load(in);
        this.plan = restoredPlan;
        this.reservedBytes = bytes;
        return true;
    }
}
