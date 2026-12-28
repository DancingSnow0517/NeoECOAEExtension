package cn.dancingsnow.neoecoae.integration.kubejs.schema;

import dev.latvian.mods.kubejs.fluid.InputFluid;
import dev.latvian.mods.kubejs.fluid.OutputFluid;
import dev.latvian.mods.kubejs.recipe.RecipeKey;
import dev.latvian.mods.kubejs.recipe.component.NumberComponent;
import dev.latvian.mods.kubejs.recipe.schema.RecipeSchema;

public interface NecoCoolingSchema {
    RecipeKey<InputFluid> INPUT = NecoRecipeComponents.ID_COMPAT_INPUT_FLUID.key("input");
    RecipeKey<Integer> COOLANT = NumberComponent.intRange(1, Integer.MAX_VALUE).key("coolant");
    RecipeKey<OutputFluid> OUTPUT = NecoRecipeComponents.ID_COMPAT_OUTPUT_FLUID.key("output").defaultOptional();
    RecipeKey<Integer> MAX_OVERCLOCK = NumberComponent.intRange(0, Integer.MAX_VALUE).key("max_overclock").optional(0).preferred("maxOverclock");

    RecipeKey<Double> WORKSTATION_COOLING_RATE = NumberComponent.doubleRange(0, Float.MAX_VALUE)
            .key("workstation_cooling_rate").optional(0.0).preferred("workstationCoolingRate");
    RecipeKey<Integer> WORKSTATION_PARALLELISM = NumberComponent.intRange(0, Integer.MAX_VALUE)
            .key("workstation_parallelism").optional(0).preferred("workstationParallelism");

    RecipeSchema SCHEMA = new RecipeSchema(
            INPUT, COOLANT, OUTPUT, MAX_OVERCLOCK, WORKSTATION_COOLING_RATE, WORKSTATION_PARALLELISM
    ).constructor(INPUT, COOLANT, OUTPUT, MAX_OVERCLOCK, WORKSTATION_COOLING_RATE, WORKSTATION_PARALLELISM)
            .constructor(INPUT, COOLANT, OUTPUT, MAX_OVERCLOCK)
            .constructor(INPUT, COOLANT, OUTPUT)
            .constructor(INPUT, COOLANT);
}