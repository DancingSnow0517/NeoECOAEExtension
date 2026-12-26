package cn.dancingsnow.neoecoae.multiblock;

import java.util.Objects;
import net.minecraft.core.BlockPos;

/**
 * A resolved slot in controller-anchored local space inside a {@link StructureSpec}.
 */
public record StructureSlot<T>(
    BlockPos localPos,
    SlotRole role,
    SlotPredicate<T> rule,
    boolean controller
) {
    public StructureSlot {
        Objects.requireNonNull(localPos, "localPos");
        Objects.requireNonNull(role, "role");
        Objects.requireNonNull(rule, "rule");
        localPos = localPos.immutable();
    }
}
