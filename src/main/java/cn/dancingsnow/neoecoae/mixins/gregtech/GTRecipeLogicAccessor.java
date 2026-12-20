package cn.dancingsnow.neoecoae.mixins.gregtech;

import cn.dancingsnow.neoecoae.integration.gregtech.GregTechProcessingStatus;
import com.gregtechceu.gtceu.api.machine.trait.RecipeLogic;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = RecipeLogic.class, remap = false)
public interface GTRecipeLogicAccessor extends GregTechProcessingStatus.WaitingReason {
    @Override
    @Accessor("waitingReason")
    @Nullable Component neoecoae$getWaitingReason();
}
