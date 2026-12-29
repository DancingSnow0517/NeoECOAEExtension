package cn.dancingsnow.neoecoae.multiblock.world;

import appeng.api.networking.GridHelper;
import appeng.api.networking.IGridConnection;
import appeng.api.networking.IGridNode;
import appeng.me.helpers.IGridConnectedBlockEntity;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.jspecify.annotations.Nullable;

/**
 * Idempotent manager for non-in-world internal {@link IGridConnection}s between a multiblock
 * controller node and all loaded member nodes.
 *
 * <p>Uses AE2's own {@link IGridNode#getConnections()} as the single source of truth so repeated
 * calls (e.g. controller {@code onReady()}, member {@code onReady()}, chunk reloads) add missing
 * links and prune stale links without destroying valid links or causing grid split/repath churn.</p>
 */
public final class MultiblockGridLinks {
    private MultiblockGridLinks() {
    }

    /**
     * Synchronizes internal grid links between {@code controllerNode} and every loaded
     * {@link IGridConnectedBlockEntity} member in {@code members}.
     *
     * @return {@code true} if any internal connection was created or destroyed
     */
    public static boolean syncInternalLinks(
        ServerLevel level,
        BlockPos controllerPos,
        @Nullable IGridNode controllerNode,
        Set<BlockPos> members
    ) {
        if (controllerNode == null) {
            return false;
        }

        Set<IGridNode> desiredPeers = Collections.newSetFromMap(new IdentityHashMap<>(members.size()));
        for (BlockPos memberPos : members) {
            if (memberPos.equals(controllerPos) || !level.isLoaded(memberPos)) {
                continue;
            }
            if (level.getBlockEntity(memberPos) instanceof IGridConnectedBlockEntity connected) {
                IGridNode peerNode = connected.getMainNode().getNode();
                if (peerNode != null && peerNode != controllerNode) {
                    desiredPeers.add(peerNode);
                }
            }
        }

        return syncInternalLinks(controllerNode, desiredPeers);
    }

    /**
     * Pure node-level reconciliation helper.
     *
     * @return {@code true} if any internal connection was created or destroyed
     */
    public static boolean syncInternalLinks(@Nullable IGridNode controllerNode, Set<IGridNode> desiredPeers) {
        return syncInternalLinks(controllerNode, desiredPeers, GridHelper::createConnection);
    }

    static boolean syncInternalLinks(
        @Nullable IGridNode controllerNode,
        Set<IGridNode> desiredPeers,
        BiConsumer<IGridNode, IGridNode> connector
    ) {
        if (controllerNode == null) {
            return false;
        }

        boolean changed = false;

        // Prune stale internal connections no longer belonging to the formed member set.
        for (IGridConnection conn : List.copyOf(controllerNode.getConnections())) {
            if (!conn.isInWorld() && !desiredPeers.contains(conn.getOtherSide(controllerNode))) {
                conn.destroy();
                changed = true;
            }
        }

        // Create missing internal connections idempotently.
        for (IGridNode peer : desiredPeers) {
            if (peer == null || peer == controllerNode) {
                continue;
            }
            if (!hasConnectionBetween(controllerNode, peer)) {
                try {
                    connector.accept(controllerNode, peer);
                    changed = true;
                } catch (IllegalStateException ignored) {
                    // Already connected directly.
                }
            }
        }

        return changed;
    }

    /**
     * Destroys all non-in-world internal connections attached to {@code controllerNode}.
     */
    public static void clearInternalLinks(@Nullable IGridNode controllerNode) {
        if (controllerNode == null) {
            return;
        }
        for (IGridConnection conn : List.copyOf(controllerNode.getConnections())) {
            if (!conn.isInWorld()) {
                conn.destroy();
            }
        }
    }

    private static boolean hasConnectionBetween(IGridNode a, IGridNode b) {
        for (IGridConnection conn : a.getConnections()) {
            if (conn.getOtherSide(a) == b) {
                return true;
            }
        }
        return false;
    }
}
