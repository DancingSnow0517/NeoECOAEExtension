package cn.dancingsnow.neoecoae.mixins.ldlib2.client;

import cn.dancingsnow.neoecoae.client.font.EcoAnvilLibGlyphSource;
import com.lowdragmc.lowdraglib2.client.font.LDFontManager;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GlyphSource;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LDFontManager.class)
public abstract class LDFontManagerMixin {
    @Shadow
    public abstract Font font();

    @Unique
    private @Nullable GlyphSource neoecoae$anvilLibGlyphs;

    @Inject(method = "glyphs", at = @At("HEAD"), cancellable = true)
    private void neoecoae$selectAnvilLibGlyphs(
        FontDescription description,
        CallbackInfoReturnable<GlyphSource> cir
    ) {
        if (description instanceof FontDescription.Resource(Identifier id)
            && EcoAnvilLibGlyphSource.ID.equals(id)) {
            if (this.neoecoae$anvilLibGlyphs == null) {
                this.neoecoae$anvilLibGlyphs = new EcoAnvilLibGlyphSource(font().lineHeight);
            }
            cir.setReturnValue(this.neoecoae$anvilLibGlyphs);
        }
    }
}
