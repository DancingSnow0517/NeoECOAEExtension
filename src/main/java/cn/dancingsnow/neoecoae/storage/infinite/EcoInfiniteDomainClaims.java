package cn.dancingsnow.neoecoae.storage.infinite;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.world.level.saveddata.SavedData;
import org.jspecify.annotations.Nullable;

/**
 * World-level bijective claim table mapping each infinite storage domain {@link UUID} to at most one
 * active host {@link GlobalPos}, preventing two hosts from mounting the same domain simultaneously.
 */
public final class EcoInfiniteDomainClaims extends SavedData {
    private record ClaimEntry(UUID domainId, GlobalPos location) {
        private static final Codec<ClaimEntry> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            UUIDUtil.CODEC.fieldOf("domain_id").forGetter(ClaimEntry::domainId),
            GlobalPos.CODEC.fieldOf("location").forGetter(ClaimEntry::location)
        ).apply(instance, ClaimEntry::new));
    }

    public static final Codec<EcoInfiniteDomainClaims> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        ClaimEntry.CODEC.listOf().optionalFieldOf("claims", List.of()).forGetter(EcoInfiniteDomainClaims::encodeEntries)
    ).apply(instance, EcoInfiniteDomainClaims::fromEntries));

    private final Map<UUID, GlobalPos> domainToPos = new HashMap<>();
    private final Map<GlobalPos, UUID> posToDomain = new HashMap<>();

    public EcoInfiniteDomainClaims() {
    }

    private static EcoInfiniteDomainClaims fromEntries(List<ClaimEntry> entries) {
        EcoInfiniteDomainClaims claims = new EcoInfiniteDomainClaims();
        for (ClaimEntry entry : entries) {
            if (!claims.domainToPos.containsKey(entry.domainId()) && !claims.posToDomain.containsKey(entry.location())) {
                claims.domainToPos.put(entry.domainId(), entry.location());
                claims.posToDomain.put(entry.location(), entry.domainId());
            }
        }
        return claims;
    }

    private List<ClaimEntry> encodeEntries() {
        List<ClaimEntry> list = new ArrayList<>(domainToPos.size());
        for (Map.Entry<UUID, GlobalPos> entry : domainToPos.entrySet()) {
            list.add(new ClaimEntry(entry.getKey(), entry.getValue()));
        }
        return list;
    }

    public @Nullable GlobalPos locationOf(UUID domainId) {
        return domainToPos.get(domainId);
    }

    public @Nullable UUID domainAt(GlobalPos location) {
        return posToDomain.get(location);
    }

    /**
     * Binds {@code domainId} to {@code location} if neither is currently bound to a different partner.
     *
     * @return {@code true} if the binding is active after this call, {@code false} on conflict
     */
    public boolean bind(UUID domainId, GlobalPos location) {
        GlobalPos existingLocation = domainToPos.get(domainId);
        if (existingLocation != null && !existingLocation.equals(location)) {
            return false;
        }
        UUID existingDomain = posToDomain.get(location);
        if (existingDomain != null && !existingDomain.equals(domainId)) {
            return false;
        }
        if (location.equals(existingLocation)) {
            return true;
        }
        domainToPos.put(domainId, location);
        posToDomain.put(location, domainId);
        setDirty();
        return true;
    }

    /**
     * Releases the binding for {@code domainId} only if it is currently owned by {@code location}.
     */
    public boolean release(UUID domainId, GlobalPos location) {
        GlobalPos current = domainToPos.get(domainId);
        if (!location.equals(current)) {
            return false;
        }
        domainToPos.remove(domainId);
        posToDomain.remove(location);
        setDirty();
        return true;
    }
}
