package cn.dancingsnow.neoecoae.integration.mekanism;

import appeng.api.crafting.IPatternDetails;
import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import cn.dancingsnow.neoecoae.api.crafting.EcoCraftingCapabilities;
import cn.dancingsnow.neoecoae.api.crafting.EcoMachineProgress;
import cn.dancingsnow.neoecoae.api.crafting.EcoProgressLane;
import cn.dancingsnow.neoecoae.api.crafting.IEcoCraftingProgressProvider;
import cn.dancingsnow.neoecoae.integration.common.EcoChemicalKeyBridge;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import mekanism.api.chemical.ChemicalResource;
import mekanism.api.chemical.ChemicalStackTemplate;
import mekanism.api.recipes.ElectrolysisRecipe;
import mekanism.api.recipes.ItemStackToFluidOptionalItemRecipe;
import mekanism.api.recipes.MekanismRecipe;
import mekanism.api.recipes.PressurizedReactionRecipe;
import mekanism.api.recipes.RotaryRecipe;
import mekanism.api.recipes.SawmillRecipe;
import mekanism.api.recipes.SingleInputRecipe;
import mekanism.api.recipes.TwoInputMekRecipe;
import mekanism.api.recipes.cache.CachedRecipe.OperationTracker.RecipeError;
import mekanism.api.resource.IResourceContainer;
import mekanism.common.content.blocktype.FactoryType;
import mekanism.common.recipe.lookup.IRecipeLookupHandler;
import mekanism.common.recipe.lookup.IRecipeLookupHandler.RecipeContainers;
import mekanism.common.registries.MekanismTileEntityTypes;
import mekanism.common.tier.FactoryTier;
import mekanism.common.tile.factory.TileEntityFactory;
import mekanism.common.tile.prefab.TileEntityExponentialMachine;
import mekanism.common.tile.prefab.TileEntityProgressMachine;
import mekanism.common.tile.prefab.TileEntityRecipeMachine;
import net.minecraft.network.chat.Component;
import net.minecraft.util.context.ContextMap;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.display.SlotDisplayContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.fluids.FluidStackTemplate;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.item.ItemResource;
import org.jspecify.annotations.Nullable;

/**
 * Zero-mixin {@link EcoCraftingCapabilities#CRAFTING_PROGRESS} adapters for all Mekanism progress
 * machines, 4-tier &times; 9-type factories, and 1-tick exponential throughput machines.
 */
final class MekanismCraftingProgress {
    private MekanismCraftingProgress() {
    }

    static void onRegisterCapabilities(RegisterCapabilitiesEvent event) {
        // 1. Single-lane progress machines (TileEntityProgressMachine)
        registerProgressMachine(event, MekanismTileEntityTypes.ENRICHMENT_CHAMBER.get());
        registerProgressMachine(event, MekanismTileEntityTypes.CRUSHER.get());
        registerProgressMachine(event, MekanismTileEntityTypes.ENERGIZED_SMELTER.get());
        registerProgressMachine(event, MekanismTileEntityTypes.COMBINER.get());
        registerProgressMachine(event, MekanismTileEntityTypes.PURIFICATION_CHAMBER.get());
        registerProgressMachine(event, MekanismTileEntityTypes.CHEMICAL_INJECTION_CHAMBER.get());
        registerProgressMachine(event, MekanismTileEntityTypes.OSMIUM_COMPRESSOR.get());
        registerProgressMachine(event, MekanismTileEntityTypes.PRECISION_SAWMILL.get());
        registerProgressMachine(event, MekanismTileEntityTypes.METALLURGIC_INFUSER.get());
        registerProgressMachine(event, MekanismTileEntityTypes.CHEMICAL_CRYSTALLIZER.get());
        registerProgressMachine(event, MekanismTileEntityTypes.CHEMICAL_DISSOLUTION_CHAMBER.get());
        registerProgressMachine(event, MekanismTileEntityTypes.CHEMICAL_OXIDIZER.get());
        registerProgressMachine(event, MekanismTileEntityTypes.PRESSURIZED_REACTION_CHAMBER.get());
        registerProgressMachine(event, MekanismTileEntityTypes.ANTIPROTONIC_NUCLEOSYNTHESIZER.get());
        registerProgressMachine(event, MekanismTileEntityTypes.PAINTING_MACHINE.get());
        registerProgressMachine(event, MekanismTileEntityTypes.PIGMENT_EXTRACTOR.get());
        registerProgressMachine(event, MekanismTileEntityTypes.NUTRITIONAL_LIQUIFIER.get());

        // 2. All 4 tiers x 9 factory types (TileEntityFactory)
        for (FactoryTier tier : FactoryTier.values()) {
            for (FactoryType type : FactoryType.values()) {
                registerFactory(event, MekanismTileEntityTypes.getFactoryTile(tier, type).get());
            }
        }

        // 3. 1-tick exponential / continuous throughput machines
        registerInstantMachine(event, MekanismTileEntityTypes.CHEMICAL_INFUSER.get());
        registerInstantMachine(event, MekanismTileEntityTypes.CHEMICAL_WASHER.get());
        registerInstantMachine(event, MekanismTileEntityTypes.ELECTROLYTIC_SEPARATOR.get());
        registerInstantMachine(event, MekanismTileEntityTypes.ISOTOPIC_CENTRIFUGE.get());
        registerInstantMachine(event, MekanismTileEntityTypes.PIGMENT_MIXER.get());
        registerInstantMachine(event, MekanismTileEntityTypes.ROTARY_CONDENSENTRATOR.get());
        registerInstantMachine(event, MekanismTileEntityTypes.SOLAR_NEUTRON_ACTIVATOR.get());
    }

