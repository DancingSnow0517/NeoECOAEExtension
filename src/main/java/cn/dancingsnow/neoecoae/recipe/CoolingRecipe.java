package cn.dancingsnow.neoecoae.recipe;

import cn.dancingsnow.neoecoae.content.NERecipes;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.PlacementInfo;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeBookCategories;
import net.minecraft.world.item.crafting.RecipeBookCategory;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidStackTemplate;
import net.neoforged.neoforge.fluids.crafting.FluidIngredient;
import net.neoforged.neoforge.fluids.crafting.SizedFluidIngredient;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import org.jspecify.annotations.Nullable;

/**
 * Defines a coolant conversion recipe for ECO crafting systems and large workstations.
 */
public record CoolingRecipe(
    SizedFluidIngredient input,
    Optional<FluidStackTemplate> output,
    int coolant,
    int maxOverclock
) implements Recipe<CoolingRecipe.Input> {

    public static final MapCodec<CoolingRecipe> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
        SizedFluidIngredient.CODEC.fieldOf("input").forGetter(CoolingRecipe::input),
        FluidStackTemplate.CODEC.optionalFieldOf("output").forGetter(CoolingRecipe::output),
        Codec.intRange(1, Integer.MAX_VALUE).fieldOf("coolant").forGetter(CoolingRecipe::coolant),
        Codec.intRange(0, Integer.MAX_VALUE).optionalFieldOf("max_overclock", 0).forGetter(CoolingRecipe::maxOverclock)
    ).apply(instance, CoolingRecipe::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, CoolingRecipe> STREAM_CODEC = StreamCodec.composite(
        SizedFluidIngredient.STREAM_CODEC,
        CoolingRecipe::input,
        ByteBufCodecs.optional(FluidStackTemplate.STREAM_CODEC),
        CoolingRecipe::output,
        ByteBufCodecs.VAR_INT,
        CoolingRecipe::coolant,
        ByteBufCodecs.VAR_INT,
        CoolingRecipe::maxOverclock,
        CoolingRecipe::new
    );

    public CoolingRecipe {
        if (coolant <= 0) {
            throw new IllegalArgumentException("coolant must be positive: " + coolant);
        }
        if (maxOverclock < 0) {
            throw new IllegalArgumentException("maxOverclock must be non-negative: " + maxOverclock);
        }
    }

    public static Builder builder() {
        return new Builder();
    }

    @Override
    public boolean matches(Input recipeInput, Level level) {
        if (!input.test(recipeInput.input())) {
            return false;
        }
        return isOutputCompatible(recipeInput.output());
    }

    public boolean isOutputCompatible(FluidStack existingOutput) {
        return output.isEmpty() || existingOutput.isEmpty() || existingOutput.is(output.get().fluid());
    }

    public boolean isOutputFluidCompatible(@Nullable Fluid existingFluid) {
        return output.isEmpty() || existingFluid == null || output.get().fluid().value() == existingFluid;
    }

    public boolean matchesInputFluid(FluidResource resource) {
        return !resource.isEmpty() && input.ingredient().test(resource.toStack(1));
    }

    public static @Nullable CoolingRecipe findForInput(ServerLevel level, FluidResource resource) {
        return findForInput(level.recipeAccess(), resource);
    }

    public static @Nullable CoolingRecipe findForInput(RecipeManager recipes, FluidResource resource) {
        if (resource.isEmpty()) {
            return null;
        }
        for (RecipeHolder<CoolingRecipe> holder : recipes.recipeMap().byType(NERecipes.COOLING.type().get())) {
            CoolingRecipe recipe = holder.value();
            if (recipe.matchesInputFluid(resource)) {
                return recipe;
            }
        }
        return null;
    }

    @Override
    public ItemStack assemble(Input recipeInput) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean isSpecial() {
        return true;
    }

    @Override
    public boolean showNotification() {
        return false;
    }

    @Override
    public String group() {
        return "";
    }

    @Override
    public RecipeSerializer<? extends Recipe<Input>> getSerializer() {
        return NERecipes.COOLING.serializer().get();
    }

    @Override
    public RecipeType<? extends Recipe<Input>> getType() {
        return NERecipes.COOLING.type().get();
    }

    @Override
    public PlacementInfo placementInfo() {
        return PlacementInfo.NOT_PLACEABLE;
    }

    @Override
    public RecipeBookCategory recipeBookCategory() {
        return RecipeBookCategories.CRAFTING_MISC;
    }

    public int inputAmount() {
        return input.amount();
    }

    public int outputAmount() {
        return output.map(FluidStackTemplate::amount).orElse(0);
    }

    public FluidStack createOutput() {
        return output.map(FluidStackTemplate::create).orElse(FluidStack.EMPTY);
    }

    public record Input(FluidStack input, FluidStack output) implements RecipeInput {
        @Override
        public ItemStack getItem(int index) {
            return ItemStack.EMPTY;
        }

        @Override
        public int size() {
            return 1;
        }

        @Override
        public boolean isEmpty() {
            return input.isEmpty();
        }
    }

    public static final class Builder {
        private @Nullable SizedFluidIngredient input;
        private @Nullable FluidStackTemplate output;
        private int coolant = 1000;
        private int maxOverclock = 0;

        public Builder input(Fluid fluid, int amount) {
            this.input = SizedFluidIngredient.of(fluid, amount);
            return this;
        }

        public Builder input(HolderSet<Fluid> fluids, int amount) {
            this.input = new SizedFluidIngredient(FluidIngredient.of(fluids), amount);
            return this;
        }

        public Builder output(Fluid fluid, int amount) {
            this.output = new FluidStackTemplate(fluid, amount);
            return this;
        }

        public Builder coolant(int coolant) {
            this.coolant = coolant;
            return this;
        }

        public Builder maxOverclock(int maxOverclock) {
            this.maxOverclock = maxOverclock;
            return this;
        }

        public CoolingRecipe build() {
            if (input == null) {
                throw new IllegalStateException("CoolingRecipe requires an input fluid");
            }
            return new CoolingRecipe(input, Optional.ofNullable(output), coolant, maxOverclock);
        }

        public void save(RecipeOutput recipeOutput, Identifier id) {
            recipeOutput.accept(ResourceKey.create(Registries.RECIPE, id), build(), null);
        }
    }
}
