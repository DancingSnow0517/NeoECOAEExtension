package cn.dancingsnow.neoecoae.integration.ae2;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;
import org.jetbrains.annotations.Nullable;

/** Holds the accepted prefix for each external item handler reached on one provider side. */
public final class ECOItemSlotSimulation implements AutoCloseable {
    private static final ThreadLocal<ECOItemSlotSimulation> ACTIVE = new ThreadLocal<>();

    private final ECOItemSlotSimulation previous = ACTIVE.get();
    private final IdentityHashMap<ResourceHandler<ItemResource>, List<Reservation>> reservations = new IdentityHashMap<>();
    private boolean sharedHandler;

    ECOItemSlotSimulation() {
        ACTIVE.set(this);
    }

    public static @Nullable ECOItemSlotSimulation current() {
        return ACTIVE.get();
    }

    boolean encounteredSharedHandler() {
        return sharedHandler;
    }

    // AE2 opens and rolls back a separate transaction for each input. Replay earlier insertions
    // inside the current simulation so the handler itself chooses slots and enforces its limits.
    public boolean replay(ResourceHandler<ItemResource> handler, TransactionContext transaction) {
        var previousInputs = reservations.get(handler);
        if (previousInputs == null) {
            return true;
        }

        sharedHandler = true;
        for (var input : previousInputs) {
            if (handler.insert(input.item(), input.amount(), transaction) != input.amount()) {
                return false;
            }
        }
        return true;
    }

    public void reserve(ResourceHandler<ItemResource> handler, ItemResource item, int accepted) {
        if (accepted > 0) {
            reservations.computeIfAbsent(handler, ignored -> new ArrayList<>()).add(new Reservation(item, accepted));
        }
    }

    @Override
    public void close() {
        if (previous == null) {
            ACTIVE.remove();
        } else {
            ACTIVE.set(previous);
        }
    }

    private record Reservation(ItemResource item, int amount) {}
}
