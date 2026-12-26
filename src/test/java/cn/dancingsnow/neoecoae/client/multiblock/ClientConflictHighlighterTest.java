package cn.dancingsnow.neoecoae.client.multiblock;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class ClientConflictHighlighterTest {
    @AfterEach
    void tearDown() {
        ClientConflictHighlighter.clear();
    }

    @Test
    void filtersByDimensionDistanceAndAutoExpires() {
        BlockPos near = new BlockPos(10, 64, 10);
        BlockPos far = new BlockPos(200, 64, 10);
        BlockPos unloaded = new BlockPos(12, 64, 10);

        ClientConflictHighlighter.highlightAt(
            Level.OVERWORLD,
            List.of(near, far),
            List.of(unloaded),
            1_000L,
            12_000L
        );

        assertEquals(3, ClientConflictHighlighter.activeCount());
        assertTrue(ClientConflictHighlighter.isWithinRenderDistance(near, 0.0, 64.0, 0.0));
        assertFalse(ClientConflictHighlighter.isWithinRenderDistance(far, 0.0, 64.0, 0.0));

        // Same dimension, camera at (0, 64, 0): near + unloaded visible, far skipped
        var visibleOverworld = ClientConflictHighlighter.visibleEntries(Level.OVERWORLD, 0.0, 64.0, 0.0, 2_000L);
        assertEquals(2, visibleOverworld.size());

        // Different dimension: nothing visible
        var visibleNether = ClientConflictHighlighter.visibleEntries(Level.NETHER, 0.0, 64.0, 0.0, 2_000L);
        assertTrue(visibleNether.isEmpty());

        // Last 1 second: alpha fades smoothly to 0.5
        float alpha = visibleOverworld.getFirst().fadeAlpha(12_000L);
        assertEquals(0.5F, alpha, 0.001F);

        // After TTL expires (13_000L): automatically pruned
        var afterExpiry = ClientConflictHighlighter.visibleEntries(Level.OVERWORLD, 0.0, 64.0, 0.0, 13_000L);
        assertTrue(afterExpiry.isEmpty());
        assertEquals(0, ClientConflictHighlighter.activeCount());
    }
}
