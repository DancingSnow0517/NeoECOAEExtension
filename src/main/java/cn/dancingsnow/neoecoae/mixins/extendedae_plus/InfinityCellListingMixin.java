package cn.dancingsnow.neoecoae.mixins.extendedae_plus;

import cn.dancingsnow.neoecoae.grid.storage.listing.StorageListingVersion;
import com.extendedae_plus.api.storage.InfinityBigIntegerCellInventory;
import com.extendedae_plus.util.storage.InfinityDataStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(value = InfinityBigIntegerCellInventory.class, remap = false)
public abstract class InfinityCellListingMixin implements StorageListingVersion {
    @Shadow protected abstract InfinityDataStorage getExistingCellStorage();

    @Override
    public long neoecoae$listingVersion() {
        if (((Object) this).getClass() != InfinityBigIntegerCellInventory.class) return UNKNOWN;
        var storage = getExistingCellStorage();
        if (storage == null) return 0;
        return storage instanceof StorageListingVersion source ? source.neoecoae$listingVersion() : UNKNOWN;
    }

    @Override
    public Object neoecoae$listingIdentity() {
        var storage = getExistingCellStorage();
        return storage == null ? this : storage;
    }
}
