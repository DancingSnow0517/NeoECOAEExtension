package cn.dancingsnow.neoecoae.integration.common;

import appeng.api.stacks.AEKey;
import java.util.function.BiPredicate;
import org.jspecify.annotations.Nullable;

/**
 * Optional bridge allowing integrations (such as Mekanism crafting progress) to match an
 * {@link AEKey} against a Mekanism {@code ChemicalResource} without hard-depending on Applied
 * Mekanistics ({@code appmek}) classes.
 */
public final class EcoChemicalKeyBridge {
    private static volatile @Nullable BiPredicate<AEKey, Object> matcher;

    private EcoChemicalKeyBridge() {
    }

    public static void registerMatcher(BiPredicate<AEKey, Object> chemicalMatcher) {
        matcher = chemicalMatcher;
    }

    public static boolean matches(@Nullable AEKey key, @Nullable Object chemicalResource) {
        BiPredicate<AEKey, Object> current = matcher;
        if (current == null || key == null || chemicalResource == null) {
            return false;
        }
        return current.test(key, chemicalResource);
    }
}
