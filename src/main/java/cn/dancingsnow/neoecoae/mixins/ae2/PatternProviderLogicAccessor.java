package cn.dancingsnow.neoecoae.mixins.ae2;

import appeng.helpers.patternprovider.PatternProviderLogic;
import appeng.helpers.patternprovider.PatternProviderLogicHost;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Exposes the hosting BlockEntity / Part of AE2's {@link PatternProviderLogic} so ECO crafting
 * dispatch tracking can query {@code CRAFTING_PROGRESS} on adjacent target machine BlockEntities.
 */
@Mixin(PatternProviderLogic.class)
public interface PatternProviderLogicAccessor {
    @Accessor("host")
    PatternProviderLogicHost neoecoae$getHost();
}
