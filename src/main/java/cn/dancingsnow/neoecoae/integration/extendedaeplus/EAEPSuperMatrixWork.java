package cn.dancingsnow.neoecoae.integration.extendedaeplus;

import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.blockentity.crafting.IMolecularAssemblerSupportedPattern;
import cn.dancingsnow.neoecoae.integration.ae2.keyreuse.ECOKeyFactory;
import com.extendedae_plus.content.matrix.supermatrix.SuperAssemblerMatrixBlockEntity;
import com.extendedae_plus.content.matrix.supermatrix.SuperAssemblerMatrixCluster;
import it.unimi.dsi.fastutil.objects.Object2LongLinkedOpenHashMap;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/** Disk representation of EAEP's own queue. Restoration never calls pushPattern or inserts outputs. */
public final class EAEPSuperMatrixWork {
    private EAEPSuperMatrixWork() {}

    public interface Pending {
        boolean neoecoae$hasPendingWork();

        long neoecoae$concurrentWork();
    }

    public interface Owner {
        boolean neoecoae$hasParkedWork();
    }

    public interface ToolThread {
        @Nullable
        List<GenericStack> neoecoae$completion();

        void neoecoae$setCompletion(List<GenericStack> completion);
    }

    static long freeToolSlots(SuperAssemblerMatrixCluster cluster) {
        return Math.max(
                0L,
                cluster.getStats().parallelBudget()
                        - ((Pending) cluster).neoecoae$concurrentWork());
    }

    static boolean enqueueToolBatch(
            SuperAssemblerMatrixCluster cluster,
            IMolecularAssemblerSupportedPattern pattern,
            ItemStack[] grid,
            long count,
            List<GenericStack> completion) {
        try {
            var task = THREAD.newInstance(pattern, grid, count);
            ((ToolThread) task).neoecoae$setCompletion(completion);
            var work = new Work(cluster);
            work.threads.add(
                    task); // The native thread now owns this batch, even if waking the grid fails.
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException(failure);
        }
        try {
            markDirty(cluster.getCore());
            cluster.getCore().wakeCoreNode();
        } catch (RuntimeException failure) {
            throw new cn.dancingsnow.neoecoae.api.me.provider.ECOIndeterminateBatchException(
                    "EAEP tool batch queued", failure);
        }
        return true;
    }

