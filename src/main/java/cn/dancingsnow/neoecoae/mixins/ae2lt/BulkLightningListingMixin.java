package cn.dancingsnow.neoecoae.mixins.ae2lt;

import cn.dancingsnow.neoecoae.grid.storage.listing.StorageListingVersion;
import com.moakiee.ae2lt.me.cell.BulkLightningCellInventory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = BulkLightningCellInventory.class, remap = false)
public abstract class BulkLightningListingMixin implements StorageListingVersion {
    @Unique private long neoecoae$revision;

    @Inject(method = "markChanged", at = @At("HEAD"))
    private void neoecoae$contentChanged(CallbackInfo ci) {
        neoecoae$revision++;
    }

    @Override
    public long neoecoae$listingVersion() {
        return neoecoae$revision;
    }
}
