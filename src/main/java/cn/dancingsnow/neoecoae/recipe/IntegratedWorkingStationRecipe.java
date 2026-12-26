package cn.dancingsnow.neoecoae.recipe;

import cn.dancingsnow.neoecoae.content.NERecipes;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.BiPredicate;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.PlacementInfo;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeBookCategories;
import net.minecraft.world.item.crafting.RecipeBookCategory;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.common.crafting.SizedIngredient;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidStackTemplate;
import net.neoforged.neoforge.fluids.crafting.FluidIngredient;
import net.neoforged.neoforge.fluids.crafting.SizedFluidIngredient;
import org.jspecify.annotations.Nullable;

/**
 * Processing recipe for the standalone Integrated Working Station (up to 9 item inputs + optional fluid).
 * Uses immutable {@link ItemStackTemplate} and {@link FluidStackTemplate} outputs.
 */
public record IntegratedWorkingStationRecipe(
    List<SizedIngredient> inputItems,
    Optional<SizedFluidIngredient> inputFluid,
    Optional<ItemStackTemplate> itemOutput,
    Optional<FluidStackTemplate> fluidOutput,
    int energy,
    int processingTicks
) implements Recipe<IntegratedWorkingStationRecipe.Input> {

    public static final int MAX_ITEM_INPUTS = 9;
    public static final int DEFAULT_ENERGY = 10_000;
    public static final int DEFAULT_PROCESSING_TICKS = 100;

    public static final MapCodec<IntegratedWorkingStationRecipe> CODEC = createCodec(MAX_ITEM_INPUTS);
    public static final StreamCodec<RegistryFriendlyByteBuf, IntegratedWorkingStationRecipe> STREAM_CODEC =
        createStreamCodec(MAX_ITEM_INPUTS);

    public IntegratedWorkingStationRecipe {
        inputItems = List.copyOf(inputItems);
        if (energy < 0) {
            throw new IllegalArgumentException("energy must be non-negative: " + energy);
        }
        if (processingTicks <= 0) {
            throw new IllegalArgumentException("processingTicks must be positive: " + processingTicks);
        }
        if (itemOutput.isEmpty() && fluidOutput.isEmpty()) {
            throw new IllegalArgumentException("Workstation recipe must produce an item or fluid output");
        }
    }

    static MapCodec<IntegratedWorkingStationRecipe> createCodec(int maxInputs) {
        return RecordCodecBuilder.mapCodec(instance -> instance.group(
            SizedIngredient.NESTED_CODEC.listOf(0, maxInputs)
                .optionalFieldOf("input_items", List.of())
                .forGetter(IntegratedWorkingStationRecipe::inputItems),
            SizedFluidIngredient.CODEC
                .optionalFieldOf("input_fluid")
                .forGetter(IntegratedWorkingStationRecipe::inputFluid),
            ItemStackTemplate.CODEC
                .optionalFieldOf("item_output")
                .forGetter(IntegratedWorkingStationRecipe::itemOutput),
            FluidStackTemplate.CODEC
                .optionalFieldOf("fluid_output")
                .forGetter(IntegratedWorkingStationRecipe::fluidOutput),
            Codec.intRange(0, Integer.MAX_VALUE)
                .fieldOf("energy")
                .forGetter(IntegratedWorkingStationRecipe::energy),
            Codec.intRange(1, Integer.MAX_VALUE)
                .optionalFieldOf("processing_ticks", DEFAULT_PROCESSING_TICKS)
                .forGetter(IntegratedWorkingStationRecipe::processingTicks)
        ).apply(instance, IntegratedWorkingStationRecipe::new));
    }

    static StreamCodec<RegistryFriendlyByteBuf, IntegratedWorkingStationRecipe> createStreamCodec(int maxInputs) {
        return StreamCodec.composite(
            SizedIngredient.STREAM_CODEC.apply(ByteBufCodecs.list(maxInputs)),
            IntegratedWorkingStationRecipe::inputItems,
            ByteBufCodecs.optional(SizedFluidIngredient.STREAM_CODEC),
            IntegratedWorkingStationRecipe::inputFluid,
            ByteBufCodecs.optional(ItemStackTemplate.STREAM_CODEC),
            IntegratedWorkingStationRecipe::itemOutput,
            ByteBufCodecs.optional(FluidStackTemplate.STREAM_CODEC),
            IntegratedWorkingStationRecipe::fluidOutput,
            ByteBufCodecs.VAR_INT,
            IntegratedWorkingStationRecipe::energy,
            ByteBufCodecs.VAR_INT,
            IntegratedWorkingStationRecipe::processingTicks,
            IntegratedWorkingStationRecipe::new
        );
    }

    public static Builder builder() {
        return new Builder();
    }

    @Override
    public boolean matches(Input recipeInput, Level level) {
        List<ItemStack> provided = recipeInput.inputs();
        int[] counts = new int[provided.size()];
        for (int i = 0; i < provided.size(); i++) {
            ItemStack stack = provided.get(i);
            counts[i] = stack.isEmpty() ? 0 : stack.getCount();
        }
        if (!matchesSlotQuantities(counts, (req, slot) -> req.ingredient().test(provided.get(slot)))) {
            return false;
        }
        if (inputFluid.isEmpty()) {
            return true;
        }
        FluidStack providedFluid = recipeInput.fluid();
        if (providedFluid.isEmpty()) {
            return false;
        }
        SizedFluidIngredient fluidReq = inputFluid.get();
        return fluidReq.test(providedFluid) && providedFluid.getAmount() >= fluidReq.amount();
    }

    /**
     * Pure non-reusing slot-consumption matcher usable both at runtime and in headless unit tests.
     */
    public boolean matchesSlotQuantities(int[] slotCounts, BiPredicate<SizedIngredient, Integer> slotMatcher) {
        int[] remaining = slotCounts.clone();
        for (SizedIngredient requirement : inputItems) {
            int needed = requirement.count();
            if (needed <= 0) {
                continue;
            }
            for (int i = 0; i < remaining.length && needed > 0; i++) {
                if (remaining[i] <= 0) {
                    continue;
                }
                if (slotMatcher.test(requirement, i)) {
                    int take = Math.min(remaining[i], needed);
                    remaining[i] -= take;
                    needed -= take;
                }
            }
            if (needed > 0) {
                return false;
            }
        }
        return true;
    }

    @Override
    public ItemStack assemble(Input recipeInput) {
        return createItemOutput();
    }

    public ItemStack createItemOutput() {
        return itemOutput.map(ItemStackTemplate::create).orElse(ItemStack.EMPTY);
    }

    public FluidStack createFluidOutput() {
        return fluidOutput.map(FluidStackTemplate::create).orElse(FluidStack.EMPTY);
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
        return NERecipes.INTEGRATED_WORKING_STATION.serializer().get();
    }

    @Override
    public RecipeType<? extends Recipe<Input>> getType() {
        return NERecipes.INTEGRATED_WORKING_STATION.type().get();
    }

    @Override
    public PlacementInfo placementInfo() {
        return PlacementInfo.NOT_PLACEABLE;
    }

    @Override
    public RecipeBookCategory recipeBookCategory() {
        return RecipeBookCategories.CRAFTING_MISC;
    }

    public boolean hasItemOutput() {
        return itemOutput.isPresent();
    }

    public boolean hasFluidOutput() {
        return fluidOutput.isPresent();
    }

    public record Input(List<ItemStack> inputs, FluidStack fluid) implements RecipeInput {
        @Override
        public ItemStack getItem(int index) {
            return inputs.get(index);
        }

        @Override
        public int size() {
            return inputs.size();
        }

        @Override
        public boolean isEmpty() {
            for (ItemStack stack : inputs) {
                if (!stack.isEmpty()) {
                    return false;
                }
            }
            return fluid.isEmpty();
        }
    }

    public static final class Builder {
        private final List<SizedIngredient> inputItems = new ArrayList<>();
        private @Nullable SizedFluidIngredient inputFluid;
        private @Nullable ItemStackTemplate itemOutput;
        private @Nullable FluidStackTemplate fluidOutput;
        private int energy = DEFAULT_ENERGY;
        private int processingTicks = DEFAULT_PROCESSING_TICKS;

        public Builder require(ItemLike item) {
            return require(item, 1);
        }

        public Builder require(ItemLike item, int count) {
            this.inputItems.add(SizedIngredient.of(item, count));
            return this;
        }

        public Builder require(HolderGetter<Item> items, TagKey<Item> tag, int count) {
            this.inputItems.add(new SizedIngredient(Ingredient.of(items.getOrThrow(tag)), count));
            return this;
        }

        public Builder requireFluid(Fluid fluid, int amount) {
            this.inputFluid = SizedFluidIngredient.of(fluid, amount);
            return this;
        }

        public Builder requireFluid(HolderSet<Fluid> fluids, int amount) {
            this.inputFluid = new SizedFluidIngredient(FluidIngredient.of(fluids), amount);
            return this;
        }

        public Builder itemOutput(ItemLike item) {
            return itemOutput(item, 1);
        }

        public Builder itemOutput(ItemLike item, int count) {
            this.itemOutput = new ItemStackTemplate(item.asItem(), count);
            return this;
        }

        public Builder fluidOutput(Fluid fluid, int amount) {
            this.fluidOutput = new FluidStackTemplate(fluid, amount);
            return this;
        }

        public Builder energy(int energy) {
            this.energy = energy;
            return this;
        }

        public Builder processingTicks(int ticks) {
            this.processingTicks = ticks;
            return this;
        }

        public IntegratedWorkingStationRecipe build() {
            if (inputItems.size() > MAX_ITEM_INPUTS) {
                throw new IllegalStateException("Standalone workstation supports at most " + MAX_ITEM_INPUTS + " item inputs");
            }
            return new IntegratedWorkingStationRecipe(
                inputItems,
                Optional.ofNullable(inputFluid),
                Optional.ofNullable(itemOutput),
                Optional.ofNullable(fluidOutput),
                energy,
                processingTicks
            );
        }

        public LargeIntegratedWorkingStationRecipe buildLarge() {
            if (inputItems.size() > LargeIntegratedWorkingStationRecipe.MAX_ITEM_INPUTS) {
                throw new IllegalStateException(
                    "Large workstation supports at most " + LargeIntegratedWorkingStationRecipe.MAX_ITEM_INPUTS + " item inputs"
                );
            }
            return new LargeIntegratedWorkingStationRecipe(new IntegratedWorkingStationRecipe(
                inputItems,
                Optional.ofNullable(inputFluid),
                Optional.ofNullable(itemOutput),
                Optional.ofNullable(fluidOutput),
                energy,
                processingTicks
            ));
        }

        public void save(RecipeOutput recipeOutput, Identifier id) {
            recipeOutput.accept(ResourceKey.create(Registries.RECIPE, id), build(), null);
        }

        public void saveLarge(RecipeOutput recipeOutput, Identifier id) {
            recipeOutput.accept(ResourceKey.create(Registries.RECIPE, id), buildLarge(), null);
        }
    }
}
