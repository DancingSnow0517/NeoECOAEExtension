package cn.dancingsnow.neoecoae.mixins.ae2lt;

import cn.dancingsnow.neoecoae.grid.storage.listing.StorageListingVersion;
import com.moakiee.ae2lt.me.cell.FixedInfiniteCellInventory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(value = FixedInfiniteCellInventory.class, remap = false)
public abstract class FixedInfiniteListingMixin implements StorageListingVersion {
    @Shadow @Final private appeng.api.stacks.AEKey storedKey;
    @Shadow protected abstract boolean isConsumed();

    @Override
    public long neoecoae$listingVersion() {
        return isConsumed() ? -1 : storedKey.getAmountPerUnit();
    }
}
