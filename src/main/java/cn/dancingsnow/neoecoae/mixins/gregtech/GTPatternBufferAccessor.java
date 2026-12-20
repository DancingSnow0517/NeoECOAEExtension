package cn.dancingsnow.neoecoae.mixins.gregtech;

import cn.dancingsnow.neoecoae.integration.gregtech.GregTechProcessingStatus;
import com.gregtechceu.gtceu.integration.ae2.machine.MEPatternBufferPartMachine;
import java.util.Set;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = MEPatternBufferPartMachine.class, remap = false)
public interface GTPatternBufferAccessor extends GregTechProcessingStatus.Buffer {
    @Override
    @Accessor("proxies")
    Set<BlockPos> neoecoae$getProxies();
}