    private static <T extends TileEntityProgressMachine<?>> void registerProgressMachine(
        RegisterCapabilitiesEvent event,
        BlockEntityType<T> type
    ) {
        event.registerBlockEntity(
            EcoCraftingCapabilities.CRAFTING_PROGRESS,
            type,
            (tile, side) -> new IEcoCraftingProgressProvider() {
                @Override
                public @Nullable EcoMachineProgress queryPatternProgress(IPatternDetails pattern) {
                    return probeProgressMachine(tile, pattern);
                }

                @Override
                public Component craftingMachineName() {
                    return tile.getBlockState().getBlock().getName();
                }
            }
        );
    }

    private static <T extends TileEntityFactory<?>> void registerFactory(
        RegisterCapabilitiesEvent event,
        BlockEntityType<T> type
    ) {
        event.registerBlockEntity(
            EcoCraftingCapabilities.CRAFTING_PROGRESS,
            type,
            (tile, side) -> new IEcoCraftingProgressProvider() {
                @Override
                public @Nullable EcoMachineProgress queryPatternProgress(IPatternDetails pattern) {
                    return probeFactory(tile, pattern);
                }

                @Override
                public int laneCapacity() {
                    return Math.max(1, tile.tier.processes);
                }

                @Override
                public Component craftingMachineName() {
                    return tile.getBlockState().getBlock().getName();
                }
            }
        );
    }

    private static <T extends TileEntityRecipeMachine<?, ?>> void registerInstantMachine(
        RegisterCapabilitiesEvent event,
        BlockEntityType<T> type
    ) {
        event.registerBlockEntity(
            EcoCraftingCapabilities.CRAFTING_PROGRESS,
            type,
            (tile, side) -> new IEcoCraftingProgressProvider() {
                @Override
                public @Nullable EcoMachineProgress queryPatternProgress(IPatternDetails pattern) {
                    return probeInstantMachine(tile, pattern);
                }

                @Override
                public Component craftingMachineName() {
                    return tile.getBlockState().getBlock().getName();
                }
            }
        );
    }

    private static @Nullable EcoMachineProgress probeProgressMachine(
        TileEntityProgressMachine<?> tile,
        IPatternDetails pattern
    ) {
        EcoProgressLane lane = probeSingleSlot(
            tile,
            tile.getLevel(),
            0,
            null,
            pattern,
            tile.getRecipeProgress(),
            tile.getTicksRequired(),
            tile.getOperationsPerTick(),
            err -> tile.getWarningCheck(err).getAsBoolean(),
            tile.getActive()
        );
        return lane != null ? EcoMachineProgress.single(lane) : null;
    }

    private static @Nullable EcoMachineProgress probeFactory(
        TileEntityFactory<?> factory,
        IPatternDetails pattern
    ) {
        int processes = Math.max(1, factory.tier.processes);
        int ticksRequired = factory.getTicksRequired();
        int opsPerTick = factory.getOperationsPerTick();
        Level level = factory.getLevel();
        boolean factoryActive = factory.getActive();
        List<EcoProgressLane> lanes = new ArrayList<>();

        for (int i = 0; i < processes; i++) {
            final int slotIdx = i;
            EcoProgressLane lane = probeSingleSlot(
                factory,
                level,
                slotIdx,
                Component.literal("#" + (slotIdx + 1)),
                pattern,
                factory.getProgress(slotIdx),
                ticksRequired,
                opsPerTick,
                err -> factory.getWarningCheck(err, slotIdx).getAsBoolean(),
                factoryActive
            );
            if (lane != null) {
                lanes.add(lane);
            }
        }
        if (lanes.isEmpty()) {
            return null;
        }
        return EcoMachineProgress.multi(processes, 0L, lanes, null);
    }

