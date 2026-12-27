package cn.dancingsnow.neoecoae.util;

import com.lowdragmc.lowdraglib2.syncdata.holder.IPersistManagedHolder;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import org.jspecify.annotations.Nullable;

/**
 * Bridges LDLib2 {@code @DropSaved} managed persistence onto block drop {@link ItemStack}s via
 * {@link DataComponents#CUSTOM_DATA}, omitting the component when no drop-saved fields are present
 * so clean blocks remain stackable.
 */
public final class EcoDropSaved {
    private static final String NULL_SENTINEL = "_NULL_";

    private EcoDropSaved() {
    }

    public static boolean hasDropSavedFields(IPersistManagedHolder holder) {
        for (var ref : holder.getRootStorage().getPersistedFields()) {
            if (ref.getKey().isDrop()) {
                return true;
            }
        }
        return false;
    }

    public static void saveToItem(BlockEntity blockEntity, ItemStack drop, HolderGetter.Provider registries) {
        if (!(blockEntity instanceof IPersistManagedHolder holder) || !hasDropSavedFields(holder)) {
            return;
        }
        TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, registries);
        holder.saveManagedPersistentData(output, true);
        if (!output.isEmpty()) {
            CompoundTag tag = output.buildResult();
            if (hasMeaningfulPayload(tag)) {
                drop.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
            }
        }
    }

    private static boolean hasMeaningfulPayload(CompoundTag root) {
        if (root.isEmpty()) {
            return false;
        }
        if (root.contains("custom")) {
            CompoundTag custom = root.getCompoundOrEmpty("custom");
            if (!custom.isEmpty()) {
                return true;
            }
        }
        CompoundTag managed = root.getCompoundOrEmpty("managed");
        for (String key : managed.keySet()) {
            if (!NULL_SENTINEL.equals(managed.getStringOr(key, ""))) {
                return true;
            }
        }
        return false;
    }

    public static boolean loadFromItem(BlockEntity blockEntity, ItemStack stack, HolderGetter.Provider registries) {
        if (!(blockEntity instanceof IPersistManagedHolder holder) || !hasDropSavedFields(holder)) {
            return false;
        }
        CustomData customData = stack.get(DataComponents.CUSTOM_DATA);
        if (customData == null || customData.isEmpty()) {
            return false;
        }
        ValueInput input = TagValueInput.create(ProblemReporter.DISCARDING, registries, customData.copyTag());
        holder.loadManagedPersistentData(input);
        return true;
    }

    /**
     * Reads a non-null string value (such as a {@code @DropSaved} {@link java.util.UUID}) from a block item's
     * LDLib2 drop-saved {@code CUSTOM_DATA} payload, returning {@code null} when absent or {@code "_NULL_"}.
     */
    public static @Nullable String readManagedString(ItemStack stack, String key) {
        CustomData customData = stack.get(DataComponents.CUSTOM_DATA);
        if (customData == null || customData.isEmpty()) {
            return null;
        }
        CompoundTag managed = customData.copyTag().getCompoundOrEmpty("managed");
        String value = managed.getStringOr(key, "");
        return value.isEmpty() || NULL_SENTINEL.equals(value) ? null : value;
    }
}
