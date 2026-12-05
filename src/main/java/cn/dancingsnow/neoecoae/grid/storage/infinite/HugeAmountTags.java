package cn.dancingsnow.neoecoae.grid.storage.infinite;

import com.y271727uy.computatio.api.amount.HugeAmount;
import java.math.BigInteger;
import net.minecraft.nbt.CompoundTag;

/** NBT form of {@link HugeAmount}: {@code long} for values up to Long.MAX_VALUE, decimal {@code big} beyond. */
public final class HugeAmountTags {
    private HugeAmountTags() {
    }

    public static HugeAmount read(CompoundTag tag) {
        if (tag == null || tag.isEmpty()) {
            return HugeAmount.ZERO;
        }
        if (tag.contains("big")) {
            return HugeAmount.of(new BigInteger(tag.getString("big")));
        }
        return HugeAmount.of(tag.getLong("long"));
    }

    public static CompoundTag write(HugeAmount amount) {
        CompoundTag tag = new CompoundTag();
        if (amount.isBig()) {
            tag.putString("big", amount.toBigInteger().toString());
        } else {
            tag.putLong("long", amount.toLongSaturated());
        }
        return tag;
    }
}