    private static @Nullable EcoMachineProgress probeInstantMachine(
        TileEntityRecipeMachine<?, ?> tile,
        IPatternDetails pattern
    ) {
        GenericStack primary = pattern.getPrimaryOutput();
        if (primary == null) {
            return null;
        }
        Level level = tile.getLevel();
        RecipeContainers containers = tile.getRecipeContainers(0);
        RecipeHolder<? extends MekanismRecipe<?, ?, ?>> holder = tile.getRecipe(0);
        long parallelCap = tile instanceof TileEntityExponentialMachine<?, ?> exp
            ? Math.max(1L, exp.getBaselineMaxOperations())
            : 1L;
        Predicate<RecipeError> hasError = err -> tile.getWarningCheck(err).getAsBoolean();

        if (holder != null && level != null && matchesRecipeOutput(holder.value(), primary.what(), level)) {
            long availCrafts = estimateAvailableCrafts(pattern, containers.inputs());
            long activeBatch = availCrafts > 0L ? Math.min(parallelCap, availCrafts) : 1L;
            long queuedBehind = availCrafts > 0L ? Math.max(0L, availCrafts - activeBatch) : -1L;

            EcoProgressLane errorLane = checkWarningLane(null, -1.0F, activeBatch, queuedBehind, hasError);
            if (errorLane != null) {
                return EcoMachineProgress.single(errorLane);
            }
            int remTicks = availCrafts > 0L
                ? (int) Math.min(Integer.MAX_VALUE, Math.max(1L, Math.ceilDiv(availCrafts, parallelCap)))
                : 1;
            return EcoMachineProgress.single(EcoProgressLane.running(
                null,
                -1.0F,
                activeBatch,
                parallelCap,
                queuedBehind,
                remTicks,
                1.0F,
                null
            ));
        }

        if (containersContainKey(containers.outputs(), primary.what())) {
            return EcoMachineProgress.single(EcoProgressLane.waitingOutput(
                null,
                1L,
                -1L,
                Component.translatable("gui.neoecoae.craft_status.dispatch.waiting_output")
            ));
        }
        if (containersContainAnyPatternInput(containers.inputs(), pattern)) {
            EcoProgressLane errorLane = checkWarningLane(null, -1.0F, 1L, -1L, hasError);
            return EcoMachineProgress.single(errorLane != null
                ? errorLane
                : EcoProgressLane.stalled(
                    null,
                    -1.0F,
                    1L,
                    -1L,
                    Component.translatable("gui.neoecoae.craft_status.dispatch.stalled_no_recipe")
                ));
        }
        return null;
    }

    private static @Nullable EcoProgressLane probeSingleSlot(
        IRecipeLookupHandler<?> handler,
        @Nullable Level level,
        int cacheIndex,
        @Nullable Component label,
        IPatternDetails pattern,
        int operatingTicks,
        int ticksRequired,
        int operationsPerTick,
        Predicate<RecipeError> hasError,
        boolean machineActive
    ) {
        GenericStack primary = pattern.getPrimaryOutput();
        if (primary == null) {
            return null;
        }
        RecipeContainers containers = handler.getRecipeContainers(cacheIndex);
        RecipeHolder<? extends MekanismRecipe<?, ?, ?>> holder = handler.getRecipe(cacheIndex);
        long parallelCap = Math.max(1L, operationsPerTick);
        int reqTicks = Math.max(1, ticksRequired);

        if (holder != null && level != null && matchesRecipeOutput(holder.value(), primary.what(), level)) {
            long availCrafts = estimateAvailableCrafts(pattern, containers.inputs());
            long activeBatch = availCrafts > 0L ? Math.min(parallelCap, availCrafts) : 1L;
            long queuedBehind = availCrafts > 0L ? Math.max(0L, availCrafts - activeBatch) : -1L;

            float progress = reqTicks <= 1
                ? -1.0F
                : Math.clamp(operatingTicks / (float) reqTicks, 0.0F, 1.0F);
            EcoProgressLane errorLane = checkWarningLane(label, progress, activeBatch, queuedBehind, hasError);
            if (errorLane != null) {
                return errorLane;
            }
            if (!machineActive && operatingTicks == 0 && hasError.test(RecipeError.NOT_ENOUGH_ENERGY)) {
                return EcoProgressLane.stalled(
                    label,
                    progress,
                    activeBatch,
                    queuedBehind,
                    Component.translatable("gui.neoecoae.craft_status.dispatch.stalled_no_power")
                );
            }
            int remTicks = Math.max(0, reqTicks - Math.clamp(operatingTicks, 0, reqTicks));
            Component detail = hasError.test(RecipeError.NOT_ENOUGH_ENERGY_REDUCED_RATE)
                ? Component.translatable("gui.neoecoae.craft_status.dispatch.reduced_power")
                : null;
            return EcoProgressLane.running(
                label,
                progress,
                activeBatch,
                parallelCap,
                queuedBehind,
                remTicks,
                (float) reqTicks,
                detail
            );
        }

        if (containersContainKey(containers.outputs(), primary.what())) {
            return EcoProgressLane.waitingOutput(
                label,
                1L,
                -1L,
                Component.translatable("gui.neoecoae.craft_status.dispatch.waiting_output")
            );
        }
        if (containersContainAnyPatternInput(containers.inputs(), pattern)) {
            EcoProgressLane errorLane = checkWarningLane(label, -1.0F, 1L, -1L, hasError);
            if (errorLane != null) {
                return errorLane;
            }
            return EcoProgressLane.stalled(
                label,
                -1.0F,
                1L,
                -1L,
                Component.translatable("gui.neoecoae.craft_status.dispatch.stalled_no_recipe")
            );
        }
        return null;
    }

