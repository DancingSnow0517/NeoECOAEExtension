package cn.dancingsnow.neoecoae.network;

import java.util.Objects;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * Versioned chunked byte-stream reassembler used for large menu payloads
 * (crafting reports, graph snapshots, batched pattern previews).
 *
 * <p>Pure Java with no Minecraft dependencies. Enforces monotonic revisions so stale
 * chunks from superseded transfers are ignored cleanly, and bounds total memory per stream.
 */
public final class ChunkedStreamAssembler {
    private final int maxTotalBytes;
    private final int maxChunkCount;

    private long activeRevision = Long.MIN_VALUE;
    private int expectedChunks;
    private byte @Nullable [] @Nullable [] chunks;
    private int receivedChunks;
    private int receivedBytes;
    private boolean completed;

    public ChunkedStreamAssembler(int maxTotalBytes, int maxChunkCount) {
        if (maxTotalBytes < 1) {
            throw new IllegalArgumentException("maxTotalBytes must be >= 1: " + maxTotalBytes);
        }
        if (maxChunkCount < 1) {
            throw new IllegalArgumentException("maxChunkCount must be >= 1: " + maxChunkCount);
        }
        this.maxTotalBytes = maxTotalBytes;
        this.maxChunkCount = maxChunkCount;
    }

    /**
     * Accepts a chunk for {@code revision}.
     *
     * @return the assembled byte array once all chunks of {@code revision} arrive, or empty if still
     *         waiting or if the chunk belonged to a stale/superseded revision.
     */
    public Optional<byte[]> accept(long revision, int chunkIndex, int totalChunks, byte[] payload) {
        Objects.requireNonNull(payload, "payload");
        if (totalChunks < 1 || totalChunks > maxChunkCount) {
            throw new IllegalArgumentException("Invalid totalChunks: " + totalChunks + " (max " + maxChunkCount + ")");
        }
        if (chunkIndex < 0 || chunkIndex >= totalChunks) {
            throw new IllegalArgumentException("Invalid chunkIndex: " + chunkIndex + " / " + totalChunks);
        }
        if (revision < activeRevision) {
            return Optional.empty();
        }
        if (revision > activeRevision) {
            startRevision(revision, totalChunks);
        } else {
            if (completed) {
                return Optional.empty();
            }
            if (totalChunks != expectedChunks) {
                throw new IllegalArgumentException(
                    "Mismatched totalChunks for revision " + revision + ": " + totalChunks + " != " + expectedChunks
                );
            }
        }

        if (chunks[chunkIndex] != null) {
            throw new IllegalStateException("Duplicate chunk " + chunkIndex + " for revision " + revision);
        }
        if ((long) receivedBytes + payload.length > maxTotalBytes) {
            resetCurrent();
            throw new IllegalArgumentException("Stream exceeded maxTotalBytes (" + maxTotalBytes + ")");
        }

        chunks[chunkIndex] = payload.clone();
        receivedChunks++;
        receivedBytes += payload.length;

        if (receivedChunks < expectedChunks) {
            return Optional.empty();
        }

        byte[] assembled = new byte[receivedBytes];
        int offset = 0;
        for (byte[] part : chunks) {
            System.arraycopy(part, 0, assembled, offset, part.length);
            offset += part.length;
        }
        chunks = null;
        completed = true;
        return Optional.of(assembled);
    }

    public long activeRevision() {
        return activeRevision;
    }

    public void reset() {
        activeRevision = Long.MIN_VALUE;
        resetCurrent();
    }

    private void startRevision(long revision, int totalChunks) {
        activeRevision = revision;
        expectedChunks = totalChunks;
        chunks = new byte[totalChunks][];
        receivedChunks = 0;
        receivedBytes = 0;
        completed = false;
    }

    private void resetCurrent() {
        expectedChunks = 0;
        chunks = null;
        receivedChunks = 0;
        receivedBytes = 0;
        completed = false;
    }
}
