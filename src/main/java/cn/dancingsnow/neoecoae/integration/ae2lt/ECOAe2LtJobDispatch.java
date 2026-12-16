package cn.dancingsnow.neoecoae.integration.ae2lt;

import appeng.api.crafting.IPatternDetails;
import appeng.api.networking.crafting.ICraftingProvider;
import appeng.api.stacks.KeyCounter;
import cn.dancingsnow.neoecoae.api.me.provider.ECOJobAwareCraftingProvider;
import java.util.function.BooleanSupplier;

/** Preserves job identity on released time-wheel engines without replacing ordinary provider calls. */
public final class ECOAe2LtJobDispatch {
    private ECOAe2LtJobDispatch() {}

    public static boolean push(Object logic, ICraftingProvider provider, IPatternDetails pattern,
            KeyCounter[] inputs, BooleanSupplier ordinary) {
        var result = pushForJob(provider, pattern, inputs, ECOAe2LtCancellationBridge.craftingId(logic));
        return result != null ? result : ordinary.getAsBoolean();
    }

    // Only null delegates to LT. A rejected job-aware push must never be attempted again.
    static @org.jetbrains.annotations.Nullable Boolean pushForJob(ICraftingProvider provider,
            IPatternDetails pattern, KeyCounter[] inputs, java.util.UUID job) {
        return job != null && provider instanceof ECOJobAwareCraftingProvider aware
                ? aware.pushPattern(pattern, inputs, job) : null;
    }
}
