package cn.dancingsnow.neoecoae.block.entity;

import appeng.blockentity.grid.AENetworkedBlockEntity;
import com.lowdragmc.lowdraglib2.Platform;
import com.lowdragmc.lowdraglib2.syncdata.holder.blockentity.ISyncPersistRPCBlockEntity;
import com.lowdragmc.lowdraglib2.syncdata.storage.FieldManagedStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderGetter;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.ValueInput;

/**
 * Shared base for AE2-networked NeoECOAE BlockEntities managed by LDLib2's {@link FieldManagedStorage}.
 *
 * <p>Bridges {@code AEBaseBlockEntity}'s custom {@code getUpdateTag} / {@code "#upd"} update packet fast-path
 * so both AE2 network visual sync and LDLib2 {@code @Persisted} / {@code @DescSynced} initial & delta sync
 * work seamlessly together.
 */
public abstract class EcoNetworkedBlockEntity extends AENetworkedBlockEntity
    implements ISyncPersistRPCBlockEntity {

    private final FieldManagedStorage syncStorage = new FieldManagedStorage(this);

    protected EcoNetworkedBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Override
    public FieldManagedStorage getSyncStorage() {
        return syncStorage;
    }

    @Override
    public void notifyPersistence() {
        saveChanges();
    }

    @Override
    public CompoundTag getUpdateTag(HolderGetter.Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        tag.put(getSyncTag(), serializeInitialData(registries));
        return tag;
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        // AEBaseBlockEntity returns early before super.loadAdditional when "#upd" is present,
        // so LDLib2's BlockEntityMixin.injectLoad did not run for initial chunk sync packets.
        if (input.getString("#upd").isPresent()) {
            input.read(getSyncTag(), CompoundTag.CODEC).ifPresent(syncData -> {
                HolderGetter.Provider lookup = input instanceof TagValueInput
                    ? input.lookup()
                    : (level != null ? level.registryAccess() : Platform.getFrozenRegistry());
                deserializeInitialData(lookup, syncData);
            });
        }
    }
}
