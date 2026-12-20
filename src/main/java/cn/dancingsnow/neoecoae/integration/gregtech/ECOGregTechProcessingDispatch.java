package cn.dancingsnow.neoecoae.integration.gregtech;

import appeng.api.crafting.IPatternDetails;
import appeng.api.networking.crafting.ICraftingProvider;
import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.KeyCounter;
import cn.dancingsnow.neoecoae.grid.crafting.execution.batch.ECOBatchInputScaling;
import java.util.HashMap;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.fml.ModList;

/** Optional GT transports and physical buffer limits. ECO owns batch sizing independently of GTL auto-expand. */
public final class ECOGregTechProcessingDispatch {
    static final boolean HAS_GTL = ModList.get().isLoaded("gtlcore");
    private static final ResourceLocation CIRCUIT = new ResourceLocation("gtceu", "programmed_circuit");
    private static final ECOBatchInputScaling CIRCUIT_SCALING = new ECOBatchInputScaling(
            key -> key instanceof AEItemKey && CIRCUIT.equals(key.getId())
    );
    private static final ThreadLocal<BufferPush> CURRENT_PUSH = new ThreadLocal<>();

    private ECOGregTechProcessingDispatch() {}

    /** Added only when the native GT buffer's physical-input call has been adapted successfully. */
    public interface BatchInputProvider {}

    public static boolean isBuffer(Object provider) {
        if (provider instanceof BatchInputProvider) {
            return true;
        }
        try {
            return HAS_GTL && GTLProcessing.isBuffer(provider);
        } catch (LinkageError unsupported) {
            return false;
        }
    }

    public static boolean isBatchProvider(Object provider) {
        try {
            return isBuffer(provider) || HAS_GTL && GTLProcessing.isAssembler(provider);
        } catch (LinkageError unsupported) {
            return false;
        }
    }

    public static ECOBatchInputScaling inputScaling(Object provider) {
        try {
            return HAS_GTL && GTLProcessing.usesCircuitConfiguration(provider)
                    ? CIRCUIT_SCALING : ECOBatchInputScaling.LINEAR;
        } catch (LinkageError unsupported) {
            // Earlier GTL releases may lack the AE2 auto-expand contract.
            return ECOBatchInputScaling.LINEAR;
        }
    }

    public static boolean supportsInputs(KeyCounter[] inputs) {
        for (var counter : inputs) {
            for (var entry : counter) {
                if (!(entry.getKey() instanceof AEItemKey) && !(entry.getKey() instanceof AEFluidKey)) {
                    return false;
                }
            }
        }
        return true;
    }

    /** Queried for every chunk, before any debit. GTL accounts for already buffered quantities. */
    public static long maxOperations(Object provider, IPatternDetails pattern, KeyCounter[] inputs, long requested) {
        if (requested <= 0) {
            return 0;
        }
        if (!HAS_GTL || provider instanceof BatchInputProvider) {
            return requested;
        }

        try {
            var perCraft = new HashMap<AEKey, Long>();
            for (var counter : inputs) {
                for (var entry : counter) {
                    perCraft.merge(entry.getKey(), entry.getLongValue(), Math::addExact);
                }
            }
            long capacity = GTLProcessing.capacity(provider, pattern, perCraft, requested);
            return Math.max(0L, Math.min(requested, capacity));
        } catch (RuntimeException | LinkageError unavailable) {
            // A failed preflight can still use the ordinary single-copy admission contract.
            return 1L;
        }
    }

    /** Public admission sees the original pattern. Only the slot's emission sees the execution view. */
    public static boolean pushBuffer(
            ICraftingProvider provider,
            IPatternDetails pattern,
            IPatternDetails executionPattern,
            KeyCounter[] totals
    ) {
        var previous = CURRENT_PUSH.get();
        CURRENT_PUSH.set(new BufferPush(pattern, executionPattern, totals));
        try {
            return provider.pushPattern(pattern, totals);
        } finally {
            if (previous == null) {
                CURRENT_PUSH.remove();
            } else {
                CURRENT_PUSH.set(previous);
            }
        }
    }

    public static IPatternDetails bufferExecutionPattern(IPatternDetails pattern, KeyCounter[] inputs) {
        var push = CURRENT_PUSH.get();
        return push != null && push.pattern() == pattern && push.inputs() == inputs ? push.execution() : pattern;
    }

    private record BufferPush(IPatternDetails pattern, IPatternDetails execution, KeyCounter[] inputs) {}
}
