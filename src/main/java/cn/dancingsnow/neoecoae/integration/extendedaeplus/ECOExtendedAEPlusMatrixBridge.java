package cn.dancingsnow.neoecoae.integration.extendedaeplus;

import appeng.api.crafting.IPatternDetails;
import appeng.crafting.pattern.AECraftingPattern;
import appeng.api.networking.crafting.ICraftingProvider;
import appeng.api.stacks.KeyCounter;
import appeng.blockentity.crafting.IMolecularAssemblerSupportedPattern;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import cn.dancingsnow.neoecoae.api.me.provider.ECOFastPathDispatchProvider;
import cn.dancingsnow.neoecoae.api.me.provider.ECOIndeterminateBatchException;
import cn.dancingsnow.neoecoae.integration.common.ECOMolecularBatchVerification;
import org.jetbrains.annotations.Nullable;

/**
 * Optional reflection boundary for ExtendedAE Plus' super and ultimate assembler matrices.
 *
 * <p>The normal AE2 provider contract only accepts one logical pattern at a time. ExtendedAE Plus adds a
 * scaled molecular-assembler pattern so its matrices can queue an entire C-series task in one provider call.
 * Keeping both the matrix type and the scaled-pattern type behind reflection lets NeoECO load without EAP.</p>
 */
public final class ECOExtendedAEPlusMatrixBridge {
    private static final ReflectionApi API = ReflectionApi.load();

    private ECOExtendedAEPlusMatrixBridge() {
    }

    /** Only installed on the known unscaled EAEP wrapper. Its stricter input checks still apply. */
    public interface StrictAssembler {
        @Nullable AECraftingPattern neoecoae$craftingDelegate();
    }

    public static boolean supportsProvider(ICraftingProvider provider) {
        // EAP represents both normal and ultimate structures with this same provider superclass.
        return API != null && (API.matrixProviderType().isInstance(provider) || API.isSuperPatternCore(provider));
    }

    @Nullable
    public static ECOFastPathDispatchProvider adapt(ICraftingProvider provider) {
        if (!supportsProvider(provider)) return null;
        return context -> {
            if (!supports(provider, context.pattern()) || provider.isBusy()) return null;
            if (!context.containerItems().isEmpty()
                    && !EAEPSuperMatrixWork.Owner.class.isAssignableFrom(API.matrixProviderType()))
                return null;
            var copy = ECOMolecularBatchVerification.inspect(context);
            if (copy == null) return null;
            if (!copy.independent()) {
                return provider instanceof EAEPSuperMatrixWork.Owner
                                && !context.containerItems().isEmpty()
                        ? EAEPSuperMatrixToolBatch.prepare(provider, context, copy)
                        : null;
            }
            return new ECOFastPathDispatchProvider.Preparation(
                    Long.MAX_VALUE,
                    null,
                    false,
                    batch -> {
                        // A pattern core can move back to an ordinary ExtendedAE matrix after
                        // preparation.
                        if (!supports(provider, context.pattern()) || provider.isBusy())
                            return false;
                        IPatternDetails scaled =
                                batch.craftCount() == 1
                                        ? context.pattern()
                                        : scale(context.pattern(), batch.craftCount());
                        KeyCounter[] inputs =
                                multiplyInputHolder(context.inputCounters(), batch.craftCount());
                        if (scaled == null || inputs == null) return false;
                        try {
                            return provider.pushPattern(scaled, inputs);
                        } catch (RuntimeException failure) {
                            throw new ECOIndeterminateBatchException(
                                    "EAP matrix acceptance is unknown", failure);
                        }
                    });
        };
    }

    /** Candidate for counted dispatch; the actual input grid and returned items are verified in prepare. */
    public static boolean supports(ICraftingProvider provider, IPatternDetails pattern) {
        return pattern instanceof IMolecularAssemblerSupportedPattern && supportsProvider(provider)
                && !API.scaledPatternType().isInstance(pattern);
    }

    /** Creates EAP's scaled wrapper without linking NeoECO to EAP at class-load time. */
    @Nullable
    public static IPatternDetails scale(IPatternDetails pattern, long multiplier) {
        if (API == null || multiplier <= 1L || !(pattern instanceof IMolecularAssemblerSupportedPattern)) {
            return null;
        }
        try {
            return (IPatternDetails) API.scaledPatternConstructor().newInstance(pattern, multiplier);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
            return null;
        }
    }

    /** Copies one extracted AE2 input table and multiplies every slot for a scaled provider call. */
    @Nullable
    public static KeyCounter[] multiplyInputHolder(@Nullable KeyCounter[] source, long multiplier) {
        if (source == null || multiplier <= 0L) {
            return null;
        }
        try {
            KeyCounter[] result = new KeyCounter[source.length];
            for (int slot = 0; slot < source.length; slot++) {
                KeyCounter target = new KeyCounter();
                KeyCounter original = source[slot];
                if (original != null) {
                    for (var entry : original) {
                        if (entry.getKey() == null || entry.getLongValue() <= 0L) {
                            continue;
                        }
                        target.add(entry.getKey(), Math.multiplyExact(entry.getLongValue(), multiplier));
                    }
                }
                result[slot] = target;
            }
            return result;
        } catch (ArithmeticException failure) {
            return null;
        }
    }

    private record ReflectionApi(
            Class<?> matrixProviderType,
            Class<?> scaledPatternType,
            Constructor<?> scaledPatternConstructor,
            @Nullable Method patternCoreCluster) {
        boolean isSuperPatternCore(Object provider) {
            if (patternCoreCluster == null || !patternCoreCluster.getDeclaringClass().isInstance(provider)) return false;
            try {
                return patternCoreCluster.invoke(provider) != null;
            } catch (ReflectiveOperationException | RuntimeException unavailable) {
                return false;
            }
        }

        @Nullable
        private static ReflectionApi load() {
            try {
                ClassLoader loader = ECOExtendedAEPlusMatrixBridge.class.getClassLoader();
                Class<?> molecularPattern = IMolecularAssemblerSupportedPattern.class;
                Class<?> matrixProvider = Class.forName(
                    "com.extendedae_plus.content.matrix.supermatrix.SuperAssemblerMatrixBlockEntity",
                    false, loader);
                Class<?> scaledPattern = Class.forName(
                    "com.extendedae_plus.api.crafting.ScaledMolecularAssemblerPattern",
                    false, loader);
                Constructor<?> constructor = scaledPattern.getConstructor(molecularPattern, long.class);
                Method patternCoreCluster = null;
                try {
                    patternCoreCluster = Class.forName(
                        "com.extendedae_plus.content.matrix.PatternCorePlusBlockEntity", false, loader)
                        .getMethod("eap$getSuperMatrixCluster");
                } catch (ReflectiveOperationException | LinkageError unavailable) {
                    // Older EAEP versions only expose the controller provider.
                }
                return new ReflectionApi(matrixProvider, scaledPattern, constructor, patternCoreCluster);
            } catch (ReflectiveOperationException | LinkageError unavailable) {
                return null;
            }
        }
    }
}
