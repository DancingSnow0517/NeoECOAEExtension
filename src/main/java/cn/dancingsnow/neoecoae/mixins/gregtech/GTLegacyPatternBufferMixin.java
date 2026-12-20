package cn.dancingsnow.neoecoae.mixins.gregtech;

import cn.dancingsnow.neoecoae.integration.gregtech.GregTechProcessingStatus;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;

/** The 1.4.x field is declared as HashSet and has a different JVM descriptor from the 7.x field. */
@Pseudo
@Mixin(targets = "com.gregtechceu.gtceu.integration.ae2.machine.MEPatternBufferPartMachine", remap = false)
public abstract class GTLegacyPatternBufferMixin implements GregTechProcessingStatus.Buffer {
    @Shadow
    private HashSet<BlockPos> proxies;

    @Override
    public Set<BlockPos> neoecoae$getProxies() {
        return proxies;
    }
}
