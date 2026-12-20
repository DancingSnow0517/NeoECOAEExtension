package cn.dancingsnow.neoecoae.mixins.gregtech;

import cn.dancingsnow.neoecoae.integration.gregtech.GregTechProcessingStatus;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** Expose the public method only on recipes that support batch and subtick parallels. */
@Mixin(value = GTRecipe.class, remap = false)
public abstract class GTRecipeRunsMixin implements GregTechProcessingStatus.TotalRuns {
    @Override
    @Shadow
    public abstract int getTotalRuns();
}
