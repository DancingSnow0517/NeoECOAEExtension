package cn.dancingsnow.neoecoae.crafting.execution.worker;

import it.unimi.dsi.fastutil.objects.Object2ByteOpenHashMap;
import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.zip.GZIPInputStream;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.ByteTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.TagType;
import net.minecraft.nbt.visitors.SkipAll;
import net.neoforged.neoforge.common.IOUtilities;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** The old SavedData is a read-only baseline. Only the bounded tail of the new journal is rewritten. */
final class ECOCraftingJobDecisions {
    private static final Logger LOGGER = LoggerFactory.getLogger(ECOCraftingJobDecisions.class);
    private static final int PAGE_VERSION = 1;
    private static final int PAGE_CAPACITY = 4096;
    private static final byte COMPLETED = 1;
    private static final byte CANCELLED = 2;

    private final Path directory;
    private final Object2ByteOpenHashMap<UUID> decisions = new Object2ByteOpenHashMap<>();
    private List<Decision> pending = new ArrayList<>();
    private volatile boolean writeFailed;
    // Preserve page order on the shared IO pool. Only server shutdown waits for the tail.
    private java.util.concurrent.CompletableFuture<Void> writes = java.util.concurrent.CompletableFuture.completedFuture(null);

    private final ArrayDeque<Decision> unwritten = new ArrayDeque<>();
    private List<Decision> tail = List.of();
    private long pageIndex;

    ECOCraftingJobDecisions(Path worldData, Path overworldBaseline) throws IOException {
        directory = worldData.resolve("neoecoae_crafting_job_lifecycle");
        // 26.2.x used namespaced overworld SavedData; upgraded 1.21 worlds can also have the flat file.
        readLegacy(worldData.resolve("neoecoae_crafting_job_lifecycle.dat"));
        readLegacy(overworldBaseline);
        if (Files.notExists(directory)) return;
        try (var files = Files.list(directory)) {
            for (var file : files.filter(path -> path.getFileName().toString().endsWith(".dat")).sorted().toList()) {
                if (!file.equals(pageFile()) || pageIndex != 0 && tail.size() != PAGE_CAPACITY) {
                    throw new IOException("Noncontiguous crafting decision journal at " + file);
                }
                tail = readPage(file);
                for (var decision : tail) {
                    if (decisions.putIfAbsent(decision.jobId(), decision.outcome()) != 0) {
                        throw new IOException("Duplicate crafting decision for " + decision.jobId() + " in " + file);
                    }
                }
                pageIndex++;
            }
        }
        if (!tail.isEmpty() && tail.size() < PAGE_CAPACITY) pageIndex--;
        else tail = List.of();
    }

    boolean contains(UUID jobId) {
        return decisions.containsKey(jobId);
    }

    boolean finish(UUID jobId, boolean completed) {
        byte outcome = completed ? COMPLETED : CANCELLED;
        if (decisions.putIfAbsent(jobId, outcome) != 0) return false;
        pending.add(new Decision(jobId, outcome));
        return true;
    }

    void checkpoint() {
        if (pending.isEmpty() && !writeFailed) return;
        var updates = pending;
        pending = new ArrayList<>();
        writes = writes.thenRunAsync(() -> append(updates), net.minecraft.util.Util.ioPool());
    }

    void close() {
        checkpoint();
        writes.join();
        if (!writeFailed) return;
        checkpoint();
        writes.join();
        if (writeFailed) throw new IllegalStateException("Unwritten crafting terminal decisions in " + directory);
    }

    private void append(List<Decision> updates) {
        unwritten.addAll(updates);
        try {
            if (unwritten.isEmpty()) return;
            Files.createDirectories(directory);
            while (!unwritten.isEmpty()) {
                int count = Math.min(PAGE_CAPACITY - tail.size(), unwritten.size());
                var page = new ArrayList<Decision>(tail.size() + count);
                page.addAll(tail);
                var iterator = unwritten.iterator();
                for (int index = 0; index < count; index++) page.add(iterator.next());
                IOUtilities.writeNbtCompressed(encodePage(page), pageFile());
                for (int index = 0; index < count; index++) unwritten.removeFirst();
                if (page.size() == PAGE_CAPACITY) {
                    pageIndex++;
                    tail = List.of();
                } else {
                    tail = page;
                }
            }
            writeFailed = false;
        } catch (IOException | RuntimeException failure) {
            writeFailed = true;
            LOGGER.error("Cannot checkpoint crafting job decisions in {}", directory, failure);
        }
    }

    private Path pageFile() {
        return directory.resolve(String.format(Locale.ROOT, "%019d.dat", pageIndex));
    }

