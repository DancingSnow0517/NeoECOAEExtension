package cn.dancingsnow.neoecoae.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.AEKeyType;
import appeng.api.stacks.KeyCounter;
import appeng.core.definitions.AEItems;
import cn.dancingsnow.neoecoae.api.math.ExactAmount;
import cn.dancingsnow.neoecoae.block.entity.storage.EcoDriveBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.storage.EcoStorageSystemBlockEntity;
import cn.dancingsnow.neoecoae.content.NETiers;
import cn.dancingsnow.neoecoae.content.storage.StorageContent;
import cn.dancingsnow.neoecoae.storage.infinite.EcoInfiniteDomainClaims;
import cn.dancingsnow.neoecoae.storage.infinite.EcoInfiniteStorageData;
import cn.dancingsnow.neoecoae.storage.infinite.EcoInfiniteStorageDomains;
import cn.dancingsnow.neoecoae.storage.infinite.EcoInfiniteStorageView;
import cn.dancingsnow.neoecoae.util.EcoDropSaved;
import cn.dancingsnow.neoecoae.util.EcoHostFormat;
import com.mojang.serialization.DataResult;
import java.nio.file.Path;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.storage.SavedDataStorage;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import net.neoforged.testframework.junit.EphemeralTestServerProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

@ExtendWith(EphemeralTestServerProvider.class)
final class InfiniteStorageDomainTest {
    private static final IActionSource SOURCE = IActionSource.empty();

    @Test
    void exactAmountConservationExceedsSignedLongWithoutOverflow(MinecraftServer server) {
        EcoInfiniteStorageData data = new EcoInfiniteStorageData();
        AEKey iron = AEItemKey.of(Items.IRON_INGOT);
        AEKey water = AEFluidKey.of(Fluids.WATER);

        // Simulate does not mutate
        assertEquals(Long.MAX_VALUE, data.insert(iron, Long.MAX_VALUE, Actionable.SIMULATE));
        assertTrue(data.isEmpty());
        assertEquals(0L, data.revision());

        // Insert 2 * Long.MAX_VALUE iron and 10_000 mB water
        assertEquals(Long.MAX_VALUE, data.insert(iron, Long.MAX_VALUE, Actionable.MODULATE));
        assertEquals(Long.MAX_VALUE, data.insert(iron, Long.MAX_VALUE, Actionable.MODULATE));
        assertEquals(10_000L, data.insert(water, 10_000L, Actionable.MODULATE));

        ExactAmount expectedIron = ExactAmount.of(Long.MAX_VALUE).multiply(2L);
        assertEquals(expectedIron, data.exactAmount(iron));
        assertEquals(ExactAmount.of(10_000L), data.exactAmount(water));

        // KeyCounter listing saturates cleanly to Long.MAX_VALUE (never overflows negative)
        KeyCounter listed = new KeyCounter();
        data.getAvailableStacks(listed);
        assertEquals(Long.MAX_VALUE, listed.get(iron));
        assertEquals(10_000L, listed.get(water));

        // Channel stats include both Item and Fluid with exact byte accounting
        assertEquals(2, data.channelUsages().size());
        ExactAmount expectedBytes = EcoInfiniteStorageData.computeChannelUsedBytes(AEKeyType.items(), 1L, expectedIron)
            .add(EcoInfiniteStorageData.computeChannelUsedBytes(AEKeyType.fluids(), 1L, ExactAmount.of(10_000L)));
        assertEquals(expectedBytes, data.totalUsedBytes());

        // Extract in two Long.MAX_VALUE steps -> exact conservation to zero
        assertEquals(Long.MAX_VALUE, data.extract(iron, Long.MAX_VALUE, Actionable.SIMULATE));
        assertEquals(expectedIron, data.exactAmount(iron));

        assertEquals(Long.MAX_VALUE, data.extract(iron, Long.MAX_VALUE, Actionable.MODULATE));
        assertEquals(ExactAmount.of(Long.MAX_VALUE), data.exactAmount(iron));
        assertEquals(Long.MAX_VALUE, data.extract(iron, Long.MAX_VALUE, Actionable.MODULATE));
        assertEquals(ExactAmount.ZERO, data.exactAmount(iron));
        assertFalse(data.contains(iron));
        assertEquals(1, data.channelUsages().size());

        assertEquals(10_000L, data.extract(water, 20_000L, Actionable.MODULATE));
        assertTrue(data.isEmpty());
        assertTrue(data.channelUsages().isEmpty());
        assertEquals(ExactAmount.ZERO, data.totalUsedBytes());
    }