    private static @Nullable EcoProgressLane checkWarningLane(
        @Nullable Component label,
        float progress,
        long activeBatch,
        long queuedBehind,
        Predicate<RecipeError> hasError
    ) {
        if (hasError.test(RecipeError.NOT_ENOUGH_OUTPUT_SPACE)) {
            return EcoProgressLane.waitingOutput(
                label,
                activeBatch,
                queuedBehind,
                Component.translatable("gui.neoecoae.craft_status.dispatch.waiting_output")
            );
        }
        if (hasError.test(RecipeError.INPUT_DOESNT_PRODUCE_OUTPUT)) {
            return EcoProgressLane.stalled(
                label,
                progress,
                activeBatch,
                queuedBehind,
                Component.translatable("gui.neoecoae.craft_status.dispatch.stalled_output_conflict")
            );
        }
        if (hasError.test(RecipeError.NOT_ENOUGH_ENERGY)) {
            return EcoProgressLane.stalled(
                label,
                progress,
                activeBatch,
                queuedBehind,
                Component.translatable("gui.neoecoae.craft_status.dispatch.stalled_no_power")
            );
        }
        if (hasError.test(RecipeError.NOT_ENOUGH_SECONDARY_INPUT)
            || hasError.test(RecipeError.NOT_ENOUGH_LEFT_INPUT)
            || hasError.test(RecipeError.NOT_ENOUGH_RIGHT_INPUT)
            || hasError.test(RecipeError.NOT_ENOUGH_INPUT)) {
            return EcoProgressLane.stalled(
                label,
                progress,
                activeBatch,
                queuedBehind,
                Component.translatable("gui.neoecoae.craft_status.dispatch.stalled_missing_input")
            );
        }
        return null;
    }

    private static boolean matchesRecipeOutput(MekanismRecipe<?, ?, ?> recipe, AEKey expected, Level level) {
        ContextMap ctx = SlotDisplayContext.fromLevel(level);
        if (recipe instanceof PressurizedReactionRecipe prc) {
            for (PressurizedReactionRecipe.PressurizedReactionRecipeOutput out : prc.getOutputDefinition(ctx)) {
                if (matchesOutputObject(out.item(), expected) || matchesOutputObject(out.chemical(), expected)) {
                    return true;
                }
            }
            return false;
        }
        if (recipe instanceof ElectrolysisRecipe elec) {
            for (ElectrolysisRecipe.ElectrolysisRecipeOutput out : elec.getOutputDefinition(ctx)) {
                if (matchesOutputObject(out.left(), expected) || matchesOutputObject(out.right(), expected)) {
                    return true;
                }
            }
            return false;
        }
        if (recipe instanceof RotaryRecipe rotary) {
            for (ChemicalStackTemplate chem : rotary.getChemicalOutputDefinition(ctx)) {
                if (matchesOutputObject(chem, expected)) {
                    return true;
                }
            }
            for (FluidStackTemplate fluid : rotary.getFluidOutputDefinition(ctx)) {
                if (matchesOutputObject(fluid, expected)) {
                    return true;
                }
            }
            return false;
        }
        if (recipe instanceof SawmillRecipe sawmill) {
            for (SawmillRecipe.ChanceOutput out : sawmill.getOutputDefinition(ctx)) {
                if (matchesOutputObject(out.getMainOutput(), expected)
                    || matchesOutputObject(out.getMaxSecondaryOutput(), expected)) {
                    return true;
                }
            }
            return false;
        }
        if (recipe instanceof SingleInputRecipe<?, ?, ?, ?, ?, ?, ?> single) {
            for (Object out : single.getOutputDefinition(ctx)) {
                if (matchesOutputObject(out, expected)) {
                    return true;
                }
            }
            return false;
        }
        if (recipe instanceof TwoInputMekRecipe<?, ?, ?, ?, ?, ?, ?, ?, ?, ?> two) {
            for (Object out : two.getOutputDefinition(ctx)) {
                if (matchesOutputObject(out, expected)) {
                    return true;
                }
            }
            return false;
        }
        return false;
    }

