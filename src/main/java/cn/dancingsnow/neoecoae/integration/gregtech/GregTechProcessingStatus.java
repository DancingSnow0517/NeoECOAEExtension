package cn.dancingsnow.neoecoae.integration.gregtech;

import static cn.dancingsnow.neoecoae.integration.gregtech.ECOGregTechProcessingDispatch.HAS_GTL;

import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import cn.dancingsnow.neoecoae.api.me.diagnostics.ECOProcessingStatusReader;
import cn.dancingsnow.neoecoae.api.me.diagnostics.ECOProcessingTargetProvider.Target;
import cn.dancingsnow.neoecoae.grid.crafting.display.processing.ECOProcessingProgress.Machine;
import cn.dancingsnow.neoecoae.grid.crafting.display.processing.ECOProcessingProgress.State;
import cn.dancingsnow.neoecoae.grid.crafting.display.processing.ECOProcessingSamples;
import com.gregtechceu.gtceu.api.machine.IMachineBlockEntity;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.machine.feature.IRecipeLogicMachine;
import com.gregtechceu.gtceu.api.machine.feature.multiblock.IMultiController;
import com.gregtechceu.gtceu.api.machine.trait.RecipeLogic;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.ingredient.FluidIngredient;
import com.gregtechceu.gtceu.integration.ae2.machine.MEPatternBufferPartMachine;
import com.gregtechceu.gtceu.integration.ae2.machine.MEPatternBufferProxyPartMachine;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.fluids.FluidStack;
import org.jetbrains.annotations.Nullable;

/** Observes stored links and the current cycle without resolving controllers or running recipe checks. */
public final class GregTechProcessingStatus implements ECOProcessingStatusReader {
    // Keep optional mixin classes out of the reader's constant pool when a different GTM layout is selected.
    public interface Part {
        Set<BlockPos> neoecoae$getControllerPositions();
    }

    public interface Buffer {
        Set<BlockPos> neoecoae$getProxies();
    }

    public interface WaitingReason {
        @Nullable Component neoecoae$getWaitingReason();
    }

    public interface TotalRuns {
        int getTotalRuns();
    }

    static @Nullable MetaMachine machine(BlockEntity be) {
        return be instanceof IMachineBlockEntity holder ? holder.getMetaMachine() : null;
    }

    static @Nullable IRecipeLogicMachine recipeMachine(BlockEntity be) {
        if (machine(be) instanceof IRecipeLogicMachine workable && workable.getRecipeLogic() != null) {
            return workable;
        }
        return null;
    }

    static @Nullable BlockEntity holder(Object candidate) {
        if (candidate instanceof MetaMachine meta && meta.getHolder() instanceof BlockEntity be && machine(be) == meta) {
            return be;
        }
        return null;
    }

    static boolean isBuffer(Object candidate) {
        return candidate instanceof MEPatternBufferPartMachine || HAS_GTL && GTLProcessing.isBuffer(candidate);
    }

    @Override
    public boolean supports(BlockEntity be) {
        return be instanceof IMachineBlockEntity;
    }

    @Override
    public Observation read(BlockEntity be, Context context) {
        var machine = machine(be);
        if (machine instanceof IRecipeLogicMachine workable) {
            var logic = workable.getRecipeLogic();
            if (logic != null) {
                return Observation.sample(sampleMachine(be, logic, context.output()));
            }
        }
        if (machine == null || be.getLevel() == null) {
            return Observation.EMPTY;
        }

        // getControllers(), getProxies() and getBuffer() may resolve or prune unloaded links.
        var dimension = be.getLevel().dimension().location();
        var links = new ArrayList<Target>();
        if (machine instanceof Part part) {
            for (var pos : part.neoecoae$getControllerPositions()) {
                links.add(new Target(dimension, pos));
            }
        }
        for (var pos : proxyPositions(machine)) {
            links.add(new Target(dimension, pos));
        }
        BlockPos buffer = null;
        if (machine instanceof MEPatternBufferProxyPartMachine proxy) {
            buffer = proxy.getBufferPos();
        } else if (HAS_GTL) {
            buffer = GTLProcessing.bufferPosition(machine);
        }
        if (buffer != null) {
            links.add(new Target(dimension, buffer));
        }
        return new Observation(null, links);
    }

