package cn.dancingsnow.neoecoae.util;

import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import org.jspecify.annotations.Nullable;

/**
 * Immutable 27-slot exact-{@link AEKey} allowlist for the ECO Storage Interface.
 *
 * <p>An empty configuration accepts all keys. If at least one slot is configured (even if its
 * originating mod was removed, tracked via {@code configured}), only exact matches pass.
 */
public final class StorageFilterSlots implements Predicate<AEKey> {
    public static final int SLOTS = 27;
    public static final StorageFilterSlots EMPTY = new StorageFilterSlots(Map.of(), false);

    public static final Codec<StorageFilterSlots> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        Codec.unboundedMap(Codec.STRING, GenericStack.CODEC)
            .optionalFieldOf("entries", Map.of())
            .forGetter(StorageFilterSlots::encodeEntries),
        Codec.BOOL
            .optionalFieldOf("configured", false)
            .forGetter(StorageFilterSlots::isConfigured)
    ).apply(instance, StorageFilterSlots::fromEncoded));

    public static final StreamCodec<RegistryFriendlyByteBuf, StorageFilterSlots> STREAM_CODEC = StreamCodec.composite(
        ByteBufCodecs.map(HashMap::new, ByteBufCodecs.VAR_INT, GenericStack.STREAM_CODEC),
        StorageFilterSlots::toGenericMap,
        ByteBufCodecs.BOOL,
        StorageFilterSlots::isConfigured,
        StorageFilterSlots::fromGenericMap
    );

    private final Map<Integer, AEKey> slots;
    private final Set<AEKey> keySet;
    private final boolean configured;

    private StorageFilterSlots(Map<Integer, AEKey> slots, boolean configured) {
        this.slots = Collections.unmodifiableMap(slots);
        this.keySet = slots.isEmpty() ? Set.of() : Set.copyOf(slots.values());
        this.configured = configured || !slots.isEmpty();
    }

    public static StorageFilterSlots of(Map<Integer, AEKey> slots) {
        if (slots.isEmpty()) {
            return EMPTY;
        }
        Map<Integer, AEKey> clean = new HashMap<>();
        for (Map.Entry<Integer, AEKey> entry : slots.entrySet()) {
            int slot = entry.getKey();
            AEKey key = entry.getValue();
            if (slot >= 0 && slot < SLOTS && key != null) {
                clean.put(slot, key);
            }
        }
        return clean.isEmpty() ? EMPTY : new StorageFilterSlots(clean, true);
    }

    public boolean isConfigured() {
        return configured;
    }

    public boolean isEmpty() {
        return !configured;
    }

    public @Nullable AEKey get(int slot) {
        return slots.get(slot);
    }

    public Map<Integer, AEKey> slots() {
        return slots;
    }

    public StorageFilterSlots withSlot(int slot, @Nullable AEKey key) {
        if (slot < 0 || slot >= SLOTS) {
            throw new IllegalArgumentException("Invalid storage filter slot: " + slot);
        }
        AEKey existing = slots.get(slot);
        if (Objects.equals(existing, key) && (key != null || slots.isEmpty() == !configured)) {
            return this;
        }
        Map<Integer, AEKey> copy = new HashMap<>(slots);
        if (key == null) {
            copy.remove(slot);
        } else {
            copy.put(slot, key);
        }
        return copy.isEmpty() ? EMPTY : new StorageFilterSlots(copy, true);
    }

    public StorageFilterSlots cleared() {
        return EMPTY;
    }

    @Override
    public boolean test(AEKey key) {
        return !configured || keySet.contains(key);
    }

    private Map<String, GenericStack> encodeEntries() {
        if (slots.isEmpty()) {
            return Map.of();
        }
        Map<String, GenericStack> out = new HashMap<>(slots.size());
        for (Map.Entry<Integer, AEKey> entry : slots.entrySet()) {
            out.put(Integer.toString(entry.getKey()), new GenericStack(entry.getValue(), 1L));
        }
        return out;
    }

    private Map<Integer, GenericStack> toGenericMap() {
        if (slots.isEmpty()) {
            return Map.of();
        }
        Map<Integer, GenericStack> out = new HashMap<>(slots.size());
        for (Map.Entry<Integer, AEKey> entry : slots.entrySet()) {
            out.put(entry.getKey(), new GenericStack(entry.getValue(), 1L));
        }
        return out;
    }

    private static StorageFilterSlots fromEncoded(Map<String, GenericStack> raw, boolean configured) {
        if (raw.isEmpty()) {
            return configured ? new StorageFilterSlots(Map.of(), true) : EMPTY;
        }
        Map<Integer, AEKey> parsed = new HashMap<>(raw.size());
        for (Map.Entry<String, GenericStack> entry : raw.entrySet()) {
            try {
                int slot = Integer.parseInt(entry.getKey());
                if (slot >= 0 && slot < SLOTS && entry.getValue() != null) {
                    parsed.put(slot, entry.getValue().what());
                }
            } catch (NumberFormatException ignored) {
                // Ignore malformed keys.
            }
        }
        return parsed.isEmpty() && !configured ? EMPTY : new StorageFilterSlots(parsed, configured || !parsed.isEmpty());
    }

    private static StorageFilterSlots fromGenericMap(Map<Integer, GenericStack> raw, boolean configured) {
        if (raw.isEmpty()) {
            return configured ? new StorageFilterSlots(Map.of(), true) : EMPTY;
        }
        Map<Integer, AEKey> parsed = new HashMap<>(raw.size());
        for (Map.Entry<Integer, GenericStack> entry : raw.entrySet()) {
            int slot = entry.getKey();
            if (slot >= 0 && slot < SLOTS && entry.getValue() != null) {
                parsed.put(slot, entry.getValue().what());
            }
        }
        return parsed.isEmpty() && !configured ? EMPTY : new StorageFilterSlots(parsed, configured || !parsed.isEmpty());
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }
        if (!(obj instanceof StorageFilterSlots other)) {
            return false;
        }
        return configured == other.configured && slots.equals(other.slots);
    }

    @Override
    public int hashCode() {
        return Objects.hash(slots, configured);
    }

    public Set<AEKey> uniqueKeys() {
        return new HashSet<>(keySet);
    }
}
