package cn.dancingsnow.neoecoae.computation;

import appeng.api.config.CpuSelectionMode;
import appeng.api.networking.IGrid;
import appeng.api.networking.crafting.ICraftingPlan;
import appeng.api.networking.crafting.ICraftingRequester;
import appeng.api.networking.crafting.ICraftingSubmitResult;
import appeng.api.networking.security.IActionSource;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

/**
 * Decoupled host boundary consumed by {@link EcoCraftingCpu} and {@link EcoCraftingCpuLogic}
 * so the CPU execution engine can be thoroughly unit-tested without full world/multiblock setup.
 */
public interface EcoCraftingCpuHost {
    int hostTierLevel();

    boolean isCpuHostActive();

    long pooledAvailableStorage();

    int pooledCoProcessors();

    CpuSelectionMode cpuSelectionMode();

    @Nullable Level hostLevel();

    @Nullable IGrid hostGrid();

    IActionSource hostActionSource();

    boolean isPlanRegistered(ICraftingPlan plan);

    void onCpuDeactivated(EcoCraftingCpu cpu);

    void markCpuDirty(EcoCraftingCpu cpu);

    ICraftingSubmitResult submitJobToHost(
        IGrid grid,
        ICraftingPlan job,
        IActionSource src,
        @Nullable ICraftingRequester requester
    );
}
