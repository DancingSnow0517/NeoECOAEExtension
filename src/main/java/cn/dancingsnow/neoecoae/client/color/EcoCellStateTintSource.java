package cn.dancingsnow.neoecoae.client.color;

import appeng.api.storage.cells.CellState;
import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.api.storage.IEcoStorageCellItem;
import com.mojang.serialization.MapCodec;
import net.minecraft.client.color.item.ItemTintSource;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * MC 26.4 data-driven {@link ItemTintSource} tinting the 3px {@code cell_status_light} layer on ECO
 * storage matrix item icons directly from {@link IEcoStorageCellItem#getStatus(ItemStack)}.
 */
public final class EcoCellStateTintSource implements ItemTintSource {
    public static final Identifier ID = NeoECOAE.id("eco_cell_state");
    public static final EcoCellStateTintSource INSTANCE = new EcoCellStateTintSource();
    public static final MapCodec<EcoCellStateTintSource> MAP_CODEC = MapCodec.unit(INSTANCE);

    private EcoCellStateTintSource() {
    }

    @Override
    public int calculate(ItemStack stack, @Nullable ClientLevel level, @Nullable LivingEntity entity) {
        CellState state = stack.getItem() instanceof IEcoStorageCellItem cellItem
            ? cellItem.getStatus(stack)
            : CellState.ABSENT;
        return ARGB.opaque(state.getStateColor());
    }

    @Override
    public MapCodec<EcoCellStateTintSource> type() {
        return MAP_CODEC;
    }
}