    private static boolean matchesOutputObject(@Nullable Object out, AEKey expected) {
        if (out == null) {
            return false;
        }
        if (out instanceof ItemStackTemplate itemTemplate) {
            return expected instanceof AEItemKey itemKey && itemKey.matches(itemTemplate.create());
        }
        if (out instanceof FluidStackTemplate fluidTemplate) {
            return expected instanceof AEFluidKey fluidKey && fluidKey.matches(fluidTemplate.create());
        }
        if (out instanceof ChemicalStackTemplate chemTemplate) {
            return EcoChemicalKeyBridge.matches(expected, ChemicalResource.of(chemTemplate));
        }
        if (out instanceof ItemStackToFluidOptionalItemRecipe.FluidOptionalItemOutput fluidOpt) {
            return matchesOutputObject(fluidOpt.fluid(), expected)
                || matchesOutputObject(fluidOpt.optionalItem(), expected);
        }
        return false;
    }

    private static boolean containersContainKey(List<? extends IResourceContainer<?>> containers, AEKey key) {
        for (IResourceContainer<?> container : containers) {
            if (container.isEmpty()) {
                continue;
            }
            if (resourceMatchesKey(container.asStack().resource(), key)) {
                return true;
            }
        }
        return false;
    }

    private static boolean containersContainAnyPatternInput(
        List<? extends IResourceContainer<?>> containers,
        IPatternDetails pattern
    ) {
        for (IResourceContainer<?> container : containers) {
            if (container.isEmpty()) {
                continue;
            }
            Object resource = container.asStack().resource();
            for (IPatternDetails.IInput input : pattern.getInputs()) {
                for (GenericStack possible : input.getPossibleInputs()) {
                    if (resourceMatchesKey(resource, possible.what())) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static long estimateAvailableCrafts(
        IPatternDetails pattern,
        List<? extends IResourceContainer<?>> inputContainers
    ) {
        long minCrafts = Long.MAX_VALUE;
        boolean matchedAnyInput = false;
        for (IPatternDetails.IInput input : pattern.getInputs()) {
            long mult = Math.max(1L, input.getMultiplier());
            long bestForInput = 0L;
            boolean inputFoundInContainer = false;
            for (GenericStack possible : input.getPossibleInputs()) {
                long unitNeeded = mult * Math.max(1L, possible.amount());
                long foundAmount = 0L;
                for (IResourceContainer<?> container : inputContainers) {
                    if (container.isEmpty()) {
                        continue;
                    }
                    var stack = container.asStack();
                    if (resourceMatchesKey(stack.resource(), possible.what())) {
                        foundAmount += stack.amount();
                        inputFoundInContainer = true;
                    }
                }
                if (foundAmount > 0L) {
                    bestForInput += foundAmount / unitNeeded;
                }
            }
            if (inputFoundInContainer) {
                matchedAnyInput = true;
                if (bestForInput < minCrafts) {
                    minCrafts = bestForInput;
                }
            }
        }
        return matchedAnyInput && minCrafts != Long.MAX_VALUE ? minCrafts : 0L;
    }

    private static boolean resourceMatchesKey(Object resource, AEKey key) {
        if (resource instanceof ItemResource itemRes && !itemRes.isEmpty()) {
            return key instanceof AEItemKey itemKey && itemKey.matches(itemRes.toStack(1));
        }
        if (resource instanceof FluidResource fluidRes && !fluidRes.isEmpty()) {
            return key instanceof AEFluidKey fluidKey && fluidKey.matches(fluidRes.toStack(1));
        }
        if (resource instanceof ChemicalResource chemRes && !chemRes.isEmpty()) {
            return EcoChemicalKeyBridge.matches(key, chemRes);
        }
        return false;
    }
}