    @Test
    void codecRoundTripPreservesMultiLimbAmountsAndUndecodableEntries(MinecraftServer server) {
        EcoInfiniteStorageData original = new EcoInfiniteStorageData();
        AEKey diamond = AEItemKey.of(Items.DIAMOND);
        UUID token = UUID.randomUUID();
        ExactAmount huge = ExactAmount.parseDecimal("123456789012345678901234567890");
        original.insertExact(diamond, huge, Actionable.MODULATE);
        original.setClaimToken(token);

        RegistryOps<Tag> ops = RegistryOps.create(NbtOps.INSTANCE, server.registryAccess());
        DataResult<Tag> encoded = EcoInfiniteStorageData.CODEC.encodeStart(ops, original);
        assertTrue(encoded.result().isPresent());
        CompoundTag root = (CompoundTag) encoded.result().orElseThrow();

        // 1. Unknown mod AEKey: AE2 26.4 wraps it in AEItems.MISSING_CONTENT and restores original NBT on re-encode.
        ListTag entries = root.getListOrEmpty("entries");
        CompoundTag foreign = new CompoundTag();
        CompoundTag foreignKey = new CompoundTag();
        foreignKey.putString("#t", "removed_mod:missing_key_type");
        foreignKey.putString("id", "removed_mod:ghost_item");
        foreign.put("key", foreignKey);
        foreign.putString("amount", "42");
        entries.add(foreign);

        // 2. Malformed/corrupt entry: falls back to rawEntries so it is preserved verbatim instead of failing load.
        CompoundTag corrupt = new CompoundTag();
        corrupt.putString("amount", "not_a_number");
        entries.add(corrupt);

        DataResult<EcoInfiniteStorageData> decodedResult = EcoInfiniteStorageData.CODEC.parse(ops, root);
        assertTrue(decodedResult.result().isPresent());
        EcoInfiniteStorageData decoded = decodedResult.result().orElseThrow();

        assertEquals(huge, decoded.exactAmount(diamond));
        assertEquals(token, decoded.claimToken());
        assertEquals(1, decoded.preservedRawEntryCount());

        KeyCounter decodedListing = new KeyCounter();
        decoded.getAvailableStacks(decodedListing);
        boolean foundMissingContent = false;
        for (var entry : decodedListing) {
            if (AEItems.MISSING_CONTENT.is(entry.getKey())) {
                assertEquals(42L, entry.getLongValue());
                foundMissingContent = true;
            }
        }
        assertTrue(foundMissingContent);

        // Emptying decoded diamond still leaves missing-content + raw entry protected
        assertEquals(Long.MAX_VALUE, decoded.extract(diamond, Long.MAX_VALUE, Actionable.MODULATE));
        assertFalse(decoded.isEmpty());

        // Re-encoding retains all 3 entries (diamond, restored foreign key NBT, and raw corrupt entry)
        DataResult<Tag> reencoded = EcoInfiniteStorageData.CODEC.encodeStart(ops, decoded);
        assertTrue(reencoded.result().isPresent());
        CompoundTag reencodedRoot = (CompoundTag) reencoded.result().orElseThrow();
        assertEquals(3, reencodedRoot.getListOrEmpty("entries").size());
    }

