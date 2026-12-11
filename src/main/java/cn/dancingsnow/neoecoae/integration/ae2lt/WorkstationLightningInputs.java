package cn.dancingsnow.neoecoae.integration.ae2lt;

import appeng.api.stacks.AEKey;
import com.moakiee.ae2lt.machine.lightningchamber.recipe.LightningSimulationRecipeService;
import com.moakiee.ae2lt.me.key.LightningKey;
import org.jetbrains.annotations.Nullable;

/** Keep optional AE2LT classes out of ordinary workstation and viewer class loading. */
public record WorkstationLightningInputs(AEKey extreme, AEKey high, long ratio) {
    public static @Nullable WorkstationLightningInputs forExtreme(AEKey key) {
        if (!key.getClass().getName().equals("com.moakiee.ae2lt.me.key.LightningKey")) return null;
        return key.equals(Access.PAIR.extreme) ? Access.PAIR : null;
    }

    private static final class Access {
        private static final WorkstationLightningInputs PAIR = new WorkstationLightningInputs(
            LightningKey.EXTREME_HIGH_VOLTAGE, LightningKey.HIGH_VOLTAGE, LightningSimulationRecipeService.EXTREME_TO_HIGH_RATIO);
    }
}
