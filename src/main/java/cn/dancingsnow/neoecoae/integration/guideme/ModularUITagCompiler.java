package cn.dancingsnow.neoecoae.integration.guideme;

import guideme.compiler.PageCompiler;
import guideme.compiler.tags.BlockTagCompiler;
import guideme.compiler.tags.MdxAttrs;
import guideme.document.block.LytBlockContainer;
import guideme.libs.mdast.mdx.model.MdxJsxElementFields;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * GuideME MDX block tag {@code <ModularUI id="..." preset="..." crop="x,y,w,h" scale="1.0" interactive="true" />}
 * that embeds a live LDLib2 ModularUI preview in place of static screenshots.
 */
public final class ModularUITagCompiler extends BlockTagCompiler {
    @Override
    public Set<String> getTagNames() {
        return Set.of("ModularUI");
    }

    @Override
    protected void compile(PageCompiler compiler, LytBlockContainer parent, MdxJsxElementFields el) {
        String id = el.getAttributeString("id", "");
        if (id.isEmpty()) {
            parent.appendError(compiler, "ModularUI tag requires an 'id' attribute", el);
            return;
        }
        String preset = el.getAttributeString("preset", "default");
        float scale = MdxAttrs.getFloat(compiler, parent, el, "scale", 1.0F);
        boolean interactive = MdxAttrs.getBoolean(compiler, parent, el, "interactive", true);
        String cropAttr = el.getAttributeString("crop", "");

        EcoGuideUiPreviews.PreviewSpec spec = EcoGuideUiPreviews.resolve(id, preset);
        if (spec == null) {
            parent.appendError(compiler, "Unknown ModularUI preview id: " + id + " (preset=" + preset + ")", el);
            return;
        }

        int viewX = 0;
        int viewY = 0;
        int viewW = spec.canvasWidth();
        int viewH = spec.canvasHeight();
        if (!cropAttr.isBlank()) {
            int @Nullable [] crop = parseCrop(cropAttr);
            if (crop == null) {
                parent.appendError(compiler, "Invalid ModularUI crop attribute (expected 'x,y,w,h'): " + cropAttr, el);
                return;
            }
            // Crop coordinates are relative to the main panel's top-left (0, 0).
            viewX = Math.max(0, spec.panelOffsetX() + crop[0]);
            viewY = Math.max(0, spec.panelOffsetY() + crop[1]);
            viewW = crop[2];
            viewH = crop[3];
        }

        LytModularUI block = new LytModularUI(
            spec.factory(),
            spec.canvasWidth(),
            spec.canvasHeight(),
            viewX,
            viewY,
            viewW,
            viewH,
            scale,
            interactive
        );
        block.setMarginTop(4);
        block.setMarginBottom(4);
        parent.append(block);
    }

    private static int @Nullable [] parseCrop(String raw) {
        String[] parts = raw.split(",");
        if (parts.length != 4) {
            return null;
        }
        int[] out = new int[4];
        try {
            for (int i = 0; i < 4; i++) {
                out[i] = Integer.parseInt(parts[i].trim());
            }
        } catch (NumberFormatException e) {
            return null;
        }
        if (out[2] <= 0 || out[3] <= 0) {
            return null;
        }
        return out;
    }
}
