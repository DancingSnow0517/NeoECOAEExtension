package cn.dancingsnow.neoecoae.integration.bigger_ae2;

import appeng.api.stacks.AEKey;
import cn.dancingsnow.neoecoae.api.storage.KeyedEcoCellType;
import cn.dancingsnow.neoecoae.content.NETiers;
import cn.dancingsnow.neoecoae.integration.appmek.AppMekChemicalValidation;
import cn.dancingsnow.neoecoae.integration.common.EcoCustomStorageCellItem;
import java.util.function.Supplier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;

/**
 * ECO Storage Matrix variants of Bigger AE2's Quantum (L6, 128 MiB) and Digital Singularity
 * (L9, arbitrary-precision unbounded capacity) storage cells.
 */
public final class BiggerAE2StorageCellItem extends EcoCustomStorageCellItem {
    public static final long QUANTUM_BYTES = 1L << 27;
    public static final int BYTES_PER_TYPE = 65_536;
    public static final double QUANTUM_IDLE_DRAIN = 20.0D;
    public static final double SINGULARITY_IDLE_DRAIN = 1_024.0D;

    private final BiggerAE2Channel channel;
    private final boolean singularity;

    BiggerAE2StorageCellItem(
        Properties properties,
        BiggerAE2Channel channel,
        boolean singularity,
        Supplier<? extends KeyedEcoCellType> cellTypeSupplier
    ) {
        super(
            properties.rarity(singularity ? Rarity.EPIC : Rarity.RARE),
            singularity ? NETiers.L9 : NETiers.L6,
            cellTypeSupplier,
            singularity ? Long.MAX_VALUE : QUANTUM_BYTES,
            BYTES_PER_TYPE,
            singularity ? SINGULARITY_IDLE_DRAIN : QUANTUM_IDLE_DRAIN,
            singularity,
            false
        );
        this.channel = channel;
        this.singularity = singularity;
    }

    public boolean isSingularity() {
        return singularity;
    }

    BiggerAE2Channel channel() {
        return channel;
    }

    @Override
    public boolean isKeyAllowed(ItemStack stack, AEKey what) {
        if (channel == BiggerAE2Channel.CHEMICAL) {
            return AppMekChemicalValidation.accepts(what);
        }
        return true;
    }
}
