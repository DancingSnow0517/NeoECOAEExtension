package cn.dancingsnow.neoecoae.storage.infinite;

import cn.dancingsnow.neoecoae.NeoECOAE;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.core.GlobalPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.level.storage.SavedDataStorage;
import org.jspecify.annotations.Nullable;

/**
 * Server-level coordinator for L9 Infinite Storage Domains persisted via MC 26.4 {@link SavedDataType}
 * inside the Overworld's {@link SavedDataStorage}.
 */
public final class EcoInfiniteStorageDomains {
    private static final SavedDataType<EcoInfiniteDomainClaims> CLAIMS_TYPE = new SavedDataType<>(
        NeoECOAE.id("infinite_storage_claims"),
        EcoInfiniteDomainClaims::new,
        EcoInfiniteDomainClaims.CODEC
    );

    private EcoInfiniteStorageDomains() {
    }

    public static SavedDataType<EcoInfiniteStorageData> domainType(UUID domainId) {
        Identifier id = NeoECOAE.id("infinite_storage_" + domainId.toString().toLowerCase(Locale.ROOT).replace('-', '_'));
        return new SavedDataType<>(id, EcoInfiniteStorageData::new, EcoInfiniteStorageData.CODEC);
    }

    public static EcoInfiniteDomainClaims claims(MinecraftServer server) {
        return claims(server.overworld().getDataStorage());
    }

    public static EcoInfiniteDomainClaims claims(SavedDataStorage storage) {
        return storage.computeIfAbsent(CLAIMS_TYPE);
    }

    public static @Nullable EcoInfiniteStorageData getExisting(MinecraftServer server, UUID domainId) {
        return getExisting(server.overworld().getDataStorage(), domainId);
    }

    public static @Nullable EcoInfiniteStorageData getExisting(SavedDataStorage storage, UUID domainId) {
        return storage.get(domainType(domainId));
    }

    public static EcoInfiniteStorageData getOrCreate(MinecraftServer server, UUID domainId) {
        return getOrCreate(server.overworld().getDataStorage(), domainId);
    }

    public static EcoInfiniteStorageData getOrCreate(SavedDataStorage storage, UUID domainId) {
        return storage.computeIfAbsent(domainType(domainId));
    }

    /**
     * Allocates a fresh infinite storage domain bound to {@code hostLocation} with an initial claim token.
     */
    public static @Nullable MountedDomain createAndBind(MinecraftServer server, GlobalPos hostLocation) {
        return createAndBind(server.overworld().getDataStorage(), hostLocation);
    }

    public static @Nullable MountedDomain createAndBind(SavedDataStorage storage, GlobalPos hostLocation) {
        EcoInfiniteDomainClaims claims = claims(storage);
        UUID domainId = UUID.randomUUID();
        UUID claimToken = UUID.randomUUID();
        if (!claims.bind(domainId, hostLocation)) {
            return null;
        }
        EcoInfiniteStorageData data = getOrCreate(storage, domainId);
        data.setClaimToken(claimToken);
        return new MountedDomain(domainId, claimToken, data);
    }

    /**
     * Attempts to mount an existing domain at {@code hostLocation}, verifying both single-position claim
     * exclusivity and claim-token ownership (rotating the token when relocating from a broken controller).
     *
     * @return the mounted domain handle, or {@code null} if the domain does not exist or claim verification failed
     */
    public static @Nullable MountedDomain openAndVerify(
        MinecraftServer server,
        UUID domainId,
        @Nullable UUID presentedToken,
        GlobalPos hostLocation
    ) {
        return openAndVerify(server.overworld().getDataStorage(), domainId, presentedToken, hostLocation);
    }

    public static @Nullable MountedDomain openAndVerify(
        SavedDataStorage storage,
        UUID domainId,
        @Nullable UUID presentedToken,
        GlobalPos hostLocation
    ) {
        EcoInfiniteDomainClaims claims = claims(storage);
        GlobalPos currentOwner = claims.locationOf(domainId);
        if (currentOwner != null && !currentOwner.equals(hostLocation)) {
            return null;
        }
        EcoInfiniteStorageData data = getExisting(storage, domainId);
        if (data == null) {
            return null;
        }
        if (!data.acceptsClaim(presentedToken)) {
            return null;
        }
        if (!claims.bind(domainId, hostLocation)) {
            return null;
        }
        UUID activeToken = data.claimToken();
        if (currentOwner == null || activeToken == null) {
            // Relocated host or first claim: rotate token so any stale duplicate controller item is rejected.
            activeToken = UUID.randomUUID();
            data.setClaimToken(activeToken);
        }
        return new MountedDomain(domainId, activeToken, data);
    }

    public static void releaseClaim(MinecraftServer server, UUID domainId, GlobalPos hostLocation) {
        releaseClaim(server.overworld().getDataStorage(), domainId, hostLocation);
    }

    public static void releaseClaim(SavedDataStorage storage, UUID domainId, GlobalPos hostLocation) {
        claims(storage).release(domainId, hostLocation);
    }

    public record MountedDomain(UUID domainId, UUID claimToken, EcoInfiniteStorageData data) {
    }
}
