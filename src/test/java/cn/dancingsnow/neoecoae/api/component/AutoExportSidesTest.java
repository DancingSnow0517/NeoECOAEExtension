package cn.dancingsnow.neoecoae.api.component;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import appeng.api.orientation.RelativeSide;
import com.mojang.serialization.JsonOps;
import io.netty.buffer.Unpooled;
import java.util.EnumSet;
import org.junit.jupiter.api.Test;

class AutoExportSidesTest {

    @Test
    void toggleIsImmutableAndSymmetric() {
        AutoExportSides all = AutoExportSides.all();
        assertTrue(all.contains(RelativeSide.FRONT));
        assertTrue(all.contains(RelativeSide.TOP));

        AutoExportSides withoutTop = all.withToggled(RelativeSide.TOP);
        assertTrue(all.contains(RelativeSide.TOP));
        assertFalse(withoutTop.contains(RelativeSide.TOP));
        assertEquals(all, withoutTop.withToggled(RelativeSide.TOP));
    }

    @Test
    void streamCodecBitmaskRoundTripPreservesSides() {
        AutoExportSides original = AutoExportSides.of(EnumSet.of(RelativeSide.TOP, RelativeSide.LEFT, RelativeSide.BACK));
        var buf = Unpooled.buffer();
        AutoExportSides.STREAM_CODEC.encode(buf, original);
        AutoExportSides decoded = AutoExportSides.STREAM_CODEC.decode(buf);
        assertEquals(original, decoded);
        assertEquals(AutoExportSides.none(), AutoExportSides.fromMask(0));
    }

    @Test
    void jsonCodecRoundTripPreservesSides() {
        AutoExportSides original = AutoExportSides.of(EnumSet.of(RelativeSide.BOTTOM, RelativeSide.RIGHT));
        var encoded = AutoExportSides.CODEC.encodeStart(JsonOps.INSTANCE, original).getOrThrow();
        var decoded = AutoExportSides.CODEC.parse(JsonOps.INSTANCE, encoded).getOrThrow();
        assertEquals(original, decoded);
    }
}
