package cn.dancingsnow.neoecoae.integration.ae2lt;

import appeng.api.config.Actionable;
import appeng.api.networking.crafting.ICraftingCPU;
import appeng.api.stacks.AEKey;
import com.moakiee.ae2lt.api.crafting.Ae2LtCraftingIntegration;
import java.math.BigInteger;
import java.util.UUID;

public final class ECOAe2LtCraftingAdapter {
    private ECOAe2LtCraftingAdapter() {}

    public static long insertCpuOutput(ICraftingCPU cpu, UUID job, AEKey key, long amount, Actionable mode) {
        if (!ECOAe2LtCallbacks.registered()) {
            return 0L;
        }
        return Ae2LtCraftingIntegration.insertCpuOutput(cpu, job, key, amount, mode);
    }

    public static BigInteger insertExactCpuOutput(
            ICraftingCPU cpu,
            UUID job,
            AEKey key,
            BigInteger amount,
            Actionable mode
    ) {
        if (!ECOAe2LtCallbacks.registered()) {
            return BigInteger.ZERO;
        }
        return Ae2LtCraftingIntegration.insertExactCpuOutput(cpu, job, key, amount, mode);
    }
}
