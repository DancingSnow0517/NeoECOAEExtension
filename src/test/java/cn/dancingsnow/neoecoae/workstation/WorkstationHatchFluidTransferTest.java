package cn.dancingsnow.neoecoae.workstation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEKeyType;
import appeng.api.stacks.GenericStack;
import appeng.helpers.externalstorage.GenericStackFluidHandler;
import appeng.helpers.externalstorage.GenericStackInv;
import cn.dancingsnow.neoecoae.block.entity.workstation.LargeWorkstationInputHatchBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.workstation.LargeWorkstationOutputHatchBlockEntity;
import cn.dancingsnow.neoecoae.content.core.CoreFluids;
import cn.dancingsnow.neoecoae.content.workstation.WorkstationContent;
import cn.dancingsnow.neoecoae.recipe.CoolingRecipe;
import cn.dancingsnow.neoecoae.util.AdjacentFluidHandlers;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.fluid.FluidStacksResourceHandler;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import net.neoforged.testframework.junit.EphemeralTestServerProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

@ExtendWith(EphemeralTestServerProvider.class)
final class WorkstationHatchFluidTransferTest {

    @Test
    void coolingRecipeLookupMatchesLoadedDatapackCoolants(MinecraftServer server) {
        var recipes = server.getRecipeManager();
        assertNotNull(CoolingRecipe.findForInput(recipes, FluidResource.of(Fluids.WATER)));
        assertNotNull(CoolingRecipe.findForInput(recipes, FluidResource.of(CoreFluids.CRYOTHEUM_SOLUTION.get())));
        assertNull(CoolingRecipe.findForInput(recipes, FluidResource.of(Fluids.LAVA)));
    }

    @Test
    void inputHatchPullsOnlyValidCoolantAndConservesOnPartialCapacity(MinecraftServer server) {
        var recipes = server.getRecipeManager();
        LargeWorkstationInputHatchBlockEntity hatch = new LargeWorkstationInputHatchBlockEntity(
            WorkstationContent.LARGE_INTEGRATED_WORKING_STATION_INPUT_HATCH_BE.get(),
            BlockPos.ZERO,
            WorkstationContent.LARGE_INTEGRATED_WORKING_STATION_INPUT_HATCH.get().defaultBlockState()
        );
        FluidResource lava = FluidResource.of(Fluids.LAVA);
        FluidResource water = FluidResource.of(Fluids.WATER);
        FluidResource cryotheum = FluidResource.of(CoreFluids.CRYOTHEUM_SOLUTION.get());

        // Multi-slot source: slot 0 holds non-coolant lava, slot 1 holds water, slot 2 holds cryotheum.
        FluidStacksResourceHandler source = new FluidStacksResourceHandler(3, 50_000);
        try (Transaction tx = Transaction.openRoot()) {
            assertEquals(5_000, source.insert(0, lava, 5_000, tx));
            assertEquals(12_000, source.insert(1, water, 12_000, tx));
            assertEquals(8_000, source.insert(2, cryotheum, 8_000, tx));
            tx.commit();
        }

        // Pre-fill hatch close to capacity with water so only 10,000 mB space remains.
        int prefill = LargeWorkstationInputHatchBlockEntity.CAPACITY - 10_000;
        try (Transaction tx = Transaction.openRoot()) {
            assertEquals(prefill, hatch.internalTank().insert(0, water, prefill, tx));
            tx.commit();
        }

        int moved = hatch.pullFrom(source, recipes);
        assertEquals(10_000, moved);
        assertEquals(LargeWorkstationInputHatchBlockEntity.CAPACITY, hatch.internalTank().getAmountAsLong(0));
        assertEquals(water, hatch.internalTank().getResource(0));
        // Exact conservation: lava untouched, 2,000 mB water left, cryotheum untouched.
        assertEquals(5_000L, source.getAmountAsLong(0));
        assertEquals(2_000L, source.getAmountAsLong(1));
        assertEquals(8_000L, source.getAmountAsLong(2));

        // Empty hatch skips non-coolant lava in slot 0 and pulls remaining water from slot 1.
        hatch.internalTank().set(0, FluidResource.EMPTY, 0);
        int movedEmpty = hatch.pullFrom(source, recipes);
        assertEquals(2_000, movedEmpty);
        assertEquals(water, hatch.internalTank().getResource(0));
        assertEquals(5_000L, source.getAmountAsLong(0));
        assertEquals(0L, source.getAmountAsLong(1));
        assertEquals(8_000L, source.getAmountAsLong(2));

        // While holding water, cryotheum in slot 2 is not mixed in.
        assertEquals(0, hatch.pullFrom(source, recipes));
        assertEquals(8_000L, source.getAmountAsLong(2));
    }

