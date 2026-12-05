package cn.dancingsnow.neoecoae.grid.crafting.execution.input;

import appeng.api.crafting.IPatternDetails;
import appeng.api.stacks.AEKey;
import cn.dancingsnow.neoecoae.integration.ae2.AE2PatternIntrospection;
import com.google.common.collect.MapMaker;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import java.util.Map;
import org.jetbrains.annotations.Nullable;

/**
 * Weak, reload-aware memoization for AE2 recipe remainders.
 *
 * <p>AE2 rebuilds the complete crafting input whenever it asks one crafting-pattern input what remains after
 * consuming a concrete key. During dispatch the same immutable pattern input and concrete key are queried many
 * times, while inventory availability is still checked separately on every attempt. Caching only this pure
 * mapping removes the repeated ItemStack/component construction without retaining resolved inventory state or
 * keeping obsolete decoded patterns alive.</p>
 */
public final class ECOCraftingRemainderCache {
    private static final ECOCraftingRemainderCache SHARED = new ECOCraftingRemainderCache();

    // Weak identity keys match the lifetime of AE2's decoded pattern inputs without retaining obsolete patterns.
    private final Map<IPatternDetails.IInput, Map<AEKey, CachedRemainder>> byInput =
        new MapMaker().weakKeys().makeMap();
    private long reloadGeneration = Long.MIN_VALUE;
    private final Map<IPatternDetails.IInput, Map<AEKey, CachedRemainder>> recentInputs = new Reference2ObjectOpenHashMap<>();

    public static ECOCraftingRemainderCache shared() {
        return SHARED;
    }

    @Nullable
    public synchronized AEKey get(IPatternDetails.IInput input, AEKey key) {
        long currentGeneration = AE2PatternIntrospection.reloadGeneration();
        if (reloadGeneration != currentGeneration) {
            byInput.clear();
            recentInputs.clear();
            reloadGeneration = currentGeneration;
        }

        Map<AEKey, CachedRemainder> byKey = recentInputs.get(input);
        if (byKey == null) {
            byKey = byInput.computeIfAbsent(input, ignored -> new Object2ObjectOpenHashMap<>());
            // Bound strong references while avoiding weak-map lookups for frequently reused inputs.
            if (recentInputs.size() >= 128) recentInputs.clear();
            recentInputs.put(input, byKey);
        }
        CachedRemainder cached = byKey.get(key);
        if (cached != null) {
            return cached.key;
        }

        AEKey remainder = input.getRemainingKey(key);
        byKey.put(key, new CachedRemainder(remainder));
        return remainder;
    }

    private record CachedRemainder(@Nullable AEKey key) {
    }
}
