package cn.dancingsnow.neoecoae.grid.storage.infinite;

import appeng.api.config.Actionable;
import cn.dancingsnow.neoecoae.platform.nbt.NECellNbt;
import appeng.api.networking.security.IActionSource;
import cn.dancingsnow.neoecoae.api.storage.ECOStorageCells;
import cn.dancingsnow.neoecoae.api.storage.IECOStorageMigrationCell;

import java.util.Optional;
import java.util.UUID;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import cn.dancingsnow.neoecoae.platform.nbt.NEItemData;
import org.jetbrains.annotations.Nullable;

public final class ECOInfiniteStorageMember {
    private static final String MEMBER_TAG = "neoecoae_infinite_member";
    private static final String DOMAIN_TAG = "neoecoae_infinite_domain";
    private static final String MIGRATION_TAG = "neoecoae_migration_id";
    private static final String MIGRATION_DOMAIN_TAG = "neoecoae_migration_domain";
    private static final String IDENTITY_TAG = "neoecoae_member_identity";

    private ECOInfiniteStorageMember() {
    }

    public static boolean isSealed(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        return isSealedData(NEItemData.read(stack));
    }

    static boolean isSealedData(CompoundTag data) {
        CompoundTag tag = readTag(data);
        return tag.contains(MIGRATION_TAG) || tag.contains(MIGRATION_DOMAIN_TAG)
            || tag.getBoolean(MEMBER_TAG) || tag.contains(DOMAIN_TAG)
            || tag.contains("neoecoae_restore_receipts") || tag.contains(MEMBER_TAG) && !tag.contains(MEMBER_TAG, net.minecraft.nbt.Tag.TAG_BYTE);
    }

    /**
     * Read-only access: mutations must still copy the tag and replace the item tag.
     */
    @SuppressWarnings("deprecation")
    private static CompoundTag readTag(CompoundTag data) {
        return data;
    }

    public static boolean hasMalformedEvidence(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        CompoundTag tag = NEItemData.read(stack);
        if (tag.contains(MIGRATION_TAG) != tag.contains(MIGRATION_DOMAIN_TAG)
            || tag.contains(MIGRATION_TAG) && (!tag.hasUUID(MIGRATION_TAG) || !tag.hasUUID(MIGRATION_DOMAIN_TAG))
            || tag.contains(DOMAIN_TAG) && (!tag.getBoolean(MEMBER_TAG) || !tag.hasUUID(DOMAIN_TAG))
            || tag.contains(MEMBER_TAG) && !tag.contains(MEMBER_TAG, net.minecraft.nbt.Tag.TAG_BYTE)
            || tag.contains(IDENTITY_TAG) && !tag.hasUUID(IDENTITY_TAG)) return true;
        if (!tag.contains("neoecoae_restore_receipts")) return false;
        if (!tag.hasUUID(DOMAIN_TAG) && !tag.hasUUID(MIGRATION_DOMAIN_TAG)) return true;
        if (!tag.contains("neoecoae_restore_receipts", net.minecraft.nbt.Tag.TAG_COMPOUND)) return true;
        try {
            CompoundTag receipts = tag.getCompound("neoecoae_restore_receipts");
            for (String key : receipts.getAllKeys()) {
                UUID.fromString(key);
                if (receipts.contains(key, net.minecraft.nbt.Tag.TAG_LONG)) {
                    if (receipts.getLong(key) <= 0) return true;
                } else if (!receipts.contains(key, net.minecraft.nbt.Tag.TAG_COMPOUND)
                    || HugeAmount.read(receipts.getCompound(key)).isZero()) return true;
            }
            return false;
        } catch (RuntimeException malformed) { return true; }
    }

    public static UUID identity(ItemStack stack) {
        CompoundTag tag = NEItemData.copy(stack);
        if (tag.hasUUID(IDENTITY_TAG)) return tag.getUUID(IDENTITY_TAG);
        UUID identity = tag.hasUUID(cn.dancingsnow.neoecoae.grid.storage.persistence.Legacy2042Storage.MATRIX_ID)
            ? tag.getUUID(cn.dancingsnow.neoecoae.grid.storage.persistence.Legacy2042Storage.MATRIX_ID) : UUID.randomUUID();
        tag.putUUID(IDENTITY_TAG, identity);
        NEItemData.write(stack, tag);
        cn.dancingsnow.neoecoae.grid.storage.persistence.ECOStorageRepository.persistMetadata(stack, true);
        return identity;
    }

