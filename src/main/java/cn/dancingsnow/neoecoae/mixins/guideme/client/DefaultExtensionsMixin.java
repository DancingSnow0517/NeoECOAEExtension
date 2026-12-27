package cn.dancingsnow.neoecoae.mixins.guideme.client;

import guideme.compiler.TagCompiler;
import guideme.extensions.ExtensionCollection;
import guideme.extensions.ExtensionPoint;
import guideme.internal.extensions.DefaultExtensions;
import java.util.ServiceLoader;
import java.util.Set;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Discovers {@link TagCompiler} implementations registered via {@link ServiceLoader}
 * (matching GuideME's {@code RecipeTypeMappingSupplier} SPI pattern) so custom tags such as
 * {@code <ModularUI />} work seamlessly inside AE2's guidebook.
 */
@Mixin(value = DefaultExtensions.class, remap = false)
public abstract class DefaultExtensionsMixin {
    @Inject(method = "addAll", at = @At("TAIL"))
    private static void neoecoae$addServiceTagCompilers(
        ExtensionCollection.Builder builder,
        Set<ExtensionPoint<?>> disabledExtensions,
        CallbackInfo ci
    ) {
        if (disabledExtensions.contains(TagCompiler.EXTENSION_POINT)) {
            return;
        }
        for (TagCompiler compiler : ServiceLoader.load(TagCompiler.class)) {
            builder.add(TagCompiler.EXTENSION_POINT, compiler);
        }
    }
}
