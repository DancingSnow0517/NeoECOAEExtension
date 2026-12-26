package cn.dancingsnow.neoecoae.recipe;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import cn.dancingsnow.neoecoae.content.NERecipes;
import cn.dancingsnow.neoecoae.content.core.CoreFluids;
import cn.dancingsnow.neoecoae.content.core.CoreItems;
import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import org.junit.jupiter.api.Test;

class WorkstationRecipeTest {
    @Test
    void recipeTypesAndSerializersAreRegistered() {
        assertNotNull(NERecipes.INTEGRATED_WORKING_STATION.type().get());
        assertNotNull(NERecipes.INTEGRATED_WORKING_STATION.serializer().get());
        assertNotNull(NERecipes.LARGE_INTEGRATED_WORKING_STATION.type().get());
        assertNotNull(NERecipes.LARGE_INTEGRATED_WORKING_STATION.serializer().get());
    }

    @Test
    void slotQuantityMatcherConsumesWithoutDoubleCounting() {
        IntegratedWorkingStationRecipe recipe = IntegratedWorkingStationRecipe.builder()
            .require(CoreItems.ENERGIZED_CRYSTAL_DUST, 4)
            .require(CoreItems.ENERGIZED_CRYSTAL_DUST, 4)
            .requireFluid(Fluids.WATER, 250)
            .itemOutput(CoreItems.ENERGIZED_CRYSTAL, 2)
            .energy(62_500)
            .processingTicks(80)
            .build();

        // Only 6 total across 2 matching slots -> must NOT double-count slot 0.
        assertFalse(recipe.matchesSlotQuantities(new int[]{4, 2}, (req, slot) -> true));

        // 8 total split across 2 matching slots -> satisfies both 4-count requirements.
        assertTrue(recipe.matchesSlotQuantities(new int[]{5, 3}, (req, slot) -> true));

        // Non-matching slot ignored cleanly.
        assertFalse(recipe.matchesSlotQuantities(new int[]{5, 10}, (req, slot) -> slot == 0));
    }

    @Test
    void codecRoundTripsSingleAndLargeWorkstationRecipes() {
        IntegratedWorkingStationRecipe single = IntegratedWorkingStationRecipe.builder()
            .require(CoreItems.CRYOTHEUM_CRYSTAL, 4)
            .requireFluid(CoreFluids.CRYOTHEUM_SOLUTION.get(), 1000)
            .itemOutput(CoreItems.PHASE_CHANGE_AIR_COOLER, 1)
            .energy(50_000)
            .processingTicks(120)
            .build();

        JsonElement json = IntegratedWorkingStationRecipe.CODEC.codec()
            .encodeStart(JsonOps.INSTANCE, single)
            .getOrThrow();
        IntegratedWorkingStationRecipe decoded = IntegratedWorkingStationRecipe.CODEC.codec()
            .parse(JsonOps.INSTANCE, json)
            .getOrThrow();

        assertEquals(single.energy(), decoded.energy());
        assertEquals(single.processingTicks(), decoded.processingTicks());
        assertEquals(1, decoded.inputItems().size());
        assertTrue(decoded.inputFluid().isPresent());
        assertEquals(1000, decoded.inputFluid().get().amount());
        assertEquals(single.itemOutput(), decoded.itemOutput());

        // Large recipe supports up to 12 distinct item inputs while single rejects > 9.
        var largeBuilder = IntegratedWorkingStationRecipe.builder();
        for (int i = 0; i < 12; i++) {
            largeBuilder.require(Items.IRON_INGOT, 1);
        }
        largeBuilder.itemOutput(CoreItems.CRYSTAL_MATRIX).energy(100_000);
        assertThrows(IllegalStateException.class, largeBuilder::build);

        LargeIntegratedWorkingStationRecipe large = largeBuilder.buildLarge();
        JsonElement largeJson = LargeIntegratedWorkingStationRecipe.CODEC.codec()
            .encodeStart(JsonOps.INSTANCE, large)
            .getOrThrow();
        LargeIntegratedWorkingStationRecipe decodedLarge = LargeIntegratedWorkingStationRecipe.CODEC.codec()
            .parse(JsonOps.INSTANCE, largeJson)
            .getOrThrow();
        assertEquals(12, decodedLarge.spec().inputItems().size());
        assertEquals(large.spec().itemOutput(), decodedLarge.spec().itemOutput());
    }
}