    @Test
    void domainClaimsPreventDuplicateMountAndRotateTokenOnRelocation(
        MinecraftServer server,
        @TempDir Path tempDataDir
    ) throws Exception {
        GlobalPos posA = GlobalPos.of(Level.OVERWORLD, new BlockPos(10, 64, 10));
        GlobalPos posB = GlobalPos.of(Level.OVERWORLD, new BlockPos(50, 64, 50));
        GlobalPos posC = GlobalPos.of(Level.OVERWORLD, new BlockPos(90, 64, 90));

        UUID domainId;
        UUID initialToken;
        UUID rotatedToken;
        AEKey gold = AEItemKey.of(Items.GOLD_INGOT);

        try (SavedDataStorage storage = new SavedDataStorage(tempDataDir, server.getFixerUpper(), server.registryAccess())) {
            EcoInfiniteStorageDomains.MountedDomain created = EcoInfiniteStorageDomains.createAndBind(storage, posA);
            assertNotNull(created);
            domainId = created.domainId();
            initialToken = created.claimToken();
            created.data().insert(gold, 5_000L, Actionable.MODULATE);

            // Another position cannot hijack while posA still holds the claim
            assertNull(EcoInfiniteStorageDomains.openAndVerify(storage, domainId, initialToken, posB));

            // Same position with matching token re-opens seamlessly without rotating
            EcoInfiniteStorageDomains.MountedDomain reopenedSame = EcoInfiniteStorageDomains.openAndVerify(
                storage,
                domainId,
                initialToken,
                posA
            );
            assertNotNull(reopenedSame);
            assertEquals(initialToken, reopenedSame.claimToken());

            // Breaking controller at posA releases claim; placing at posB succeeds and rotates claim token
            EcoInfiniteStorageDomains.releaseClaim(storage, domainId, posA);
            EcoInfiniteStorageDomains.MountedDomain relocated = EcoInfiniteStorageDomains.openAndVerify(
                storage,
                domainId,
                initialToken,
                posB
            );
            assertNotNull(relocated);
            rotatedToken = relocated.claimToken();
            assertNotEquals(initialToken, rotatedToken);
            assertEquals(ExactAmount.of(5_000L), relocated.data().exactAmount(gold));

            // Flush to disk before reloading in a brand-new SavedDataStorage instance
            storage.saveAndJoin();
        }

        // Reload from disk in a fresh SavedDataStorage instance
        try (SavedDataStorage reloaded = new SavedDataStorage(tempDataDir, server.getFixerUpper(), server.registryAccess())) {
            // Even after releasing posB, a stale duplicate controller holding the old token is rejected
            EcoInfiniteStorageDomains.releaseClaim(reloaded, domainId, posB);
            assertNull(EcoInfiniteStorageDomains.openAndVerify(reloaded, domainId, initialToken, posC));

            // Valid rotated token mounts cleanly at posC with zero loss across disk reload
            EcoInfiniteStorageDomains.MountedDomain mountedC = EcoInfiniteStorageDomains.openAndVerify(
                reloaded,
                domainId,
                rotatedToken,
                posC
            );
            assertNotNull(mountedC);
            assertEquals(ExactAmount.of(5_000L), mountedC.data().exactAmount(gold));
            EcoInfiniteStorageDomains.releaseClaim(reloaded, domainId, posC);
        }

        // Claims codec round-trip
        EcoInfiniteDomainClaims claims = new EcoInfiniteDomainClaims();
        assertTrue(claims.bind(domainId, posA));
        assertFalse(claims.bind(domainId, posB));
        DataResult<Tag> claimsEncoded = EcoInfiniteDomainClaims.CODEC.encodeStart(NbtOps.INSTANCE, claims);
        assertTrue(claimsEncoded.result().isPresent());
        EcoInfiniteDomainClaims claimsDecoded = EcoInfiniteDomainClaims.CODEC
            .parse(NbtOps.INSTANCE, claimsEncoded.result().orElseThrow())
            .result()
            .orElseThrow();
        assertEquals(posA, claimsDecoded.locationOf(domainId));
        assertEquals(domainId, claimsDecoded.domainAt(posA));
    }

