package cn.dancingsnow.neoecoae.mixins.thunderbolt;

import cn.dancingsnow.neoecoae.grid.storage.listing.StorageListingVersion;
import com.moakiee.thunderbolt.core.storage.cell.IndexedStorageCellInventory;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(value = IndexedStorageCellInventory.class, remap = false)
public abstract class IndexedCellListingMixin implements StorageListingVersion {
    @Override
    public long neoecoae$listingVersion() {
        return ((IndexedStorageCellInventory) (Object) this).storage().getModCount();
    }
}
