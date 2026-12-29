package cn.dancingsnow.neoecoae.mixins.pattern;

import cn.dancingsnow.neoecoae.api.PatternStorageHost;
import cn.dancingsnow.neoecoae.integration.common.processing.ProcessingReflection;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;

/** Forge maps the host's position getter to BlockEntity's SRG name. Addons may retain the source name. */
@Mixin(value = PatternStorageHost.class, remap = false)
public interface PatternStorageHostMixin {
    default BlockPos getBlockPos() {
        return m_58899_();
    }

    /**
     * @author NeoECOAE
     * @reason Use the addon's position getter without recursing into the default above.
     */
    @SuppressWarnings("target")
    @Overwrite(remap = false)
    default BlockPos m_58899_() {
        var getter = ProcessingReflection.publicNoArgMethod(getClass(), "getBlockPos");
        if (getter == null || getter.getDeclaringClass() == PatternStorageHost.class) {
            throw new AbstractMethodError(getClass().getName() + ".getBlockPos()");
        }
        return getBlockPos();
    }
}
