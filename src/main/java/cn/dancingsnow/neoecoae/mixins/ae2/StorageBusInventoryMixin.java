package cn.dancingsnow.neoecoae.mixins.ae2;

import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.MEStorage;
import appeng.me.storage.MEInventoryHandler;
import cn.dancingsnow.neoecoae.util.StorageBusTransferFilter;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Excludes AE2 ME Storage Bus wrappers from ECO Storage Interface transfers while
 * {@link StorageBusTransferFilter#isActive()} is set on the current thread.
 */
@Mixin(targets = "appeng.parts.storagebus.StorageBusPart$StorageBusInventory", remap = false)
public abstract class StorageBusInventoryMixin extends MEInventoryHandler
    implements StorageBusTransferFilter.StorageBusInventory {
    protected StorageBusInventoryMixin(MEStorage inventory) {
        super(inventory);
    }

    @Override
    public long insert(AEKey key, long amount, Actionable mode, IActionSource source) {
        return StorageBusTransferFilter.isActive() ? 0L : super.insert(key, amount, mode, source);
    }

    @Override
    public long extract(AEKey key, long amount, Actionable mode, IActionSource source) {
        return StorageBusTransferFilter.isActive() ? 0L : super.extract(key, amount, mode, source);
    }

    @Override
    public void getAvailableStacks(KeyCounter out) {
        if (!StorageBusTransferFilter.isActive()) {
            super.getAvailableStacks(out);
        }
    }
}
