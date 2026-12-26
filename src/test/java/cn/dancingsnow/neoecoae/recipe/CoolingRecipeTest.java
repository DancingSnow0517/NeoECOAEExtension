package cn.dancingsnow.neoecoae.recipe;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import cn.dancingsnow.neoecoae.content.NERecipes;
import cn.dancingsnow.neoecoae.content.core.CoreFluids;
import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import net.minecraft.world.level.material.Fluids;
import org.junit.jupiter.api.Test;

class CoolingRecipeTest {
    @Test
    void recipeTypeAndSerializerAreRegistered() {
        assertNotNull(NERecipes.COOLING.type().get());
        assertNotNull(NERecipes.COOLING.serializer().get());
    }

    @Test
    void validatesOutputFluidCompatibility() {
        CoolingRecipe noOutput = CoolingRecipe.builder()
            .input(Fluids.WATER, 100)
            .coolant(1500)
            .maxOverclock(2)
            .build();
        assertTrue(noOutput.isOutputFluidCompatible(null));
        assertTrue(noOutput.isOutputFluidCompatible(Fluids.LAVA));
        assertEquals(0, noOutput.outputAmount());

        CoolingRecipe withOutput = CoolingRecipe.builder()
            .input(Fluids.WATER, 100)
            .output(Fluids.LAVA, 50)
            .coolant(1500)
            .maxOverclock(2)
            .build();
        assertTrue(withOutput.isOutputFluidCompatible(null));
        assertTrue(withOutput.isOutputFluidCompatible(Fluids.LAVA));
        assertFalse(withOutput.isOutputFluidCompatible(Fluids.WATER));
        assertEquals(50, withOutput.outputAmount());
    }

    @Test
    void codecRoundTripsCleanly() {
        CoolingRecipe original = CoolingRecipe.builder()
            .input(CoreFluids.CRYOTHEUM_SOLUTION.get(), 100)
            .output(Fluids.WATER, 25)
            .coolant(12_000)
            .maxOverclock(9)
            .build();

        JsonElement json = CoolingRecipe.CODEC.codec().encodeStart(JsonOps.INSTANCE, original).getOrThrow();
        CoolingRecipe decoded = CoolingRecipe.CODEC.codec().parse(JsonOps.INSTANCE, json).getOrThrow();

        assertEquals(original.coolant(), decoded.coolant());
        assertEquals(original.maxOverclock(), decoded.maxOverclock());
        assertEquals(original.inputAmount(), decoded.inputAmount());
        assertEquals(original.outputAmount(), decoded.outputAmount());
        assertEquals(original.output(), decoded.output());
    }

    @Test
    void rejectsInvalidCoolantOrOverclock() {
        assertThrows(IllegalArgumentException.class, () -> CoolingRecipe.builder()
            .input(Fluids.WATER, 100)
            .coolant(0)
            .build());
        assertThrows(IllegalArgumentException.class, () -> CoolingRecipe.builder()
            .input(Fluids.WATER, 100)
            .coolant(1000)
            .maxOverclock(-1)
            .build());
    }
}
