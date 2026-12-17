package cn.dancingsnow.neoecoae.blocks.entity.crafting;

import appeng.api.config.Actionable;
import appeng.api.networking.energy.IEnergySource;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEFluidKey;
import appeng.api.storage.MEStorage;
import appeng.api.storage.StorageHelper;
import cn.dancingsnow.neoecoae.util.ECOLongFluidResourceHandler;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import org.jetbrains.annotations.Nullable;

/** Reconcile a configured stock target once per second, following GTM's ME input hatch model. */
final class FluidHatchNetworkPull {
    private FluidHatchNetworkPull() {}

    static void sync(ECOLongFluidResourceHandler storage, @Nullable AEFluidKey selected, long target,
        MEStorage network, IEnergySource energy, IActionSource source) {
        if (target < 0) return;
        long stored = storage.getAmountAsLong(0);
        if (stored > 0) {
            var resource = storage.getResource(0);
            AEFluidKey current = AEFluidKey.of(resource);
            long excess = !current.equals(selected) ? stored : Math.max(0, stored - target);
            if (excess > 0) {
                long returned = network.insert(current, excess, Actionable.MODULATE, source);
                if (returned == 0) return;
                try (var transaction = Transaction.openRoot()) {
                    if (returned < 0 || returned > excess || storage.extractLong(resource, returned, transaction) != returned) {
                        throw new IllegalStateException("Cannot reconcile AE2 fluid return: " + returned + " of " + excess);
                    }
                    transaction.commit();
                }
                if (returned < excess) return;
            }
        }
        if (selected == null) return;
        var resource = selected.toResource();
        stored = storage.getAmountAsLong(0);
        if (stored > 0 && !storage.getResource(0).equals(resource)) return;
        long request = Math.min(target, storage.getCapacityAsLong(0, resource)) - stored;
        if (request <= 0) return;
        long extracted = StorageHelper.poweredExtraction(energy, network, selected, request, source);
        if (extracted == 0) return;
        try (var transaction = Transaction.openRoot()) {
            if (extracted < 0 || extracted > request || storage.insertLong(resource, extracted, transaction) != extracted) {
                throw new IllegalStateException("Cannot reconcile AE2 fluid extraction: " + extracted + " of " + request);
            }
            transaction.commit();
        }
    }
}
