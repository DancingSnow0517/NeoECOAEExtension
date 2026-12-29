package cn.dancingsnow.neoecoae.integration.common;

import appeng.api.networking.crafting.ICraftingCPU;
import appeng.crafting.inv.ListCraftingInventory;
import appeng.me.cluster.implementations.CraftingCPUCluster;
import cn.dancingsnow.neoecoae.grid.crafting.execution.external.ECOExternalCpuJob;
import cn.dancingsnow.neoecoae.integration.advanced_ae.ECOAdvancedAeCpuStatus;
import org.jetbrains.annotations.Nullable;

/** Both native CPU implementations expose the inventory even while returning a finished job's items. */
public interface ECONativeCpuStatus {
    @Nullable
    static ECONativeCpuStatus of(@Nullable ICraftingCPU cpu) {
        if (cpu instanceof CraftingCPUCluster cluster) {
            return (ECONativeCpuStatus) cluster.craftingLogic;
        }
        return ECOAdvancedAeCpuStatus.of(cpu);
    }

    ListCraftingInventory getInventory();

    @Nullable
    ECOExternalCpuJob neoecoae$currentJob();

    boolean isCantStoreItems();

    boolean isJobSuspended();

    void setJobSuspended(boolean suspended);
}
