package cn.dancingsnow.neoecoae.recipe;

import lombok.Setter;
import lombok.experimental.Accessors;
import net.minecraft.advancements.Criterion;
import net.minecraft.core.Holder;
import net.minecraft.data.recipes.RecipeBuilder;
import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.crafting.SizedFluidIngredient;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;

@Accessors(fluent = true, chain = true)
public class CoolingRecipeBuilder implements RecipeBuilder {

    private SizedFluidIngredient input = null;
    @Setter
    private FluidStack output = FluidStack.EMPTY;
    @Setter
    private int coolant = 0;
    @Setter
    private int maxOverclock = 9;
    @Setter
    private double workstationCoolingRate;
    @Setter
    private int workstationParallelism;

    public CoolingRecipeBuilder input(SizedFluidIngredient ingredient) {
        this.input = ingredient;
        return this;
    }

    public CoolingRecipeBuilder input(TagKey<Fluid> tag, int amount) {
        return input(SizedFluidIngredient.of(tag, amount));
    }

    public CoolingRecipeBuilder input(FluidStack stack) {
        return input(SizedFluidIngredient.of(stack));
    }

    public CoolingRecipeBuilder input(Fluid fluid, int amount) {
        return input(new FluidStack(fluid, amount));
    }

    public CoolingRecipeBuilder output(Holder<Fluid> fluid, int amount) {
        return output(fluid.value(), amount);
    }

    public CoolingRecipeBuilder output(Fluid fluid, int amount) {
        return output(new FluidStack(fluid, amount));
    }

    @Override
    public CoolingRecipeBuilder unlockedBy(String name, Criterion<?> criterion) {
        return this;
    }

    @Override
    public CoolingRecipeBuilder group(@Nullable String groupName) {
        return this;
    }

    @Override
    public Item getResult() {
        return Items.AIR;
    }

    @Override
    public void save(RecipeOutput recipeOutput) {
        throw new IllegalArgumentException("id must not be null");
    }

    @Override
    public void save(RecipeOutput recipeOutput, ResourceLocation id) {
        Objects.requireNonNull(input, "input must not be null");
        if (coolant <= 0) {
            throw new IllegalStateException("coolant must be greater than 0");
        }
        if (maxOverclock < 0) {
            throw new IllegalStateException("maxOverclock must not be negative");
        }
        var recipe = new CoolingRecipe(
                input, output, coolant, maxOverclock,
                workstationCoolingRate, workstationParallelism
        );
        recipeOutput.accept(id, recipe, null);
    }
}
