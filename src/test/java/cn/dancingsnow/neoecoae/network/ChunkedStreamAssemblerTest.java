package cn.dancingsnow.neoecoae.network;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class ChunkedStreamAssemblerTest {
    @Test
    void reassemblesOutOfOrderChunks() {
        ChunkedStreamAssembler assembler = new ChunkedStreamAssembler(1024, 16);
        assertTrue(assembler.accept(1L, 2, 3, "world!".getBytes(StandardCharsets.UTF_8)).isEmpty());
        assertTrue(assembler.accept(1L, 0, 3, "hello ".getBytes(StandardCharsets.UTF_8)).isEmpty());
        byte[] result = assembler.accept(1L, 1, 3, "26.4 ".getBytes(StandardCharsets.UTF_8)).orElseThrow();
        assertArrayEquals("hello 26.4 world!".getBytes(StandardCharsets.UTF_8), result);
    }

    @Test
    void newerRevisionDropsStaleTransferAndIgnoresOldChunks() {
        ChunkedStreamAssembler assembler = new ChunkedStreamAssembler(1024, 16);
        assertTrue(assembler.accept(2L, 0, 2, "old".getBytes(StandardCharsets.UTF_8)).isEmpty());
        // Older revision is ignored.
        assertTrue(assembler.accept(1L, 0, 1, "stale".getBytes(StandardCharsets.UTF_8)).isEmpty());
        assertEquals(2L, assembler.activeRevision());

        // Newer revision supersedes incomplete revision 2.
        byte[] done = assembler.accept(3L, 0, 1, "fresh".getBytes(StandardCharsets.UTF_8)).orElseThrow();
        assertArrayEquals("fresh".getBytes(StandardCharsets.UTF_8), done);
        // Late chunk from revision 2 is ignored cleanly.
        assertTrue(assembler.accept(2L, 1, 2, "late".getBytes(StandardCharsets.UTF_8)).isEmpty());
    }

    @Test
    void enforcesByteCapAndRejectsDuplicates() {
        ChunkedStreamAssembler assembler = new ChunkedStreamAssembler(8, 4);
        assertTrue(assembler.accept(1L, 0, 2, new byte[5]).isEmpty());
        assertThrows(IllegalStateException.class, () -> assembler.accept(1L, 0, 2, new byte[1]));
        assertThrows(IllegalArgumentException.class, () -> assembler.accept(1L, 1, 2, new byte[4]));
    }
}
