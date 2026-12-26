package cn.dancingsnow.neoecoae.integration.ae2;

import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import java.util.IdentityHashMap;
import java.util.function.UnaryOperator;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;
import org.jetbrains.annotations.Nullable;

/** Reservations for one simulated provider side, including external handlers reached through storage buses. */
public final class ECOItemSlotSimulation implements AutoCloseable {
    private static final ThreadLocal<ECOItemSlotSimulation> ACTIVE = new ThreadLocal<>();

    private final ECOItemSlotSimulation previous = ACTIVE.get();
    private final IdentityHashMap<IItemHandler, Int2ObjectOpenHashMap<ItemStack>> reservations = new IdentityHashMap<>();
    private boolean sharedSlot;

    ECOItemSlotSimulation() {
        ACTIVE.set(this);
    }

    public static @Nullable ECOItemSlotSimulation current() {
        return ACTIVE.get();
    }

    boolean encounteredSharedSlot() {
        return sharedSlot;
    }

    @Override
    public void close() {
        if (previous == null) {
            ACTIVE.remove();
        } else {
            ACTIVE.set(previous);
        }
    }

    public ItemStack insert(
            IItemHandler handler,
            int slot,
            ItemStack offered,
            UnaryOperator<ItemStack> simulate
    ) {
        var slots = reservations.computeIfAbsent(handler, ignored -> new Int2ObjectOpenHashMap<>());
        var reserved = slots.get(slot);
        if (reserved == null) {
            var remainder = simulate.apply(offered);
            int accepted = offered.getCount() - remainder.getCount();
            if (accepted > 0) {
                slots.put(slot, offered.copyWithCount(accepted));
            }
            return remainder;
        }

        sharedSlot = true;
        if (!ItemStack.isSameItemSameComponents(reserved, offered)) {
            return offered;
        }

        // The real handler still sees its initial contents. Probe the cumulative demand and charge only the delta.
        int prior = reserved.getCount();
        int additional = Math.min(offered.getCount(), Integer.MAX_VALUE - prior);
        if (additional == 0) {
            return offered;
        }

        var combined = offered.copyWithCount(prior + additional);
        var remainder = simulate.apply(combined);
        int accepted = additional - remainder.getCount();
        if (accepted <= 0) {
            return offered;
        }

        reserved.grow(accepted);
        return offered.copyWithCount(offered.getCount() - accepted);
    }
}
