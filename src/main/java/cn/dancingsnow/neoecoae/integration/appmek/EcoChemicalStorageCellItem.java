package cn.dancingsnow.neoecoae.integration.appmek;

import appeng.api.stacks.AEKey;
import cn.dancingsnow.neoecoae.api.storage.KeyedEcoCellType;
import cn.dancingsnow.neoecoae.api.tier.EcoTierSpec;
import cn.dancingsnow.neoecoae.item.storage.EcoStorageCellItem;
import java.util.function.Supplier;
import net.minecraft.world.item.ItemStack;

/**
 * Standard L4 / L6 / L9 ECO Chemical Storage Matrix item, preserving Applied Mekanistics' default
 * chemical safety checks (rejecting radioactive chemicals).
 */
public final class EcoChemicalStorageCellItem extends EcoStorageCellItem {
    public EcoChemicalStorageCellItem(
        Properties properties,
        Supplier<EcoTierSpec> tierSupplier,
        Supplier<? extends KeyedEcoCellType> cellTypeSupplier
    ) {
        super(properties, tierSupplier, cellTypeSupplier);
    }

    @Override
    public boolean isKeyAllowed(ItemStack stack, AEKey what) {
        return AppMekChemicalValidation.accepts(what);
    }
}
