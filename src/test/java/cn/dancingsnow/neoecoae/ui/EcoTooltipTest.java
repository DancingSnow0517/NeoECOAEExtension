package cn.dancingsnow.neoecoae.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import cn.dancingsnow.neoecoae.ui.kit.EcoTooltip;
import cn.dancingsnow.neoecoae.ui.kit.EcoTooltip.Badge;
import cn.dancingsnow.neoecoae.ui.kit.EcoTooltip.ProgressBar;
import cn.dancingsnow.neoecoae.ui.kit.EcoTooltip.Segment;
import cn.dancingsnow.neoecoae.ui.kit.EcoTooltip.SegmentedBar;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUIClientAccess;
import com.lowdragmc.lowdraglib2.gui.ui.event.HoverTooltips;
import java.lang.reflect.Method;
import java.util.List;
import net.minecraft.client.renderer.state.gui.GlyphRenderState;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;

final class EcoTooltipTest {
    @Test
    void builderClampsProgressAndWrapsIntoHoverTooltips() {
        EcoTooltip tooltip = EcoTooltip.builder()
            .header(Component.literal("Parallel"), Badge.ok(Component.literal("OC 9/9")))
            .progressBar(1.8D, 0xFFFA8CD8, 0xFFC23596)
            .progressBar(Double.NaN, 0xFF63C5FF, 0xFF2B6AE0)
            .segmentedBar(List.of(new Segment(-0.5D, 0xFFFF9900), new Segment(0.75D, 0xFF3399FF)))
            .divider()
            .kv(Component.literal("Used"), "14,080", EcoTooltip.COLOR_PINK)
            .swatchKv(0xFFFF9900, Component.literal("Items"), Component.literal("100%"), EcoTooltip.COLOR_VALUE)
            .text(Component.literal("Status"), EcoTooltip.COLOR_LABEL)
            .hint(Component.literal("Hint"))
            .build();

        assertEquals(9, tooltip.sections().size());
        ProgressBar clampedHigh = assertInstanceOf(ProgressBar.class, tooltip.sections().get(1));
        assertEquals(1.0D, clampedHigh.ratio(), 1.0E-9);
        ProgressBar clampedNan = assertInstanceOf(ProgressBar.class, tooltip.sections().get(2));
        assertEquals(0.0D, clampedNan.ratio(), 1.0E-9);

        SegmentedBar segBar = assertInstanceOf(SegmentedBar.class, tooltip.sections().get(3));
        assertEquals(0.0D, segBar.segments().getFirst().share(), 1.0E-9);
        assertEquals(0.75D, segBar.segments().get(1).share(), 1.0E-9);

        HoverTooltips hover = tooltip.toHoverTooltips();
        assertEquals(1, hover.tooltips().size());
        assertEquals(tooltip, hover.tooltips().getFirst());
        assertEquals(EcoTooltip.DEFAULT_BAR_MIN_WIDTH, tooltip.minWidth());

        EcoTooltip compact = EcoTooltip.builder()
            .header(Component.literal("Active Cooling"), Badge.ok(Component.literal("Enabled")))
            .build();
        assertEquals(0, compact.minWidth());
    }

    @Test
    void tooltipMixinTargetsMatchRuntimeSignatures() throws NoSuchMethodException {
        Method textureSetup = GlyphRenderState.class.getMethod("textureSetup");
        assertNotNull(textureSetup);

        Method setHoverTooltip = ModularUIClientAccess.class.getMethod(
            "setHoverTooltip",
            ModularUI.class,
            HoverTooltips.class
        );
        assertNotNull(setHoverTooltip);
    }
}
