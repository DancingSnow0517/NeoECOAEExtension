package cn.dancingsnow.neoecoae.block.entity;

import appeng.blockentity.grid.AENetworkedPoweredBlockEntity;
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
 * Shared base for AE2-networked powered NeoECOAE BlockEntities managed by LDLib2's {@link FieldManagedStorage}.
 */
public abstract class EcoNetworkedPoweredBlockEntity extends AENetworkedPoweredBlockEntity
    implements ISyncPersistRPCBlockEntity {

    private final FieldManagedStorage syncStorage = new FieldManagedStorage(this);

    protected EcoNetworkedPoweredBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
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
        if (input.getString("#upd").isPresent()) {
            input.read(getSyncTag(), CompoundTag.CODEC).ifPresent(syncData -> {
                HolderGetter.Provider lookup = input instanceof TagValueInput tagValueInput
                    ? input.lookup()
                    : (level != null ? level.registryAccess() : Platform.getFrozenRegistry());
                deserializeInitialData(lookup, syncData);
            });
        }
    }
}
