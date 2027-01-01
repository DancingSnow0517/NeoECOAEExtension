package cn.dancingsnow.neoecoae.integration.gregtech;

import appeng.api.crafting.IPatternDetails;
import appeng.api.stacks.AEKey;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.machine.trait.RecipeLogic;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import org.gtlcore.gtlcore.api.machine.trait.IRecipeStatus;
import org.gtlcore.gtlcore.api.recipe.IGTRecipe;
import org.gtlcore.gtlcore.api.recipe.RecipeResult;
import org.gtlcore.gtlcore.common.machine.multiblock.part.ae.MEMolecularAssemblerIOPartMachine;
import org.gtlcore.gtlcore.common.machine.multiblock.part.ae.MEPatternBufferPartMachineBase;
import org.gtlcore.gtlcore.common.machine.multiblock.part.ae.MEPatternBufferProxyPartMachine;
import org.gtlcore.gtlcore.integration.ae2.crafting.IPatternProviderAutoExpand;
import org.gtlcore.gtlcore.integration.ae2.graph.GraphDispatchPreflight;
import org.jetbrains.annotations.Nullable;

/** GTL adds its own pattern buffers and extends GTM recipes and logic through mixins. */
final class GTLProcessing {
    private GTLProcessing() {}

    static boolean isBuffer(Object provider) {
        return provider instanceof MEPatternBufferPartMachineBase;
    }

    static boolean isAssembler(Object provider) {
        return provider instanceof MEMolecularAssemblerIOPartMachine && provider instanceof GraphDispatchPreflight;
    }

    static boolean usesCircuitConfiguration(Object provider) {
        return isBuffer(provider) || provider instanceof IPatternProviderAutoExpand;
    }

    static long capacity(Object provider, IPatternDetails pattern, Map<AEKey, Long> inputs, long requested) {
        if (provider instanceof GraphDispatchPreflight preflight) {
            return preflight.gtlcore$graphCapacity(pattern, inputs, requested);
        }
        return requested;
    }

    static List<BlockPos> proxyPositions(MetaMachine machine) {
        return machine instanceof MEPatternBufferPartMachineBase buffer ? buffer.getBoundProxyPositions() : List.of();
    }

    static @Nullable BlockPos bufferPosition(MetaMachine machine) {
        return machine instanceof MEPatternBufferProxyPartMachine proxy ? proxy.getBufferPos() : null;
    }

    static long parallels(GTRecipe recipe, int fallback) {
        return recipe instanceof IGTRecipe extended ? extended.getRealParallels() : fallback;
    }

    static @Nullable Component workingFailure(RecipeLogic logic) {
        return logic instanceof IRecipeStatus status ? failure(status.getWorkingStatus()) : null;
    }

    static @Nullable Component recipeFailure(RecipeLogic logic, boolean duringCycle) {
        if (!(logic instanceof IRecipeStatus status)) {
            return null;
        }
        var result = status.getRecipeStatus();
        // An idle GTL machine also reports FAIL_FIND after consuming the last batch.
        // Its empty recipe search says nothing about the next batch of this order.
        if (!duringCycle && result == RecipeResult.FAIL_FIND) {
            return null;
        }
        return failure(result);
    }

    private static @Nullable Component failure(@Nullable RecipeResult result) {
        return result == null || result.isSuccess() ? null : result.reason();
    }
}
