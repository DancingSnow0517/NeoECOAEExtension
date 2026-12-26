package cn.dancingsnow.neoecoae.blocks.entity;

import cn.dancingsnow.neoecoae.all.NERecipeTypes;
import cn.dancingsnow.neoecoae.integration.ae2.AE2PatternIntrospection;
import cn.dancingsnow.neoecoae.recipe.CoolingRecipe;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;
import org.jetbrains.annotations.Nullable;

final class LargeWorkstationCoolantLookup {
    private Level recipeLevel;
    private long generation = Long.MIN_VALUE;
    private final Map<Fluid, Candidate> simple = new IdentityHashMap<>();
    private final List<Candidate> custom = new ArrayList<>();

    @Nullable
    Candidate find(@Nullable Level level, FluidStack input) {
        if (level == null || input.isEmpty()) {
            return null;
        }
        long currentGeneration = AE2PatternIntrospection.reloadGeneration();
        if (recipeLevel != level || generation != currentGeneration) {
            simple.clear();
            custom.clear();
            int order = 0;
            for (var holder : appeng.crafting.RecipeAccess.byType(level, NERecipeTypes.COOLING.get())) {
                var recipe = holder.value();
                var profile = LargeWorkstationOverclock.forCoolingTier(recipe.maxOverclock());
                if (profile == null) {
                    continue;
                }
                double rate = recipe.workstationCoolingRate();
                if (rate == 0) {
                    rate = LargeWorkstationThermal.coolingPerSecond(recipe.maxOverclock());
                }
                var candidate = new Candidate(
                        holder, order++,
                        profile.withParallelism(recipe.workstationParallelism()), rate
                );
                var ingredient = recipe.input().ingredient();
                if (ingredient.isSimple()) {
                    for (var fluid : ingredient.fluids()) {
                        simple.merge(fluid.value(), candidate, Candidate::better);
                    }
                } else {
                    custom.add(candidate);
                }
            }
            recipeLevel = level;
            generation = currentGeneration;
        }
        Candidate best = simple.get(input.getFluid());
        for (var candidate : custom) {
            if ((best == null || Candidate.better(best, candidate) == candidate)
                && candidate.holder.value().input().ingredient().test(input)) {
                best = candidate;
            }
        }
        return best;
    }

    record Candidate(
            RecipeHolder<CoolingRecipe> holder,
            int order,
            LargeWorkstationOverclock profile,
            double coolingRate
    ) {
        private static Candidate better(Candidate first, Candidate second) {
            int firstTier = first.profile.coolingTier();
            int secondTier = second.profile.coolingTier();
            return firstTier > secondTier || firstTier == secondTier && first.order <= second.order ? first : second;
        }
    }
}
