package cn.dancingsnow.neoecoae.integration.appmek;

import appeng.api.stacks.AEKey;
import me.ramidzkh.mekae2.ae2.MekanismKey;
import mekanism.api.chemical.ChemicalAttributeValidator;

/**
 * Isolated Mekanism chemical safety validator so {@link MekanismKey} and Mekanism API classes are
 * only loaded when {@code appmek} is active.
 */
public final class AppMekChemicalValidation {
    private AppMekChemicalValidation() {
    }

    /**
     * Returns {@code true} when {@code what} is a {@link MekanismKey} permitted in standard AE2
     * chemical storage cells (rejecting radioactive and other disallowed chemicals).
     */
    public static boolean accepts(AEKey what) {
        return what instanceof MekanismKey key
            && ChemicalAttributeValidator.DEFAULT.process(key.toResource());
    }
}