    public static boolean finishToolBatch(SuperAssemblerMatrixCluster cluster, Object task) {
        var completion = ((ToolThread) task).neoecoae$completion();
        if (completion == null) throw new IllegalArgumentException("Not a counted tool thread");
        try {
            var buffer = new Work(cluster).buffer;
            for (var item : completion)
                if (buffer.getLong(item.what()) > Long.MAX_VALUE - item.amount()) return false;
            for (var item : completion) buffer.addTo(item.what(), item.amount());
            return true;
        } catch (IllegalAccessException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    // These are private addon classes, not Minecraft names. Only load for the verified 1.6.3/1.6.4 layout.
    private static final Class<?> CLUSTER = SuperAssemblerMatrixCluster.class;
    private static final Field QUEUE = field(CLUSTER, "batchQueue"), ACTIVE = field(CLUSTER, "activeBatch"),
        THREADS = field(CLUSTER, "fallbackThreads"), BUFFER = field(CLUSTER, "outputBuffer");
    private static final Constructor<?> TASK = constructor("BatchTask", AEItemKey.class, AEKey.class, long.class, long.class);
    private static final Constructor<?> PLAN = constructor("BatchPlan", AEKey.class, long.class, long.class, int.class);
    private static final Constructor<?> THREAD = constructor("VirtualThreadTask", IMolecularAssemblerSupportedPattern.class,
        ItemStack[].class, long.class);
    private static final Field TASK_KEY = field(TASK.getDeclaringClass(), "outputKey"), TASK_AMOUNT = field(TASK.getDeclaringClass(), "outputAmount"),
        PENDING = field(TASK.getDeclaringClass(), "pending");
    private static final Field PLAN_KEY = field(PLAN.getDeclaringClass(), "outputKey"), PLAN_AMOUNT = field(PLAN.getDeclaringClass(), "outputAmount"),
        SIZE = field(PLAN.getDeclaringClass(), "batchSize"), PROGRESS = field(PLAN.getDeclaringClass(), "progress");
    private static final Field PATTERN = field(THREAD.getDeclaringClass(), "pattern"), GRID = field(THREAD.getDeclaringClass(), "grid"),
        COPIES = field(THREAD.getDeclaringClass(), "amount"), THREAD_PROGRESS = field(THREAD.getDeclaringClass(), "progress");

    @SuppressWarnings("unchecked")
    private record Work(Map<AEItemKey, Object> queue, List<Object> threads, Object2LongLinkedOpenHashMap<AEKey> buffer) {
        Work(SuperAssemblerMatrixCluster cluster) throws IllegalAccessException {
            this((Map<AEItemKey, Object>) QUEUE.get(cluster), (List<Object>) THREADS.get(cluster),
                (Object2LongLinkedOpenHashMap<AEKey>) BUFFER.get(cluster));
        }
        boolean empty() { return queue.isEmpty() && threads.isEmpty() && buffer.isEmpty(); }
    }

    public static void markDirty(@Nullable SuperAssemblerMatrixBlockEntity core) {
        if (core != null && core.getLevel() instanceof ServerLevel level) {
            var pos = core.getBlockPos();
            // Level.blockEntityChanged does a loading chunk lookup. Renewing that ticket every work tick
            // prevents a busy unattended matrix from unloading at all.
            var chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
            if (chunk != null) chunk.setUnsaved(true);
        }
    }

    @Nullable
    public static CompoundTag save(SuperAssemblerMatrixCluster cluster) {
        try {
            var work = new Work(cluster);
            var active = ACTIVE.get(cluster);
            if (active == null && work.empty()) return null;
            var tag = new CompoundTag();
            tag.putInt("version", 1);
            var queue = new ListTag();
            for (var e : work.queue.entrySet()) {
                var task = e.getValue();
                var row = output(task, TASK_KEY, TASK_AMOUNT);
                row.put("pattern", e.getKey().toTag());
                row.putLong("copies", PENDING.getLong(task));
                queue.add(row);
            }
            tag.put("queue", queue);
            if (active != null) {
                var row = output(active, PLAN_KEY, PLAN_AMOUNT);
                row.putLong("copies", SIZE.getLong(active));
                row.putInt("progress", PROGRESS.getInt(active));
                tag.put("active", row);
            }
            var threads = new ListTag();
            for (var task : work.threads) {
                var row = new CompoundTag();
                row.put("pattern", ((IMolecularAssemblerSupportedPattern) PATTERN.get(task)).getDefinition().toTag());
                var slots = new ListTag();
                for (var stack : (ItemStack[]) GRID.get(task)) {
                    slots.add(stack.isEmpty() ? new CompoundTag() : stack.save(new CompoundTag()));
                }
                row.put("grid", slots);
                row.putLong("copies", COPIES.getLong(task));
                row.putInt("progress", THREAD_PROGRESS.getInt(task));
                var completion = ((ToolThread) task).neoecoae$completion();
                if (completion != null) {
                    tag.putInt(
                            "version",
                            2); // A downgrade must park, not replay as a linear EAEP thread.
                    var totals = new ListTag();
                    for (var item : completion) totals.add(GenericStack.writeTag(item));
                    row.put("settledOutputs", totals);
                }
                threads.add(row);
            }
            tag.put("threads", threads);
            var buffer = new ListTag();
            for (var e : work.buffer.object2LongEntrySet()) {
                buffer.add(GenericStack.writeTag(new GenericStack(e.getKey(), e.getLongValue())));
            }
            tag.put("buffer", buffer);
            return tag;
        } catch (IllegalAccessException impossible) {
            throw new IllegalStateException("Cannot snapshot EAEP matrix", impossible);
        }
    }

    /** Decode fully before publishing to a new cluster. A missing recipe/key leaves the original NBT parked. */
    public static void restore(SuperAssemblerMatrixCluster cluster, CompoundTag tag, Level level) throws ReflectiveOperationException {
        if (tag.getInt("version") != 1 && tag.getInt("version") != 2)
            throw new IllegalArgumentException("Unknown matrix work format");
        var live = new Work(cluster);
        if (!live.empty() || ACTIVE.get(cluster) != null) throw new IllegalStateException("Matrix already owns work");
        var decoded = new Work(new LinkedHashMap<>(), new ArrayList<>(), new Object2LongLinkedOpenHashMap<>());
        for (var entry : rows(tag, "queue")) {
            var row = (CompoundTag) entry;
            var definition = definition(row);
            var output = stack(row);
            var task = TASK.newInstance(definition, output.what(), output.amount(), copies(row));
            if (decoded.queue.putIfAbsent(definition, task) != null) throw new IllegalArgumentException("Duplicate matrix task");
        }
        Object active = null;
        if (tag.contains("active")) {
            var row = tag.getCompound("active");
            var output = stack(row);
            active = PLAN.newInstance(output.what(), output.amount(), copies(row), row.getInt("progress"));
        }
        for (var entry : rows(tag, "threads")) {
            var row = (CompoundTag) entry;
            // EAEP's finishing method uses only assemble/getRemainingItems on the single consumed grid.
            // Strict/scaled wrappers delegate both; their multiplicity is already in the native thread's amount.
            if (!(PatternDetailsHelper.decodePattern(definition(row), level) instanceof IMolecularAssemblerSupportedPattern pattern)) {
                throw new IllegalArgumentException("Unavailable molecular pattern in matrix thread");
            }
            var slots = rows(row, "grid");
            if (slots.size() != 9) throw new IllegalArgumentException("Invalid matrix crafting grid");
            var grid = new ItemStack[9];
            for (int i = 0; i < grid.length; i++) {
                var slot = slots.getCompound(i);
                grid[i] = slot.isEmpty() ? ItemStack.EMPTY : ItemStack.of(slot);
                if (!slot.isEmpty() && grid[i].isEmpty()) throw new IllegalArgumentException("Unavailable matrix ingredient");
            }
            var task = THREAD.newInstance(pattern, grid, copies(row));
            THREAD_PROGRESS.setInt(task, row.getInt("progress"));
            if (row.contains("settledOutputs")) {
                var totals = new ArrayList<GenericStack>();
                var keys = new java.util.HashSet<AEKey>();
                for (var e : rows(row, "settledOutputs")) {
                    var item = stack((CompoundTag) e);
                    if (!keys.add(item.what())) throw new IllegalArgumentException("Duplicate counted tool output");
                    totals.add(item);
                }
                if (totals.isEmpty()) throw new IllegalArgumentException("Empty tool completion");
                ((ToolThread) task).neoecoae$setCompletion(totals);
            }
            decoded.threads.add(task);
        }
        for (var entry : rows(tag, "buffer")) {
            var stack = stack((CompoundTag) entry);
            if (decoded.buffer.put(stack.what(), stack.amount()) != 0) throw new IllegalArgumentException("Duplicate buffered key");
        }
        ACTIVE.set(cluster, active);
        live.queue.putAll(decoded.queue);
        live.threads.addAll(decoded.threads);
        live.buffer.putAll(decoded.buffer);
    }

    private static ListTag rows(CompoundTag tag, String name) {
        if (!(tag.get(name) instanceof ListTag list) || !list.isEmpty() && list.getElementType() != Tag.TAG_COMPOUND) {
            throw new IllegalArgumentException("Invalid matrix " + name);
        }
        return list;
    }

    private static AEItemKey definition(CompoundTag row) {
        var key = ECOKeyFactory.itemFromTag(row.getCompound("pattern"));
        if (key == null) throw new IllegalArgumentException("Unavailable matrix pattern key");
        return key;
    }

    private static long copies(CompoundTag row) {
        long count = row.getLong("copies");
        if (count <= 0) throw new IllegalArgumentException("Invalid matrix work count");
        return count;
    }

    private static GenericStack stack(CompoundTag row) {
        var stack = ECOKeyFactory.readTag(row);
        if (stack == null || stack.amount() <= 0) throw new IllegalArgumentException("Invalid matrix output");
        return stack;
    }

    private static CompoundTag output(Object task, Field key, Field amount) throws IllegalAccessException {
        return GenericStack.writeTag(new GenericStack((AEKey) key.get(task), amount.getLong(task)));
    }

    private static Field field(Class<?> type, String name) {
        try {
            var field = type.getDeclaredField(name);
            field.setAccessible(true);
            return field;
        } catch (ReflectiveOperationException error) { throw new ExceptionInInitializerError(error); }
    }

    private static Constructor<?> constructor(String name, Class<?>... parameters) {
        try {
            var type = Class.forName(CLUSTER.getName() + "$" + name, false, CLUSTER.getClassLoader());
            var ctor = type.getDeclaredConstructor(parameters);
            ctor.setAccessible(true);
            return ctor;
        } catch (ReflectiveOperationException error) { throw new ExceptionInInitializerError(error); }
    }
}
