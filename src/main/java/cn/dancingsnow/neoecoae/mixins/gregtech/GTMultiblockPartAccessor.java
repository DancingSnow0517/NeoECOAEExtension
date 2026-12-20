package cn.dancingsnow.neoecoae.mixins.gregtech;

import cn.dancingsnow.neoecoae.integration.gregtech.GregTechProcessingStatus;
import com.gregtechceu.gtceu.api.machine.multiblock.part.MultiblockPartMachine;
import java.util.Set;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = MultiblockPartMachine.class, remap = false)
public interface GTMultiblockPartAccessor extends GregTechProcessingStatus.Part {
    @Override
    @Accessor("controllerPositions")
    Set<BlockPos> neoecoae$getControllerPositions();
}