    public static Optional<UUID> getIdentity(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) return Optional.empty();
        CompoundTag tag = readTag(NEItemData.read(stack));
        if (tag.hasUUID(IDENTITY_TAG)) return Optional.of(tag.getUUID(IDENTITY_TAG));
        String old = cn.dancingsnow.neoecoae.grid.storage.persistence.Legacy2042Storage.MATRIX_ID;
        return tag.hasUUID(old) ? Optional.of(tag.getUUID(old)) : Optional.empty();
    }

    public static boolean isMigrating(@Nullable ItemStack stack) {
        return getMigrationId(stack) != null;
    }

    public static @Nullable UUID getMigrationId(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) return null;
        return migrationId(NEItemData.read(stack));
    }

    public static Optional<UUID> getMigrationDomainId(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) return Optional.empty();
        CompoundTag tag = readTag(NEItemData.read(stack));
        return tag.hasUUID(MIGRATION_DOMAIN_TAG) ? Optional.of(tag.getUUID(MIGRATION_DOMAIN_TAG)) : Optional.empty();
    }

    static @Nullable UUID migrationId(CompoundTag data) {
        CompoundTag tag = readTag(data);
        return tag.hasUUID(MIGRATION_TAG) ? tag.getUUID(MIGRATION_TAG) : null;
    }

    public static UUID beginMigration(ItemStack stack, UUID domain) {
        CompoundTag tag = NEItemData.copy(stack);
        if (tag.hasUUID(MIGRATION_TAG)) {
            if (!tag.hasUUID(MIGRATION_DOMAIN_TAG) || !domain.equals(tag.getUUID(MIGRATION_DOMAIN_TAG))) {
                throw new IllegalStateException("Storage cell belongs to another migration");
            }
            return tag.getUUID(MIGRATION_TAG);
        }
        UUID id = UUID.randomUUID();
        tag.putUUID(MIGRATION_TAG, id);
        tag.putUUID(MIGRATION_DOMAIN_TAG, domain);
        NEItemData.write(stack, tag);
        cn.dancingsnow.neoecoae.grid.storage.persistence.ECOStorageRepository.persistMetadata(stack, true);
        return id;
    }

    public static boolean isMember(@Nullable ItemStack stack) {
        return stack != null
                && !stack.isEmpty()
                && isMemberData(NEItemData.read(stack));
    }

    static boolean isMemberData(CompoundTag data) {
        return readTag(data).getBoolean(MEMBER_TAG);
    }

    public static Optional<UUID> getDomainId(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return Optional.empty();
        }
        return domainId(NEItemData.read(stack));
    }

    static Optional<UUID> domainId(CompoundTag data) {
        CompoundTag tag = readTag(data);
        if (!tag.getBoolean(MEMBER_TAG) || !tag.hasUUID(DOMAIN_TAG)) {
            return Optional.empty();
        }
        return Optional.of(tag.getUUID(DOMAIN_TAG));
    }

    public static boolean isMemberOf(@Nullable ItemStack stack, UUID domainId) {
        return getDomainId(stack).map(domainId::equals).orElse(false);
    }

    public static boolean isAnonymous(@Nullable ItemStack stack) {
        if (!isMember(stack)) return false;
        CompoundTag tag = NEItemData.read(stack);
        return !tag.contains(DOMAIN_TAG) && !tag.contains(IDENTITY_TAG)
                && !tag.contains(MIGRATION_TAG) && getIdentity(stack).isEmpty();
    }

    public static void markAnonymous(ItemStack stack) {
        CompoundTag tag = NEItemData.copy(stack);
        tag.putBoolean(MEMBER_TAG, true);
        tag.remove(DOMAIN_TAG);
        tag.remove(IDENTITY_TAG);
        tag.remove(cn.dancingsnow.neoecoae.grid.storage.persistence.Legacy2042Storage.MATRIX_ID);
        NEItemData.write(stack, tag);
        cn.dancingsnow.neoecoae.grid.storage.persistence.ECOStorageRepository.persistMetadata(stack, true);
    }

    public static void markMember(@Nullable ItemStack stack, UUID domainId) {
        if (stack == null || stack.isEmpty()) {
            return;
        }
        CompoundTag tag = NEItemData.copy(stack);
        tag.putBoolean(MEMBER_TAG, true);
        tag.remove(MIGRATION_TAG);
        tag.remove(MIGRATION_DOMAIN_TAG);
        tag.putUUID(DOMAIN_TAG, domainId);
        if (!tag.hasUUID(IDENTITY_TAG)) tag.putUUID(IDENTITY_TAG, getIdentity(stack).orElseGet(UUID::randomUUID));
        NEItemData.write(stack, tag);
        cn.dancingsnow.neoecoae.grid.storage.persistence.ECOStorageRepository.persistMetadata(stack, true);
    }

    public static void clearMember(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return;
        }
        CompoundTag tag = NEItemData.copy(stack);
        tag.remove(MEMBER_TAG);
        tag.remove(DOMAIN_TAG);
        // Identities identify one membership lifetime. Keeping them on an ordinary cell makes
        // creative/NBT copies indistinguishable during the next restore.
        tag.remove(IDENTITY_TAG);
        tag.remove(cn.dancingsnow.neoecoae.grid.storage.persistence.Legacy2042Storage.MATRIX_ID);
        if (tag.isEmpty()) {
            stack.setTag(null);
        } else {
            NEItemData.write(stack, tag);
        }
        cn.dancingsnow.neoecoae.grid.storage.persistence.ECOStorageRepository.persistMetadata(stack, true);
    }

    public static void clearStoredContents(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return;
        }
        var inventory = ECOStorageCells.getCellInventory(stack, null);
        if (inventory instanceof IECOStorageMigrationCell migrationCell) {
            migrationCell.clearMigrationStacks();
        } else if (inventory != null) {
            var available = inventory.getAvailableStacks();
            for (var entry : available) {
                inventory.extract(entry.getKey(), entry.getLongValue(), Actionable.MODULATE, IActionSource.empty());
            }
            inventory.persist();
        }
        // Standard ECO cells use the owned NBT payload. Removing it is also a safe fallback if no handler was available.
        NECellNbt.clear(stack);
    }
}