    private static CompoundTag encodePage(List<Decision> page) {
        long[] ids = new long[page.size() * 2];
        byte[] outcomes = new byte[page.size()];
        for (int index = 0; index < page.size(); index++) {
            Decision decision = page.get(index);
            ids[index * 2] = decision.jobId().getMostSignificantBits();
            ids[index * 2 + 1] = decision.jobId().getLeastSignificantBits();
            outcomes[index] = decision.outcome();
        }
        var tag = new CompoundTag();
        tag.putInt("version", PAGE_VERSION);
        tag.putLongArray("ids", ids);
        tag.putByteArray("outcomes", outcomes);
        return tag;
    }

    private static List<Decision> readPage(Path file) throws IOException {
        CompoundTag tag;
        try (var fileInput = Files.newInputStream(file); var input = openCompressed(fileInput)) {
            tag = NbtIo.read(input, NbtAccounter.create(512 * 1024));
            if (input.read() != -1) throw new IOException("Trailing data in crafting decision page " + file);
        }
        long[] ids = tag.getLongArray("ids").orElseThrow(() -> new IOException("Missing decision ids in " + file));
        byte[] outcomes = tag.getByteArray("outcomes").orElseThrow(() -> new IOException("Missing decision outcomes in " + file));
        if (tag.getIntOr("version", 0) != PAGE_VERSION || outcomes.length == 0 || outcomes.length > PAGE_CAPACITY
                || ids.length != outcomes.length * 2) {
            throw new IOException("Invalid crafting decision page " + file);
        }
        var page = new ArrayList<Decision>(outcomes.length);
        for (int index = 0; index < outcomes.length; index++) {
            byte outcome = outcomes[index];
            if (outcome != COMPLETED && outcome != CANCELLED) {
                throw new IOException("Invalid crafting job outcome in " + file);
            }
            page.add(new Decision(new UUID(ids[index * 2], ids[index * 2 + 1]), outcome));
        }
        return page;
    }

    private void readLegacy(Path file) throws IOException {
        if (Files.notExists(file)) return;
        var reader = new LegacyReader();
        try (var input = new BufferedInputStream(Files.newInputStream(file))) {
            input.mark(2);
            boolean compressed = input.read() == 0x1f && input.read() == 0x8b;
            input.reset();
            try (var data = compressed ? openCompressed(input) : new DataInputStream(input)) {
                NbtIo.parse(data, reader, NbtAccounter.unlimitedHeap());
                if (!reader.sawJobs || reader.depth != 0 || data.read() != -1) {
                    throw new IOException("Invalid legacy crafting decision data " + file);
                }
            }
        }
    }

    private static DataInputStream openCompressed(InputStream input) throws IOException {
        return new DataInputStream(new BufferedInputStream(new GZIPInputStream(input)));
    }

    private record Decision(UUID jobId, byte outcome) {}

    private final class LegacyReader implements SkipAll {
        private int depth;
        private boolean sawJobs;
        private UUID jobId;
        private byte outcome;

        @Override
        public ValueResult visitRootEntry(TagType<?> type) {
            if (type != CompoundTag.TYPE) throw new IllegalStateException("Expected a legacy crafting decision root");
            depth = 1;
            return ValueResult.CONTINUE;
        }

        @Override
        public EntryResult visitEntry(TagType<?> type) {
            return EntryResult.ENTER;
        }

        @Override
        public EntryResult visitEntry(TagType<?> type, String name) {
            if (depth == 1 && name.equals("data") && type == CompoundTag.TYPE) {
                depth++;
                return EntryResult.ENTER;
            }
            if (depth == 2 && name.equals("jobs") && type == ListTag.TYPE && !sawJobs) {
                sawJobs = true;
                depth++;
                return EntryResult.ENTER;
            }
            if (depth == 4 && (name.equals("id") && type == IntArrayTag.TYPE
                    || name.equals("completed") && type == ByteTag.TYPE)) return EntryResult.ENTER;
            return EntryResult.SKIP;
        }

        @Override
        public ValueResult visitList(TagType<?> type, int size) {
            if (size < 0 || size > 0 && type != CompoundTag.TYPE) {
                throw new IllegalStateException("Invalid legacy crafting decision list");
            }
            return ValueResult.CONTINUE;
        }

        @Override
        public EntryResult visitElement(TagType<?> type, int index) {
            depth++;
            jobId = null;
            outcome = 0;
            return EntryResult.ENTER;
        }

        @Override
        public ValueResult visit(int[] value) {
            jobId = UUIDUtil.uuidFromIntArray(value);
            return ValueResult.CONTINUE;
        }

        @Override
        public ValueResult visit(byte value) {
            outcome = value == 0 ? CANCELLED : COMPLETED;
            return ValueResult.CONTINUE;
        }

        @Override
        public ValueResult visitContainerEnd() {
            if (depth-- == 4) {
                if (jobId == null || outcome == 0) throw new IllegalStateException("Invalid legacy crafting decision");
                decisions.put(jobId, outcome);
            }
            return ValueResult.CONTINUE;
        }
    }
}
