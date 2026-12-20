package cn.dancingsnow.neoecoae.mixins.ae2.storage;

import cn.dancingsnow.neoecoae.grid.storage.listing.StorageListingVersion;
import appeng.me.cells.BasicCellInventory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = BasicCellInventory.class, remap = false)
public abstract class BasicCellListingMixin implements StorageListingVersion {
    @Unique private long neoecoae$revision;

    @Inject(method = "saveChanges", at = @At("HEAD"))
    private void neoecoae$contentChanged(CallbackInfo ci) {
        neoecoae$revision++;
    }

    @Override
    public long neoecoae$listingVersion() {
        return ((Object) this).getClass() == BasicCellInventory.class ? neoecoae$revision : UNKNOWN;
    }
}
