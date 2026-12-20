package cn.dancingsnow.neoecoae.mixins.extendedae_plus;

import cn.dancingsnow.neoecoae.grid.storage.listing.StorageListingVersion;
import com.extendedae_plus.util.storage.InfinityDataStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = InfinityDataStorage.class, remap = false)
public abstract class InfinityDataListingMixin implements StorageListingVersion {
    @Unique private long neoecoae$revision;

    @Inject(method = {"addToItemCount", "subtractFromItemCount"}, at = @At("HEAD"))
    private void neoecoae$contentChanged(long amount, CallbackInfo ci) {
        neoecoae$revision++;
    }

    @Override
    public long neoecoae$listingVersion() {
        return neoecoae$revision;
    }
}