    @Test
    void guardedViewStopsAccessImmediatelyWhenDeactivatedAndBindingRoundTrips(MinecraftServer server) {
        EcoInfiniteStorageData data = new EcoInfiniteStorageData();
        AEKey cobble = AEItemKey.of(Items.COBBLESTONE);
        AtomicBoolean active = new AtomicBoolean(true);
        EcoInfiniteStorageView view = new EcoInfiniteStorageView(data, Component.literal("L9"), active::get);

        assertEquals(128L, view.insert(cobble, 128L, Actionable.MODULATE, SOURCE));
        active.set(false);

        // Once deactivated, view refuses writes/reads without losing underlying data
        assertEquals(0L, view.insert(cobble, 64L, Actionable.MODULATE, SOURCE));
        assertEquals(0L, view.extract(cobble, 64L, Actionable.MODULATE, SOURCE));
        KeyCounter hidden = new KeyCounter();
        view.getAvailableStacks(hidden);
        assertTrue(hidden.isEmpty());
        assertEquals(ExactAmount.of(128L), data.exactAmount(cobble));

        // Reactivating restores immediate access
        active.set(true);
        assertEquals(128L, view.extract(cobble, 128L, Actionable.MODULATE, SOURCE));
        assertTrue(data.isEmpty());

        // LDLib2 @DropSaved round-trip: clean host omits CUSTOM_DATA; bound host preserves @DropSaved UUIDs only
        EcoStorageSystemBlockEntity cleanHost = new EcoStorageSystemBlockEntity(
            StorageContent.STORAGE_SYSTEM_L9_BE.get(),
            BlockPos.ZERO,
            StorageContent.STORAGE_SYSTEM_L9.get().defaultBlockState(),
            NETiers.L9
        );
        assertTrue(EcoDropSaved.hasDropSavedFields(cleanHost));
        EcoDriveBlockEntity plainDrive = new EcoDriveBlockEntity(
            StorageContent.ECO_DRIVE_BE.get(),
            BlockPos.ZERO,
            StorageContent.ECO_DRIVE.get().defaultBlockState()
        );
        assertFalse(EcoDropSaved.hasDropSavedFields(plainDrive));
        ItemStack plainDriveDrop = new ItemStack(StorageContent.ECO_DRIVE.get());
        EcoDropSaved.saveToItem(plainDrive, plainDriveDrop, server.registryAccess());
        assertNull(plainDriveDrop.get(DataComponents.CUSTOM_DATA));

        ItemStack cleanDrop = new ItemStack(StorageContent.STORAGE_SYSTEM_L9.get());
        EcoDropSaved.saveToItem(cleanHost, cleanDrop, server.registryAccess());
        assertNull(cleanDrop.get(DataComponents.CUSTOM_DATA));

        UUID domainId = UUID.randomUUID();
        UUID claimToken = UUID.randomUUID();
        CompoundTag seedManaged = new CompoundTag();
        seedManaged.putString("infinite_domain_id", domainId.toString());
        seedManaged.putString("infinite_claim_token", claimToken.toString());
        CompoundTag seedRoot = new CompoundTag();
        seedRoot.put("managed", seedManaged);
        ItemStack seedStack = new ItemStack(StorageContent.STORAGE_SYSTEM_L9.get());
        seedStack.set(DataComponents.CUSTOM_DATA, net.minecraft.world.item.component.CustomData.of(seedRoot));

        assertTrue(EcoDropSaved.loadFromItem(cleanHost, seedStack, server.registryAccess()));
        assertEquals(domainId, cleanHost.infiniteDomainId());

        ItemStack boundDrop = new ItemStack(StorageContent.STORAGE_SYSTEM_L9.get());
        EcoDropSaved.saveToItem(cleanHost, boundDrop, server.registryAccess());
        assertNotNull(boundDrop.get(DataComponents.CUSTOM_DATA));
        assertEquals(domainId.toString(), EcoDropSaved.readManagedString(boundDrop, "infinite_domain_id"));
        assertNull(EcoDropSaved.readManagedString(cleanDrop, "infinite_domain_id"));

        EcoStorageSystemBlockEntity restoredHost = new EcoStorageSystemBlockEntity(
            StorageContent.STORAGE_SYSTEM_L9_BE.get(),
            BlockPos.ZERO,
            StorageContent.STORAGE_SYSTEM_L9.get().defaultBlockState(),
            NETiers.L9
        );
        assertTrue(EcoDropSaved.loadFromItem(restoredHost, boundDrop, server.registryAccess()));
        assertEquals(domainId, restoredHost.infiniteDomainId());

        // ExactAmount formatting beyond Long.MAX_VALUE
        ExactAmount zettabyte = ExactAmount.parseDecimal("1250000000000000000000");
        assertEquals("1.25Z", EcoHostFormat.compactAmount(zettabyte));
        assertEquals("1,250,000,000,000,000,000,000", EcoHostFormat.fullNumber(zettabyte));
        assertEquals(0.25D, EcoHostFormat.shareRatio(zettabyte, zettabyte.multiply(4L)), 1e-6);
    }