    @Test
    void outputHatchEjectsAndConservesOnPartialTarget(MinecraftServer server) {
        LargeWorkstationOutputHatchBlockEntity hatch = new LargeWorkstationOutputHatchBlockEntity(
            WorkstationContent.LARGE_INTEGRATED_WORKING_STATION_OUTPUT_HATCH_BE.get(),
            BlockPos.ZERO,
            WorkstationContent.LARGE_INTEGRATED_WORKING_STATION_OUTPUT_HATCH.get().defaultBlockState()
        );
        FluidResource water = FluidResource.of(Fluids.WATER);
        try (Transaction tx = Transaction.openRoot()) {
            assertEquals(15_000, hatch.internalTank().insert(0, water, 15_000, tx));
            tx.commit();
        }

        FluidStacksResourceHandler partialTarget = new FluidStacksResourceHandler(1, 6_000);
        int moved = hatch.ejectTo(partialTarget);
        assertEquals(6_000, moved);
        assertEquals(6_000L, partialTarget.getAmountAsLong(0));
        assertEquals(9_000L, hatch.internalTank().getAmountAsLong(0));

        FluidStacksResourceHandler largeTarget = new FluidStacksResourceHandler(1, 20_000);
        int movedRest = hatch.ejectTo(largeTarget);
        assertEquals(9_000, movedRest);
        assertEquals(9_000L, largeTarget.getAmountAsLong(0));
        assertEquals(0L, hatch.internalTank().getAmountAsLong(0));
    }

    @Test
    void hatchesTransferCleanlyWithAeGenericStackFluidHandler(MinecraftServer server) {
        var recipes = server.getRecipeManager();
        LargeWorkstationInputHatchBlockEntity inputHatch = new LargeWorkstationInputHatchBlockEntity(
            WorkstationContent.LARGE_INTEGRATED_WORKING_STATION_INPUT_HATCH_BE.get(),
            BlockPos.ZERO,
            WorkstationContent.LARGE_INTEGRATED_WORKING_STATION_INPUT_HATCH.get().defaultBlockState()
        );
        LargeWorkstationOutputHatchBlockEntity outputHatch = new LargeWorkstationOutputHatchBlockEntity(
            WorkstationContent.LARGE_INTEGRATED_WORKING_STATION_OUTPUT_HATCH_BE.get(),
            BlockPos.ZERO,
            WorkstationContent.LARGE_INTEGRATED_WORKING_STATION_OUTPUT_HATCH.get().defaultBlockState()
        );

        // Mirrors AE2 ME Interface's GenericStackInv + GenericStackFluidHandler backing.
        GenericStackInv aeInterfaceInv = new GenericStackInv(() -> {
        }, GenericStackInv.Mode.STORAGE, 9);
        aeInterfaceInv.setCapacity(AEKeyType.fluids(), 64_000L);
        AEFluidKey lavaKey = AEFluidKey.of(Fluids.LAVA);
        AEFluidKey waterKey = AEFluidKey.of(Fluids.WATER);
        aeInterfaceInv.setStack(0, new GenericStack(lavaKey, 2_000L));
        aeInterfaceInv.setStack(1, new GenericStack(waterKey, 4_000L));
        aeInterfaceInv.setStack(3, new GenericStack(waterKey, 3_000L));

        GenericStackFluidHandler interfaceFluidHandler = new GenericStackFluidHandler(aeInterfaceInv);

        // Input hatch pulls both water slots (7,000 mB total) from AE interface while leaving lava untouched.
        int pulled = inputHatch.pullFrom(interfaceFluidHandler, recipes);
        assertEquals(7_000, pulled);
        assertEquals(7_000L, inputHatch.internalTank().getAmountAsLong(0));
        assertEquals(FluidResource.of(Fluids.WATER), inputHatch.internalTank().getResource(0));
        assertEquals(2_000L, aeInterfaceInv.getAmount(0));
        assertEquals(0L, aeInterfaceInv.getAmount(1));
        assertEquals(0L, aeInterfaceInv.getAmount(3));

        // Output hatch auto-ejects fluid straight into AE interface storage.
        try (Transaction tx = Transaction.openRoot()) {
            assertEquals(3_500, outputHatch.internalTank().insert(0, FluidResource.of(Fluids.WATER), 3_500, tx));
            tx.commit();
        }
        int ejected = outputHatch.ejectTo(interfaceFluidHandler);
        assertEquals(3_500, ejected);
        assertEquals(0L, outputHatch.internalTank().getAmountAsLong(0));
        long storedWaterInInterface = 0L;
        for (int i = 0; i < aeInterfaceInv.size(); i++) {
            if (waterKey.equals(aeInterfaceInv.getKey(i))) {
                storedWaterInInterface += aeInterfaceInv.getAmount(i);
            }
        }
        assertEquals(3_500L, storedWaterInInterface);
    }

    @Test
    void adjacentFluidHandlersBitmaskTracksFacesCorrectly() {
        int mask = AdjacentFluidHandlers.mask(List.of(Direction.NORTH, Direction.EAST));
        int remaining = mask;
        Direction first = AdjacentFluidHandlers.firstFace(remaining);
        remaining &= remaining - 1;
        Direction second = AdjacentFluidHandlers.firstFace(remaining);
        remaining &= remaining - 1;
        assertEquals(0, remaining);
        assertTrue((first == Direction.NORTH && second == Direction.EAST)
            || (first == Direction.EAST && second == Direction.NORTH));
    }
}
