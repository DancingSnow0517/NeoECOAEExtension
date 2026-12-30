package cn.dancingsnow.neoecoae.mixins.ldlib2.client;

import cn.dancingsnow.neoecoae.NeoECOAE;
import com.lowdragmc.lowdraglib2.client.font.LDFontManager;
import dev.anvilcraft.lib.v2.font.AnvilLibFont;
import dev.anvilcraft.lib.v2.font.mixin.FontAccessor;
import dev.anvilcraft.lib.v2.font.sdf.SdfGuiFont;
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
    @Unique
    private static final Identifier NEOECOAE$ANVILLIB_FONT_ID = NeoECOAE.id("anvillib");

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
            && NEOECOAE$ANVILLIB_FONT_ID.equals(id)) {
            if (this.neoecoae$anvilLibGlyphs == null) {
                Font sdfFont = SdfGuiFont.create(this.font().lineHeight, AnvilLibFont::getSelectedFontSpecs);
                this.neoecoae$anvilLibGlyphs = ((FontAccessor) sdfFont).anvillib$provider().glyphs(FontDescription.DEFAULT);
            }
            cir.setReturnValue(this.neoecoae$anvilLibGlyphs);
        }
    }
}
