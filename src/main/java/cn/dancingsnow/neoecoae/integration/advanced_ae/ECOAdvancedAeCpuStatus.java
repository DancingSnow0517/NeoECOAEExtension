package cn.dancingsnow.neoecoae.integration.advanced_ae;

import appeng.api.networking.crafting.ICraftingCPU;
import cn.dancingsnow.neoecoae.integration.common.ECONativeCpuStatus;
import net.pedroksl.advanced_ae.common.cluster.AdvCraftingCPU;
import org.jetbrains.annotations.Nullable;

public final class ECOAdvancedAeCpuStatus {
    private ECOAdvancedAeCpuStatus() {}

    public static boolean isCpu(@Nullable ICraftingCPU cpu) {
        return cpu != null && "net.pedroksl.advanced_ae.common.cluster.AdvCraftingCPU".equals(cpu.getClass().getName());
    }

    @Nullable
    public static ECONativeCpuStatus of(@Nullable ICraftingCPU cpu) {
        // Resolve the optional class only for a live quantum CPU.
        if (!isCpu(cpu)) {
            return null;
        }
        return (ECONativeCpuStatus) ((AdvCraftingCPU) cpu).craftingLogic;
    }
}
