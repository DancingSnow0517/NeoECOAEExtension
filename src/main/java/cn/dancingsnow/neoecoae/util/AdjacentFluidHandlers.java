package cn.dancingsnow.neoecoae.util;

import java.util.EnumMap;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.capabilities.BlockCapabilityCache;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import org.jspecify.annotations.Nullable;

/**
 * Per-side {@link BlockCapabilityCache} wrapper for adjacent {@link Capabilities.Fluid#BLOCK} handlers.
 *
 * <p>Faces whose cached capability resolves to {@code null} are cleared from {@link #candidateFaces(ServerLevel)}
 * until NeoForge fires the invalidation callback, allowing owning {@code IGridTickable} devices to sleep with
 * zero per-tick overhead and wake immediately when an adjacent fluid handler (e.g. ME Interface, pipe, or tank)
 * appears or changes.
 */
public final class AdjacentFluidHandlers {
    private static final Direction[] FACES = Direction.values();
    private static final int ALL_FACES = (1 << FACES.length) - 1;

    private final EnumMap<Direction, Side> sides = new EnumMap<>(Direction.class);
    private final BooleanSupplier validSupplier;
    private final Runnable onCandidateChanged;
    private @Nullable ServerLevel level;
    private int candidateFaces = ALL_FACES;

    public AdjacentFluidHandlers(BooleanSupplier validSupplier, Runnable onCandidateChanged) {
        this.validSupplier = validSupplier;
        this.onCandidateChanged = onCandidateChanged;
    }

    public int candidateFaces(ServerLevel level) {
        if (this.level != level) {
            this.level = level;
            this.sides.clear();
            this.candidateFaces = ALL_FACES;
        }
        return candidateFaces;
    }

    public boolean hasExternalCandidates(ServerLevel level, int internalFaceMask) {
        return (candidateFaces(level) & ~internalFaceMask) != 0;
    }

    public static Direction firstFace(int faces) {
        return FACES[Integer.numberOfTrailingZeros(faces)];
    }

    public static int mask(Iterable<Direction> directions) {
        int mask = 0;
        for (Direction direction : directions) {
            mask |= 1 << direction.ordinal();
        }
        return mask;
    }

    public @Nullable ResourceHandler<FluidResource> get(ServerLevel level, BlockPos origin, Direction direction) {
        if (this.level != level) {
            this.level = level;
            this.sides.clear();
            this.candidateFaces = ALL_FACES;
        }
        Side side = sides.computeIfAbsent(direction, face -> new Side(level, origin, face));
        if (side.dirty) {
            side.handler = side.cache.getCapability();
            side.dirty = false;
            if (side.handler == null) {
                candidateFaces &= ~(1 << direction.ordinal());
            }
        }
        return side.handler;
    }

    private final class Side {
        private final BlockCapabilityCache<ResourceHandler<FluidResource>, @Nullable Direction> cache;
        private boolean dirty = true;
        private @Nullable ResourceHandler<FluidResource> handler;

        private Side(ServerLevel level, BlockPos origin, Direction direction) {
            this.cache = BlockCapabilityCache.create(
                Capabilities.Fluid.BLOCK,
                level,
                origin.relative(direction),
                direction.getOpposite(),
                () -> AdjacentFluidHandlers.this.level == level && validSupplier.getAsBoolean(),
                () -> {
                    this.handler = null;
                    this.dirty = true;
                    candidateFaces |= 1 << direction.ordinal();
                    onCandidateChanged.run();
                }
            );
        }
    }
}
