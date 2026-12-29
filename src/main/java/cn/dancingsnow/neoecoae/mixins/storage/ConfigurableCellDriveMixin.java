package cn.dancingsnow.neoecoae.mixins.storage;

import cn.dancingsnow.neoecoae.api.storage.IECOConfigurableCellDrive;
import cn.dancingsnow.neoecoae.integration.common.processing.ProcessingReflection;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;

/**
 * Forge propagates BlockEntity's SRG names to this interface. Independently built addons
 * can retain the source names on either side of an interface call.
 * ECOMixinLoadConfig checks both SRG targets at load time because javac sees only the source names.
 */
@Mixin(value = IECOConfigurableCellDrive.class, remap = false)
public interface ConfigurableCellDriveMixin {
    // Concrete methods take precedence over these defaults, including those inherited from BlockEntity.
    default BlockPos getBlockPos() {
        return m_58899_();
    }

    default boolean isRemoved() {
        return m_58901_();
    }

    /**
     * @author NeoECOAE
     * @reason Dispatch to an addon's position getter only if it overrides the other default.
     */
    @SuppressWarnings("target")
    @Overwrite(remap = false)
    default BlockPos m_58899_() {
        var getter = ProcessingReflection.publicNoArgMethod(getClass(), "getBlockPos");
        if (getter == null || getter.getDeclaringClass() == IECOConfigurableCellDrive.class) {
            throw new AbstractMethodError(getClass().getName() + ".getBlockPos()");
        }
        return getBlockPos();
    }

    /**
     * @author NeoECOAE
     * @reason Dispatch to an addon's removal check only if it overrides the other default.
     */
    @SuppressWarnings("target")
    @Overwrite(remap = false)
    default boolean m_58901_() {
        var getter = ProcessingReflection.publicNoArgMethod(getClass(), "isRemoved");
        if (getter == null || getter.getDeclaringClass() == IECOConfigurableCellDrive.class) {
            throw new AbstractMethodError(getClass().getName() + ".isRemoved()");
        }
        return isRemoved();
    }
}
