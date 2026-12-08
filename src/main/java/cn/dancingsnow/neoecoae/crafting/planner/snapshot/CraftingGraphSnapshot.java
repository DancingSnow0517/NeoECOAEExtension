package cn.dancingsnow.neoecoae.crafting.planner.snapshot;

import cn.dancingsnow.neoecoae.integration.ae2.keyreuse.ECOKeyFactory;
import appeng.api.stacks.AEKey;
import appeng.menu.guisync.PacketWritable;
import com.google.common.collect.Iterators;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigInteger;
import cn.dancingsnow.neoecoae.crafting.amount.PlannerAmount;
import cn.dancingsnow.neoecoae.crafting.planner.cycle.CycleSolveStatus;
import cn.dancingsnow.neoecoae.crafting.planner.result.ExecutionCountKnowledge;
import cn.dancingsnow.neoecoae.crafting.planner.result.ExactCycleAmount;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.InflaterInputStream;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;
import appeng.api.stacks.AEItemKey;

/** Solver-free network DTO consumed by the crafting graph client. */
public record CraftingGraphSnapshot(
    int rootNodeId,
    List<MaterialNode> nodes,
    List<PatternNode> patterns,
    List<Edge> edges,
    List<CycleGroup> cycleGroups,
    List<Identifier> fuzzyPlanningItemIds,
    Summary summary
) implements PacketWritable {
    private static final int MAX_COMPRESSED_BYTES = 16 * 1024 * 1024;
    private static final int MAX_UNCOMPRESSED_BYTES = 64 * 1024 * 1024;
    public static final CraftingGraphSnapshot EMPTY = new CraftingGraphSnapshot(-1, List.of(), List.of(), List.of(),
        List.of(), List.of(), new Summary("EMPTY", 0, 0, 0, 0, 0));

    public CraftingGraphSnapshot {





    }

    public CraftingGraphSnapshot(RegistryFriendlyByteBuf data) {
        this(readCompressed(data));
    }

    private CraftingGraphSnapshot(Decoded decoded) {
        this(decoded.rootNodeId, decoded.nodes, decoded.patterns, decoded.edges, decoded.cycleGroups,
            decoded.fuzzyPlanningItemIds, decoded.summary);
    }

    /** The requested root alone is not a material calculation or a zero-byte estimate. */
    public boolean hasMaterialDetails() {
        return nodes.stream().anyMatch(node -> node.fromInventoryBigInteger().signum() > 0
            || node.toCraftBigInteger().signum() > 0 || node.missingBigInteger().signum() > 0);
    }

    /** Shared by the early server summary and the detailed client report. */
    public boolean hasCompleteByteEstimate() {
        boolean materialShortage = summary.planningStatus().equals("MISSING_ITEMS")
            || summary.planningStatus().equals("PLANNED_BUT_AMOUNT_UNREPRESENTABLE");
        return hasMaterialDetails() && cycleGroups.stream().allMatch(cycle ->
            cycle.status().equals("SOLVED") || cycle.status().equals("NOT_REQUIRED")
                || materialShortage && cycle.status().equals("INSUFFICIENT_EXTERNAL_INPUT")
                    && cycle.executionCountKnowledge() == ExecutionCountKnowledge.EXACT);
    }

    /** Exact confirmation rows can arrive before the much larger recipe graph of the same plan revision. */
    public CraftingGraphSnapshot materialReport() {
        return new CraftingGraphSnapshot(rootNodeId, nodes, List.of(), List.of(), cycleGroups.stream()
            .map(cycle -> new CycleGroup(cycle.componentId(), cycle.memberNodeIds(), List.of(), cycle.status(),
                cycle.requiredOutputs(), cycle.externalInputs(), cycle.requiredSeed(), List.of(), List.of(),
                cycle.singleNetOutputs(), cycle.totalNetOutputs(), cycle.availableAmounts(),
                cycle.exactSingleNetOutputs(), cycle.exactTotalNetOutputs(), cycle.executionCountKnowledge(),
                cycle.solveStatus(), Recursion.EMPTY)).toList(), fuzzyPlanningItemIds, summary);
    }

    /** Reuses the graph format, with persistent NBT keys instead of connection-specific registry IDs. */
    public CompoundTag writePersistent(HolderLookup.Provider registries) {
        var raw = new PersistentBuffer(Unpooled.buffer(256, MAX_UNCOMPRESSED_BYTES), registries, 2);
        try {
            writeRaw(raw);
            var tag = new CompoundTag();
            tag.putInt("version", raw.version);
            tag.putInt("size", raw.readableBytes());
            byte[] compressed = compress(raw);
            if (compressed.length > MAX_COMPRESSED_BYTES) throw new IllegalArgumentException("Saved crafting graph too large");
            tag.putByteArray("data", compressed);
            return tag;
        } finally {
            raw.release();
        }
    }

    public static CraftingGraphSnapshot readPersistent(CompoundTag tag, HolderLookup.Provider registries) {
        int version = tag.getIntOr("version", 0);
        int size = tag.getIntOr("size", 0);
        byte[] bytes = tag.getByteArray("data").orElseGet(() -> new byte[0]);
        if ((version != 1 && version != 2) || size < 0 || size > MAX_UNCOMPRESSED_BYTES
                || bytes.length > MAX_COMPRESSED_BYTES) throw new IllegalArgumentException("Invalid saved crafting graph");
        var raw = new PersistentBuffer(Unpooled.wrappedBuffer(decompress(bytes, size)), registries, version);
        try {
            var graph = new CraftingGraphSnapshot(readRaw(raw));
            if (raw.isReadable()) throw new IllegalArgumentException("Trailing saved crafting graph data");
            return graph;
        } finally {
            raw.release();
        }
    }

    @Override
    public void writeToPacket(RegistryFriendlyByteBuf data) {
        var raw = new RegistryFriendlyByteBuf(Unpooled.buffer(256, MAX_UNCOMPRESSED_BYTES), data.registryAccess());
        try {
            writeRaw(raw);
            int length = raw.readableBytes();
            byte[] compressed = compress(raw);
            if (compressed.length > MAX_COMPRESSED_BYTES) throw new IllegalArgumentException("Graph is too large");
            data.writeVarInt(length);
            data.writeByteArray(compressed);
        } finally {
            raw.release();
        }
    }

    /** Each page is compressed independently and fits the existing queued menu transport. */
    public void writeToPages(net.minecraft.core.RegistryAccess registries, PacketWritable trailer, Consumer<Page> output) {
        try (var cursor = pages(registries, Iterators.singletonIterator(trailer))) {
            while (true) {
                Page page = cursor.advance();
                if (page != null) {
                    output.accept(page);
                    if (page.last()) return;
                }
            }
        }
    }

    public PageCursor pages(RegistryAccess registries, Iterator<PacketWritable> trailer) {
        return new PageCursor(registries, Iterators.concat(packetFields(), trailer));
    }

    public static final class PageCursor implements AutoCloseable {
        private final Iterator<PacketWritable> fields;
        private final RegistryFriendlyByteBuf raw;
        private int offset;

        private PageCursor(RegistryAccess registries, Iterator<PacketWritable> fields) {
            this.fields = fields;
            raw = new RegistryFriendlyByteBuf(Unpooled.buffer(256, MAX_UNCOMPRESSED_BYTES), registries);
        }

        public @Nullable Page advance() {
            int target = Math.min(Page.MAX_BYTES, raw.readableBytes() + 256 * 1024);
            long started = System.nanoTime();
            int count = 0;
            while (raw.readableBytes() < target && fields.hasNext()) {
                fields.next().writeToPacket(raw);
                if ((++count & 15) == 0 && System.nanoTime() - started >= 2_000_000L) break;
            }
            if (raw.readableBytes() < Page.MAX_BYTES && fields.hasNext()) return null;
            byte[] bytes = new byte[Math.min(Page.MAX_BYTES, raw.readableBytes())];
            raw.readBytes(bytes);
            var page = new Page(offset, !raw.isReadable() && !fields.hasNext(), bytes);
            raw.discardReadBytes();
            offset += bytes.length;
            return page;
        }

        @Override public void close() { raw.release(); }
    }

    /** Reads a fully reassembled report, leaving its cycle-item trailer for the caller. */
    public static CraftingGraphSnapshot readUncompressed(RegistryFriendlyByteBuf raw) {
        return new CraftingGraphSnapshot(readRaw(raw));
    }

    private static Decoded readRaw(RegistryFriendlyByteBuf raw) {
        return new Decoded(raw.readVarInt(), readList(raw, MaterialNode::read),
            readList(raw, PatternNode::read), readList(raw, Edge::read), readList(raw, CycleGroup::read),
            readList(raw, RegistryFriendlyByteBuf::readIdentifier), Summary.read(raw));
    }

    public record Page(int offset, boolean last, byte[] bytes) implements PacketWritable {
        public static final int MAX_BYTES = 1024 * 1024;

        public Page {
            if (offset < 0 || bytes.length < 1 || bytes.length > MAX_BYTES
                    || (!last && bytes.length != MAX_BYTES)
                    || offset > MAX_UNCOMPRESSED_BYTES - bytes.length) {
                throw new IllegalArgumentException("Invalid crafting report page bounds");
            }
        }

        public Page(RegistryFriendlyByteBuf data) {
            this(data.readVarInt(), data.readBoolean(), readBytes(data));
        }

        private static byte[] readBytes(RegistryFriendlyByteBuf data) {
            int length = data.readVarInt();
            if (length < 1 || length > MAX_BYTES) {
                throw new IllegalArgumentException("Invalid crafting report page size: " + length);
            }
            return decompress(data.readByteArray(MAX_BYTES * 2), length);
        }

        @Override
        public void writeToPacket(RegistryFriendlyByteBuf data) {
            compressed().writeToPacket(data);
        }

        public PacketWritable compressed() {
            var raw = Unpooled.wrappedBuffer(bytes);
            try {
                byte[] encoded = compress(raw);
                return data -> {
                    data.writeVarInt(offset);
                    data.writeBoolean(last);
                    data.writeVarInt(bytes.length);
                    data.writeByteArray(encoded);
                };
            } finally {
                raw.release();
            }
        }
    }

    private void writeRaw(RegistryFriendlyByteBuf data) {
        packetFields().forEachRemaining(field -> field.writeToPacket(data));
    }

    private Iterator<PacketWritable> packetFields() {
        return Iterators.concat(field(data -> data.writeVarInt(rootNodeId)), fields(nodes, MaterialNode::write),
            groups(patterns, PatternNode::packetFields), batches(edges, Edge::write), groups(cycleGroups, CycleGroup::packetFields),
            fields(fuzzyPlanningItemIds, (item, data) -> data.writeIdentifier(item)), field(summary::write));
    }

    private static Decoded readCompressed(RegistryFriendlyByteBuf data) {
        int expectedSize = data.readVarInt();
        if (expectedSize < 0 || expectedSize > MAX_UNCOMPRESSED_BYTES) {
            throw new IllegalArgumentException("Invalid uncompressed graph size: " + expectedSize);
        }
        byte[] compressed = data.readByteArray(MAX_COMPRESSED_BYTES);
        byte[] uncompressed = decompress(compressed, expectedSize);
        var raw = new RegistryFriendlyByteBuf(Unpooled.wrappedBuffer(uncompressed), data.registryAccess());
        try {
            Decoded result = readRaw(raw);
            if (raw.isReadable()) throw new IllegalArgumentException("Trailing bytes in crafting graph snapshot");
            return result;
        } finally {
            raw.release();
        }
    }

    private static byte[] compress(ByteBuf input) {
        try {
            var output = new ByteArrayOutputStream(Math.max(64, input.readableBytes() / 4));
            var deflater = new Deflater(Deflater.BEST_SPEED);
            try (var stream = new DeflaterOutputStream(output, deflater)) {
                input.readBytes(stream, input.readableBytes());
            } finally {
                deflater.end();
            }
            return output.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Failed to compress crafting graph snapshot", e);
        }
    }

    private static byte[] decompress(byte[] input, int expectedSize) {
        try (var stream = new InflaterInputStream(new ByteArrayInputStream(input));
                var output = new ByteArrayOutputStream(expectedSize)) {
            byte[] chunk = new byte[8192];
            int total = 0;
            for (int read; (read = stream.read(chunk)) >= 0;) {
                total += read;
                if (total > expectedSize || total > MAX_UNCOMPRESSED_BYTES) {
                    throw new IllegalArgumentException("Crafting graph expands beyond declared size");
                }
                output.write(chunk, 0, read);
            }
            if (total != expectedSize) {
                throw new IllegalArgumentException("Crafting graph size mismatch: expected " + expectedSize
                    + ", got " + total);
            }
            return output.toByteArray();
        } catch (IOException e) {
            throw new IllegalArgumentException("Failed to decompress crafting graph snapshot", e);
        }
    }

    private record Decoded(int rootNodeId, List<MaterialNode> nodes, List<PatternNode> patterns, List<Edge> edges,
            List<CycleGroup> cycleGroups, List<Identifier> fuzzyPlanningItemIds, Summary summary) {}

    public enum MaterialStatus { SATISFIED, CRAFTING, MISSING, UNSUPPORTED, CYCLE }
    public enum CandidateStatus { SELECTED, REJECTED, UNSUPPORTED }
    public enum EdgeKind { PATTERN_OUTPUT, PATTERN_INPUT, BYPRODUCT, CYCLE_INTERNAL }

    public record MaterialNode(int nodeId, AEKey key, long requested, long fromInventory, long toCraft, long missing,
            MaterialStatus status, String exactRequested, String exactFromInventory, String exactToCraft,
            String exactMissing, String exactConsumed, String exactProduced) {
        public MaterialNode(int nodeId, AEKey key, long requested, long fromInventory, long toCraft, long missing,
                MaterialStatus status) {
            this(nodeId, key, requested, fromInventory, toCraft, missing, status, Long.toString(requested),
                Long.toString(fromInventory), Long.toString(toCraft), Long.toString(missing), "0", "0");
        }
        public BigInteger requestedBigInteger() { return new BigInteger(exactRequested); }
        public BigInteger fromInventoryBigInteger() { return new BigInteger(exactFromInventory); }
        public BigInteger toCraftBigInteger() { return new BigInteger(exactToCraft); }
        public BigInteger missingBigInteger() { return new BigInteger(exactMissing); }
        public BigInteger consumedBigInteger() { return new BigInteger(exactConsumed); }
        public BigInteger producedBigInteger() { return new BigInteger(exactProduced); }
        private static MaterialNode read(RegistryFriendlyByteBuf data) {
            return new MaterialNode(data.readVarInt(), readKey(data), data.readVarLong(), data.readVarLong(),
                data.readVarLong(), data.readVarLong(), data.readEnum(MaterialStatus.class), data.readUtf(),
                data.readUtf(), data.readUtf(), data.readUtf(), data.readUtf(), data.readUtf());
        }

        private void write(RegistryFriendlyByteBuf data) {
            data.writeVarInt(nodeId);
            writeKey(data, key);
            data.writeVarLong(requested);
            data.writeVarLong(fromInventory);
            data.writeVarLong(toCraft);
            data.writeVarLong(missing);
            data.writeEnum(status);
            data.writeUtf(exactRequested);
            data.writeUtf(exactFromInventory);
            data.writeUtf(exactToCraft);
            data.writeUtf(exactMissing);
            data.writeUtf(exactConsumed);
            data.writeUtf(exactProduced);
        }
    }

    public record Relationship(int materialNodeId, PlannerAmount plannerAmount) {
        public Relationship(int materialNodeId, long amount) { this(materialNodeId, PlannerAmount.of(amount)); }
        public long amount() { return plannerAmount.longValueSaturated(); }
        private static Relationship read(RegistryFriendlyByteBuf data) {
            return new Relationship(data.readVarInt(), readAmount(data));
        }

        private void write(RegistryFriendlyByteBuf data) {
            data.writeVarInt(materialNodeId);
            writeAmount(data, plannerAmount);
        }
    }

    public record PatternNode(int patternNodeId, String displayIdentity, List<Relationship> inputs,
            List<Relationship> outputs,
            PlannerAmount plannerFiringCount, CandidateStatus status, @Nullable String rejectionReason, int componentId,
            @Nullable AEItemKey workstationIcon) {
        public PatternNode(int patternNodeId, String displayIdentity, List<Relationship> inputs,
                List<Relationship> outputs, PlannerAmount plannerFiringCount, CandidateStatus status,
                @Nullable String rejectionReason, int componentId) {
            this(patternNodeId, displayIdentity, inputs, outputs, plannerFiringCount, status, rejectionReason, componentId, null);
        }

        public PatternNode(int patternNodeId, String displayIdentity, List<Relationship> inputs,
                List<Relationship> outputs, long firingCount, CandidateStatus status,
                @Nullable String rejectionReason, int componentId) {
            this(patternNodeId, displayIdentity, inputs, outputs, PlannerAmount.of(firingCount), status,
                rejectionReason, componentId);
        }
        public long firingCount() { return plannerFiringCount.longValueSaturated(); }

        private static PatternNode read(RegistryFriendlyByteBuf data) {
            int id = data.readVarInt();
            String identity = data.readUtf();
            var inputs = readList(data, Relationship::read);
            var outputs = readList(data, Relationship::read);
            var count = readAmount(data);
            var status = data.readEnum(CandidateStatus.class);
            String rejection = readNullableString(data);
            int component = data.readVarInt();
            AEItemKey icon = null;
            if ((!(data instanceof PersistentBuffer persistent) || persistent.version >= 2) && data.readBoolean()) {
                if (data instanceof PersistentBuffer persistent) {
                    var tag = data.readNbt();
                    if (tag != null && ECOKeyFactory.fromTagGeneric(persistent.lookups, tag) instanceof AEItemKey item) icon = item;
                } else icon = AEItemKey.fromPacket(data);
            }
            return new PatternNode(id, identity, inputs, outputs, count, status, rejection, component, icon);
        }

        private Iterator<PacketWritable> packetFields() {
            return Iterators.concat(field(data -> {
                data.writeVarInt(patternNodeId);
                data.writeUtf(displayIdentity);
            }), fields(inputs, Relationship::write), fields(outputs, Relationship::write), field(data -> {
                writeAmount(data, plannerFiringCount);
                data.writeEnum(status);
                writeNullableString(data, rejectionReason);
                data.writeVarInt(componentId);
                data.writeBoolean(workstationIcon != null);
                if (workstationIcon != null) {
                    if (data instanceof PersistentBuffer persistent) data.writeNbt(cn.dancingsnow.neoecoae.crafting.ECOLegacyAENbt.writeKey(persistent.lookups, workstationIcon));
                    else workstationIcon.writeToPacket(data);
                }
            }));
        }
    }

    /** Edges use globally unique visual IDs: material IDs are non-negative and pattern IDs are encoded by clients. */
    public record Edge(int fromId, int toId, PlannerAmount plannerAmount, EdgeKind kind, boolean selected) {
        public Edge(int fromId, int toId, long amount, EdgeKind kind, boolean selected) {
            this(fromId, toId, PlannerAmount.of(amount), kind, selected);
        }
        public long amount() { return plannerAmount.longValueSaturated(); }
        private static Edge read(RegistryFriendlyByteBuf data) {
            return new Edge(data.readVarInt(), data.readVarInt(), readAmount(data), data.readEnum(EdgeKind.class),
                data.readBoolean());
        }

        private void write(RegistryFriendlyByteBuf data) {
            data.writeVarInt(fromId);
            data.writeVarInt(toId);
            writeAmount(data, plannerAmount);
            data.writeEnum(kind);
            data.writeBoolean(selected);
        }
    }

    public record KeyAmount(AEKey key, PlannerAmount plannerAmount) {
        public KeyAmount(AEKey key, long amount) { this(key, PlannerAmount.of(amount)); }
        public long amount() { return plannerAmount.longValueSaturated(); }
        private static KeyAmount read(RegistryFriendlyByteBuf data) {
            return new KeyAmount(readKey(data), readAmount(data));
        }

        private void write(RegistryFriendlyByteBuf data) {
            writeKey(data, key);
            writeAmount(data, plannerAmount);
        }
    }

    public record PatternAmount(int patternNodeId, PlannerAmount plannerAmount) {
        public PatternAmount(int patternNodeId, long amount) { this(patternNodeId, PlannerAmount.of(amount)); }
        public long amount() { return plannerAmount.longValueSaturated(); }
        private static PatternAmount read(RegistryFriendlyByteBuf data) {
            return new PatternAmount(data.readVarInt(), readAmount(data));
        }

        private void write(RegistryFriendlyByteBuf data) {
            data.writeVarInt(patternNodeId);
            writeAmount(data, plannerAmount);
        }
    }

    public record CycleGroup(int componentId, List<Integer> memberNodeIds, List<Edge> internalEdges, String status,
            List<KeyAmount> requiredOutputs, List<KeyAmount> externalInputs, List<KeyAmount> requiredSeed,
            List<PatternAmount> patternTimes, List<Integer> executionWitness, List<KeyAmount> singleNetOutputs,
            List<KeyAmount> totalNetOutputs, List<KeyAmount> availableAmounts,
            List<ExactKeyAmount> exactSingleNetOutputs, List<ExactKeyAmount> exactTotalNetOutputs,
            ExecutionCountKnowledge executionCountKnowledge, CycleSolveStatus solveStatus, Recursion recursion) {
        public boolean relevantToOrder() {
            return !status.equals("NOT_REQUIRED") || !requiredOutputs.isEmpty();
        }
        public CycleGroup(int componentId, List<Integer> memberNodeIds, List<Edge> internalEdges, String status,
                List<KeyAmount> requiredOutputs, List<KeyAmount> externalInputs, List<KeyAmount> requiredSeed,
                List<PatternAmount> patternTimes, List<Integer> executionWitness, List<KeyAmount> singleNetOutputs,
                List<KeyAmount> totalNetOutputs, List<KeyAmount> availableAmounts,
                List<ExactKeyAmount> exactSingleNetOutputs, List<ExactKeyAmount> exactTotalNetOutputs,
                ExecutionCountKnowledge executionCountKnowledge, CycleSolveStatus solveStatus) {
            this(componentId, memberNodeIds, internalEdges, status, requiredOutputs, externalInputs, requiredSeed,
                patternTimes, executionWitness, singleNetOutputs, totalNetOutputs, availableAmounts,
                exactSingleNetOutputs, exactTotalNetOutputs, executionCountKnowledge, solveStatus, Recursion.EMPTY);
        }
        /** Compatibility constructor for snapshots written before cycle net-output metadata was added. */
        public CycleGroup(int componentId, List<Integer> memberNodeIds, List<Edge> internalEdges, String status,
                List<KeyAmount> requiredOutputs, List<KeyAmount> externalInputs, List<KeyAmount> requiredSeed,
                List<PatternAmount> patternTimes, List<Integer> executionWitness) {
            this(componentId, memberNodeIds, internalEdges, status, requiredOutputs, externalInputs, requiredSeed,
                patternTimes, executionWitness, List.of(), List.of(), List.of(), List.of(), List.of(),
                ExecutionCountKnowledge.UNKNOWN, CycleSolveStatus.NOT_IMPLEMENTED);
        }

        public CycleGroup(int componentId, List<Integer> memberNodeIds, List<Edge> internalEdges, String status,
                List<KeyAmount> requiredOutputs, List<KeyAmount> externalInputs, List<KeyAmount> requiredSeed,
                List<PatternAmount> patternTimes, List<Integer> executionWitness, List<KeyAmount> singleNetOutputs,
                List<KeyAmount> totalNetOutputs, List<KeyAmount> availableAmounts) {
            this(componentId, memberNodeIds, internalEdges, status, requiredOutputs, externalInputs, requiredSeed,
                patternTimes, executionWitness, singleNetOutputs, totalNetOutputs, availableAmounts,
                exact(singleNetOutputs), exact(totalNetOutputs),
                totalNetOutputs.isEmpty() ? ExecutionCountKnowledge.UNKNOWN : ExecutionCountKnowledge.EXACT,
                CycleSolveStatus.NOT_IMPLEMENTED);
        }

        public CycleGroup {












        }

        private static CycleGroup read(RegistryFriendlyByteBuf data) {
            return new CycleGroup(data.readVarInt(), readIntList(data), readList(data, Edge::read), data.readUtf(),
                readList(data, KeyAmount::read), readList(data, KeyAmount::read), readList(data, KeyAmount::read),
                readList(data, PatternAmount::read), readIntList(data), readList(data, KeyAmount::read),
                readList(data, KeyAmount::read), readList(data, KeyAmount::read),
                readList(data, ExactKeyAmount::read), readList(data, ExactKeyAmount::read),
                data.readEnum(ExecutionCountKnowledge.class), data.readEnum(CycleSolveStatus.class), Recursion.read(data));
        }

        private Iterator<PacketWritable> packetFields() {
            return Iterators.concat(field(data -> data.writeVarInt(componentId)), integers(memberNodeIds),
                batches(internalEdges, Edge::write), field(data -> data.writeUtf(status)),
                fields(requiredOutputs, KeyAmount::write), fields(externalInputs, KeyAmount::write),
                fields(requiredSeed, KeyAmount::write), fields(patternTimes, PatternAmount::write), integers(executionWitness),
                fields(singleNetOutputs, KeyAmount::write), fields(totalNetOutputs, KeyAmount::write), fields(availableAmounts, KeyAmount::write),
                fields(exactSingleNetOutputs, ExactKeyAmount::write), fields(exactTotalNetOutputs, ExactKeyAmount::write),
                field(data -> { data.writeEnum(executionCountKnowledge); data.writeEnum(solveStatus); }), recursion.packetFields());
        }

        private static List<ExactKeyAmount> exact(List<KeyAmount> values) {
            return values.stream().map(value -> new ExactKeyAmount(value.key(), ExactCycleAmount.of(value.plannerAmount())))
                .toList();
        }
    }

    /** Bounded, exact checkpoints of the selected recipe order, including a conditional material-shortage plan. */
    public record Recursion(List<KeyAmount> initialInventory, List<RecursionLayer> layers, boolean complete) {
        public static final Recursion EMPTY = new Recursion(List.of(), List.of(), false);
        private static Recursion read(RegistryFriendlyByteBuf data) {
            return new Recursion(readList(data, KeyAmount::read), readList(data, RecursionLayer::read), data.readBoolean());
        }
        private Iterator<PacketWritable> packetFields() {
            return Iterators.concat(fields(initialInventory, KeyAmount::write), groups(layers, RecursionLayer::packetFields),
                field(data -> data.writeBoolean(complete)));
        }
    }

    public record RecursionLayer(List<KeyAmount> addedInputs, List<KeyAmount> inventory,
            List<PatternAmount> patternTimes, boolean folded) {
        private static RecursionLayer read(RegistryFriendlyByteBuf data) {
            return new RecursionLayer(readList(data, KeyAmount::read), readList(data, KeyAmount::read),
                readList(data, PatternAmount::read), data.readBoolean());
        }
        private Iterator<PacketWritable> packetFields() {
            return Iterators.concat(fields(addedInputs, KeyAmount::write), fields(inventory, KeyAmount::write),
                fields(patternTimes, PatternAmount::write), field(data -> data.writeBoolean(folded)));
        }
    }

    public record Summary(String planningStatus, int materialNodes, int patternNodes, int edges, int cycleGroups,
            long calculationNanos) {
        private static Summary read(RegistryFriendlyByteBuf data) {
            return new Summary(data.readUtf(), data.readVarInt(), data.readVarInt(), data.readVarInt(),
                data.readVarInt(), data.readVarLong());
        }

        private void write(RegistryFriendlyByteBuf data) {
            data.writeUtf(planningStatus);
            data.writeVarInt(materialNodes);
            data.writeVarInt(patternNodes);
            data.writeVarInt(edges);
            data.writeVarInt(cycleGroups);
            data.writeVarLong(calculationNanos);
        }
    }

    private static final class PersistentBuffer extends RegistryFriendlyByteBuf {
        private final HolderLookup.Provider lookups;
        private final int version;

        private PersistentBuffer(io.netty.buffer.ByteBuf buffer, HolderLookup.Provider lookups, int version) {
            super(buffer, RegistryAccess.EMPTY);
            this.lookups = lookups;
            this.version = version;
        }
    }

    static AEKey readKey(RegistryFriendlyByteBuf data) {
        if (!(data instanceof PersistentBuffer persistent)) return ECOKeyFactory.readKey(data);
        var tag = data.readNbt();
        var key = tag == null ? null : ECOKeyFactory.fromTagGeneric(persistent.lookups, tag);
        if (key == null) throw new IllegalArgumentException("Unavailable key in saved crafting graph");
        return key;
    }

    static void writeKey(RegistryFriendlyByteBuf data, AEKey key) {
        if (data instanceof PersistentBuffer persistent) data.writeNbt(cn.dancingsnow.neoecoae.crafting.ECOLegacyAENbt.writeKey(persistent.lookups, key));
        else AEKey.writeKey(data, key);
    }

    private interface Reader<T> { T read(RegistryFriendlyByteBuf data); }
    private interface Writer<T> { void write(T value, RegistryFriendlyByteBuf data); }

    private static PlannerAmount readAmount(RegistryFriendlyByteBuf data) {
        return data.readBoolean() ? PlannerAmount.of(data.readVarLong()) : PlannerAmount.parse(data.readUtf());
    }

    private static void writeAmount(RegistryFriendlyByteBuf data, PlannerAmount amount) {
        data.writeBoolean(amount.fitsLong());
        if (amount.fitsLong()) data.writeVarLong(amount.longValueExact());
        else data.writeUtf(amount.toString());
    }

    private static <T> List<T> readList(RegistryFriendlyByteBuf data, Reader<T> reader) {
        int size = data.readVarInt();
        if (size < 0 || size > 1_000_000) throw new IllegalArgumentException("Invalid graph list size: " + size);
        List<T> result = new ArrayList<>(size);
        for (int i = 0; i < size; i++) result.add(reader.read(data));
        return result;
    }

    private static Iterator<PacketWritable> field(PacketWritable field) {
        return Iterators.singletonIterator(field);
    }

    private static Iterator<PacketWritable> size(int count) {
        if (count > 1_000_000) throw new IllegalArgumentException("Invalid graph list size: " + count);
        return field(data -> data.writeVarInt(count));
    }

    private static <T> Iterator<PacketWritable> groups(List<T> values, Function<T, Iterator<PacketWritable>> fields) {
        return Iterators.concat(size(values.size()), Iterators.concat(Iterators.transform(values.iterator(), fields::apply)));
    }

    private static <T> Iterator<PacketWritable> fields(List<T> values, Writer<T> writer) {
        return Iterators.concat(size(values.size()), Iterators.transform(values.iterator(), value -> data -> writer.write(value, data)));
    }

    private static <T> Iterator<PacketWritable> batches(List<T> values, Writer<T> writer) {
        return Iterators.concat(size(values.size()), Iterators.transform(Iterators.partition(values.iterator(), 32),
            batch -> data -> { for (T value : batch) writer.write(value, data); }));
    }

    private static List<Integer> readIntList(RegistryFriendlyByteBuf data) {
        int size = data.readVarInt();
        if (size < 0 || size > 1_000_000) throw new IllegalArgumentException("Invalid graph integer list size");
        List<Integer> result = new ArrayList<>(size);
        for (int i = 0; i < size; i++) result.add(data.readVarInt());
        return result;
    }

    private static Iterator<PacketWritable> integers(List<Integer> values) {
        return batches(values, (value, data) -> data.writeVarInt(value));
    }

    private static @Nullable String readNullableString(RegistryFriendlyByteBuf data) {
        return data.readBoolean() ? data.readUtf() : null;
    }

    private static void writeNullableString(RegistryFriendlyByteBuf data, @Nullable String value) {
        data.writeBoolean(value != null);
        if (value != null) data.writeUtf(value);
    }
}
