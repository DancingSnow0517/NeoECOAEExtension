package cn.dancingsnow.neoecoae.client.multiblock;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.gizmos.DrawableGizmoPrimitives;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.CuboidGizmo;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;

/**
 * Strictly client-side world highlight store for multiblock build conflict positions.
 *
 * <p>Entries are scoped by dimension, skipped when farther than {@link #MAX_RENDER_DISTANCE} blocks from the
 * camera, fade smoothly during the final {@link #FADE_WINDOW_MILLIS} ms, and are automatically pruned once
 * expired or on disconnect.
 */
public final class ClientConflictHighlighter {
    public static final long DEFAULT_TTL_MILLIS = 12_000L;
    public static final long FADE_WINDOW_MILLIS = 2_000L;
    public static final double MAX_RENDER_DISTANCE = 64.0D;
    public static final double MAX_RENDER_DISTANCE_SQ = MAX_RENDER_DISTANCE * MAX_RENDER_DISTANCE;
    public static final int MAX_ENTRIES = 256;

    public static final int CONFLICT_OUTLINE_ARGB = 0xF0FF3B30;
    public static final int CONFLICT_FILL_ARGB = 0x38FF3B30;
    public static final int UNLOADED_OUTLINE_ARGB = 0xF0FFAA00;
    public static final int UNLOADED_FILL_ARGB = 0x30FFAA00;

    private static final float STROKE_WIDTH = 2.5F;
    private static final double BOX_INFLATE = 0.004D;

    private static final Map<BlockPos, Entry> ENTRIES = new LinkedHashMap<>();

    public record Entry(
        ResourceKey<Level> dimension,
        BlockPos pos,
        long expiresAtMillis,
        int outlineArgb,
        int fillArgb
    ) {
        public boolean isExpired(long nowMillis) {
            return nowMillis >= expiresAtMillis;
        }

        public float fadeAlpha(long nowMillis) {
            long remaining = expiresAtMillis - nowMillis;
            if (remaining <= 0L) {
                return 0.0F;
            }
            if (remaining >= FADE_WINDOW_MILLIS) {
                return 1.0F;
            }
            return (float) remaining / (float) FADE_WINDOW_MILLIS;
        }
    }

    private ClientConflictHighlighter() {
    }

    public static void highlight(
        ResourceKey<Level> dimension,
        Collection<BlockPos> conflicts,
        Collection<BlockPos> unloaded
    ) {
        highlightAt(dimension, conflicts, unloaded, System.currentTimeMillis(), DEFAULT_TTL_MILLIS);
    }

    static synchronized void highlightAt(
        ResourceKey<Level> dimension,
        Collection<BlockPos> conflicts,
        Collection<BlockPos> unloaded,
        long nowMillis,
        long ttlMillis
    ) {
        ENTRIES.clear();
        long expiresAt = nowMillis + Math.max(1L, ttlMillis);
        for (BlockPos pos : conflicts) {
            if (ENTRIES.size() >= MAX_ENTRIES) {
                break;
            }
            BlockPos immutable = pos.immutable();
            ENTRIES.put(immutable, new Entry(dimension, immutable, expiresAt, CONFLICT_OUTLINE_ARGB, CONFLICT_FILL_ARGB));
        }
        for (BlockPos pos : unloaded) {
            if (ENTRIES.size() >= MAX_ENTRIES) {
                break;
            }
            BlockPos immutable = pos.immutable();
            ENTRIES.putIfAbsent(
                immutable,
                new Entry(dimension, immutable, expiresAt, UNLOADED_OUTLINE_ARGB, UNLOADED_FILL_ARGB)
            );
        }
    }

    public static synchronized void clear() {
        ENTRIES.clear();
    }

    static synchronized void pruneExpired(long nowMillis) {
        if (ENTRIES.isEmpty()) {
            return;
        }
        Iterator<Entry> it = ENTRIES.values().iterator();
        while (it.hasNext()) {
            if (it.next().isExpired(nowMillis)) {
                it.remove();
            }
        }
    }

    static synchronized List<Entry> visibleEntries(
        ResourceKey<Level> dimension,
        double camX,
        double camY,
        double camZ,
        long nowMillis
    ) {
        pruneExpired(nowMillis);
        if (ENTRIES.isEmpty()) {
            return List.of();
        }
        List<Entry> visible = new ArrayList<>(ENTRIES.size());
        for (Entry entry : ENTRIES.values()) {
            if (!entry.dimension().equals(dimension)) {
                continue;
            }
            if (isWithinRenderDistance(entry.pos(), camX, camY, camZ)) {
                visible.add(entry);
            }
        }
        return visible;
    }

    static synchronized int activeCount() {
        return ENTRIES.size();
    }

    public static boolean isWithinRenderDistance(BlockPos pos, double camX, double camY, double camZ) {
        double dx = (pos.getX() + 0.5D) - camX;
        double dy = (pos.getY() + 0.5D) - camY;
        double dz = (pos.getZ() + 0.5D) - camZ;
        return dx * dx + dy * dy + dz * dz <= MAX_RENDER_DISTANCE_SQ;
    }

    public static void onClientTick(ClientTickEvent.Post event) {
        pruneExpired(System.currentTimeMillis());
    }

    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        clear();
    }

    public static void onSubmitCustomGeometry(SubmitCustomGeometryEvent event) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            return;
        }
        long now = System.currentTimeMillis();
        Vec3 cam = event.getLevelRenderState().cameraRenderState.pos;
        List<Entry> visible = visibleEntries(level.dimension(), cam.x, cam.y, cam.z, now);
        if (visible.isEmpty()) {
            return;
        }

        float pulse = 0.80F + 0.20F * (float) Math.sin((now % 1600L) * (Math.PI * 2.0D / 1600.0D));
        DrawableGizmoPrimitives primitives = new DrawableGizmoPrimitives();
        for (Entry entry : visible) {
            float alpha = entry.fadeAlpha(now) * pulse;
            if (alpha <= 0.01F) {
                continue;
            }
            AABB box = new AABB(entry.pos()).inflate(BOX_INFLATE);
            GizmoStyle style = GizmoStyle.strokeAndFill(entry.outlineArgb(), STROKE_WIDTH, entry.fillArgb());
            new CuboidGizmo(box, style, false).emit(primitives, alpha);
        }
        if (!primitives.isEmpty()) {
            primitives.submit(event.getSubmitNodeCollector(), event.getLevelRenderState().cameraRenderState, true);
        }
    }
}