    @Test
    void l9HostAcceptsInfiniteComponentsAndQualifiesOnlyEmptyL9StandardMatrices(MinecraftServer server) {
        EcoStorageSystemBlockEntity l4Host = new EcoStorageSystemBlockEntity(
            StorageContent.STORAGE_SYSTEM_L4_BE.get(),
            BlockPos.ZERO,
            StorageContent.STORAGE_SYSTEM_L4.get().defaultBlockState(),
            NETiers.L4
        );
        EcoStorageSystemBlockEntity l9Host = new EcoStorageSystemBlockEntity(
            StorageContent.STORAGE_SYSTEM_L9_BE.get(),
            BlockPos.ZERO,
            StorageContent.STORAGE_SYSTEM_L9.get().defaultBlockState(),
            NETiers.L9
        );

        assertFalse(l4Host.supportsInfiniteStorage());
        assertTrue(l9Host.supportsInfiniteStorage());

        ItemResource compRes = ItemResource.of(StorageContent.ECO_INFINITE_CELL_COMPONENT.get());
        assertFalse(l4Host.infiniteComponentSlot().isValid(0, compRes));
        assertTrue(l9Host.infiniteComponentSlot().isValid(0, compRes));

        try (Transaction tx = Transaction.openRoot()) {
            assertEquals(64, l9Host.infiniteComponentSlot().insert(0, compRes, 64, tx));
            tx.commit();
        }
        assertTrue(l9Host.hasRequiredInfiniteComponents());

        EcoDriveBlockEntity drive = new EcoDriveBlockEntity(
            StorageContent.ECO_DRIVE_BE.get(),
            BlockPos.ZERO,
            StorageContent.ECO_DRIVE.get().defaultBlockState()
        );
        // Empty L9 standard item & fluid matrices qualify
        drive.setCellStack(new ItemStack(StorageContent.ECO_ITEM_CELL_256M.get()));
        assertTrue(drive.isEmptyInfiniteCandidate(l9Host));
        drive.setCellStack(new ItemStack(StorageContent.ECO_FLUID_CELL_256M.get()));
        assertTrue(drive.isEmptyInfiniteCandidate(l9Host));

        // Non-empty L9 standard matrix does NOT qualify
        ItemStack filledL9 = new ItemStack(StorageContent.ECO_ITEM_CELL_256M.get());
        StorageContent.ECO_ITEM_CELL_256M.get().openCell(filledL9, null)
            .insert(AEItemKey.of(Items.COBBLESTONE), 1L, Actionable.MODULATE, SOURCE);
        drive.setCellStack(filledL9);
        assertFalse(drive.isEmptyInfiniteCandidate(l9Host));

        // Lower tier (L4/L6) and key-scoped infinite/creative matrices do NOT qualify
        drive.setCellStack(new ItemStack(StorageContent.ECO_ITEM_CELL_64M.get()));
        assertFalse(drive.isEmptyInfiniteCandidate(l9Host));
        drive.setCellStack(new ItemStack(StorageContent.ECO_INFINITE_ITEM_CELL.get()));
        assertFalse(drive.isEmptyInfiniteCandidate(l9Host));
        drive.setCellStack(new ItemStack(StorageContent.ECO_CREATIVE_STORAGE_CELL.get()));
        assertFalse(drive.isEmptyInfiniteCandidate(l9Host));
    }
}