    private static Iterable<BlockPos> proxyPositions(MetaMachine machine) {
        if (machine instanceof Buffer buffer) {
            return buffer.neoecoae$getProxies();
        }
        return HAS_GTL ? GTLProcessing.proxyPositions(machine) : List.of();
    }

    private static Machine sampleMachine(BlockEntity be, RecipeLogic logic, AEKey output) {
        var recipe = logic.getLastRecipe();
        boolean matches = recipe != null && produces(recipe, output);
        boolean paused = logic.isSuspend();
        boolean waiting = logic.isWaiting();
        boolean working = logic.isWorking();
        var reason = paused || waiting || !working ? failureReason(logic, waiting || paused) : Component.empty();
        State state;
        if (paused) {
            state = State.PAUSED;
        } else if (waiting || (!working && !reason.getString().isEmpty())) {
            state = State.WAITING;
        } else {
            state = matches && working ? State.RUNNING : State.QUEUED;
        }

        int duration = matches && (working || waiting || paused) ? logic.getMaxProgress() : 0;
        if (duration <= 0) {
            return ECOProcessingSamples.cycle(be, "", 0, 0, 0, state, reason);
        }
        String id = recipe.id == null ? "" : recipe.id.toString();
        return ECOProcessingSamples.cycle(be, id, logic.getProgress(), duration, parallels(recipe), state, reason);
    }

    private static long parallels(GTRecipe recipe) {
        int runs = recipe instanceof TotalRuns counted ? counted.getTotalRuns() : recipe.parallels;
        return HAS_GTL ? GTLProcessing.parallels(recipe, runs) : runs;
    }

    private static Component failureReason(RecipeLogic logic, boolean duringCycle) {
        var reasons = new LinkedHashMap<String, Component>();
        if (duringCycle && HAS_GTL) {
            addReason(reasons, GTLProcessing.workingFailure(logic));
        }
        if (logic instanceof WaitingReason access) {
            addReason(reasons, access.neoecoae$getWaitingReason());
        }
        if (HAS_GTL) {
            addReason(reasons, GTLProcessing.recipeFailure(logic, duringCycle));
        }
        if (logic.machine instanceof IMultiController controller && !controller.isFormed()) {
            addReason(reasons, Component.translatable("gui.neoecoae.processing.unformed"));
        }
        var combined = Component.empty();
        for (var reason : reasons.values()) {
            if (!combined.getSiblings().isEmpty()) {
                combined.append("；");
            }
            combined.append(reason.copy());
        }
        return combined;
    }

    private static void addReason(Map<String, Component> reasons, @Nullable Component reason) {
        if (reason == null) {
            return;
        }
        String text = reason.getString();
        if (!text.isBlank()) {
            reasons.putIfAbsent(text, reason);
        }
    }

    private static boolean produces(GTRecipe recipe, AEKey output) {
        for (var contents : recipe.outputs.values()) {
            for (var content : contents) {
                if (matches(content.getContent(), output)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean matches(Object content, AEKey output) {
        if (output instanceof AEItemKey item) {
            if (content instanceof ItemStack stack) {
                return item.matches(stack);
            }
            if (content instanceof Ingredient ingredient) {
                for (var stack : ingredient.getItems()) {
                    if (item.matches(stack)) {
                        return true;
                    }
                }
            }
        } else if (output instanceof AEFluidKey fluid) {
            if (content instanceof FluidStack stack) {
                return fluid.matches(stack);
            }
            if (content instanceof com.lowdragmc.lowdraglib.side.fluid.FluidStack stack) {
                return fluid.getFluid() == stack.getFluid() && Objects.equals(fluid.getTag(), stack.getTag());
            }
            // getStacks() changes from LDLib to Forge stacks. Both versions expose the same values and NBT.
            if (content instanceof FluidIngredient ingredient && Objects.equals(fluid.getTag(), ingredient.getNbt())) {
                for (var value : ingredient.values) {
                    if (value.getFluids().contains(fluid.getFluid())) {
                        return true;
                    }
                }
            }
        }
        return false;
    }
}
