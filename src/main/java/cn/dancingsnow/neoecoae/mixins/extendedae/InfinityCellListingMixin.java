package cn.dancingsnow.neoecoae.mixins.extendedae;

import cn.dancingsnow.neoecoae.grid.storage.listing.StorageListingVersion;
import com.glodblock.github.extendedae.common.inventory.InfinityCellInventory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(value = InfinityCellInventory.class, remap = false)
public abstract class InfinityCellListingMixin implements StorageListingVersion {
    @Shadow @Final private appeng.api.stacks.AEKey record;

    @Override
    public long neoecoae$listingVersion() {
        return ((Object) this).getClass() == InfinityCellInventory.class ? record.getAmountPerUnit() : UNKNOWN;
    }
}
