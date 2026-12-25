package cn.dancingsnow.neoecoae.integration.extendedaeplus;

import appeng.api.crafting.IPatternDetails;
import cn.dancingsnow.neoecoae.grid.crafting.amount.PlannerAmount;
import com.extendedae_plus.api.crafting.ScaledMolecularAssemblerPattern;
import com.extendedae_plus.api.crafting.ScaledProcessingPattern;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import it.unimi.dsi.fastutil.objects.ReferenceSet;
import java.math.BigInteger;
import java.util.*;

/** Removes only EAEP's automatic execution wrappers, never encoded amounts or other mods' semantics. */
public final class ECOExternalPatternNormalization {
    private static final String MOLECULAR = "com.extendedae_plus.api.crafting.ScaledMolecularAssemblerPattern";
    private static final Set<String> TYPES = Set.of(
            "com.extendedae_plus.api.crafting.ScaledProcessingPattern",
            "com.extendedae_plus.api.crafting.ScaledProcessingPatternAdv",
            MOLECULAR
    );
    private ECOExternalPatternNormalization() {}

    public static Map<IPatternDetails, BigInteger> normalize(Map<IPatternDetails, Long> tasks) {
        Map<IPatternDetails, BigInteger> result = new LinkedHashMap<>();
        normalizeQuantities(tasks).forEach((pattern, count) -> result.put(pattern, count.toBigInteger()));
        return result;
    }

    public static Map<IPatternDetails, PlannerAmount> normalizeQuantities(Map<IPatternDetails, Long> tasks) {
        Map<IPatternDetails, PlannerAmount> result = new LinkedHashMap<>();
        tasks.forEach((pattern, count) -> {
            if (count <= 0) {
                return;
            }

            PlannerAmount copies = PlannerAmount.of(count);
            ReferenceSet<IPatternDetails> seen = null;
            while (TYPES.contains(pattern.getClass().getName())) {
                if (seen == null) {
                    seen = new ReferenceOpenHashSet<>();
                }
                if (!seen.add(pattern)) {
                    throw new IllegalArgumentException("Cyclic EAEP wrapper");
                }

                var original = originalPattern(pattern);
                copies = copies.multiply(multiplier(pattern, original));
                pattern = original;
            }
            result.merge(pattern, copies, PlannerAmount::add);
        });
        return result;
    }

    // Only resolve EAEP after the exact class-name check. The AdvancedAE wrapper inherits getOriginal().
    private static IPatternDetails originalPattern(IPatternDetails pattern) {
        try {
            if (MOLECULAR.equals(pattern.getClass().getName())) {
                return ((ScaledMolecularAssemblerPattern) pattern).getOriginal();
            }
            return ((ScaledProcessingPattern) pattern).getOriginal();
        } catch (RuntimeException | LinkageError failure) {
            throw new IllegalArgumentException("Unsupported EAEP execution wrapper", failure);
        }
    }

    private static long multiplier(IPatternDetails scaled, IPatternDetails original) {
        var outputs = java.util.Arrays.asList(scaled.getOutputs());
        var base = java.util.Arrays.asList(original.getOutputs());
        if (outputs.isEmpty() || outputs.size() != base.size() || cn.dancingsnow.neoecoae.platform.JdkCompat.first(base).amount() <= 0)
            throw new IllegalArgumentException("Invalid EAEP output shape");
        long n = cn.dancingsnow.neoecoae.platform.JdkCompat.first(outputs).amount() / cn.dancingsnow.neoecoae.platform.JdkCompat.first(base).amount();
        if (n <= 0) throw new IllegalArgumentException("Invalid EAEP multiplier");
        for (int i = 0; i < outputs.size(); i++) {
            if (!outputs.get(i).what().equals(base.get(i).what())
                    || !PlannerAmount.of(outputs.get(i).amount())
                        .equals(PlannerAmount.of(base.get(i).amount()).multiply(n)))
                throw new IllegalArgumentException("Non-linear EAEP outputs");
        }
        var inputs = scaled.getInputs();
        var originals = original.getInputs();
        if (inputs.length != originals.length) throw new IllegalArgumentException("Invalid EAEP input shape");
        for (int i = 0; i < inputs.length; i++) {
            if (!Arrays.equals(inputs[i].getPossibleInputs(), originals[i].getPossibleInputs())
                    || !PlannerAmount.of(inputs[i].getMultiplier())
                        .equals(PlannerAmount.of(originals[i].getMultiplier()).multiply(n)))
                throw new IllegalArgumentException("Non-linear EAEP inputs");
        }
        return n;
    }
}
