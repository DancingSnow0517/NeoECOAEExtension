package cn.dancingsnow.neoecoae.storage.infinite;

import appeng.api.config.Actionable;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.AEKeyType;
import appeng.api.stacks.KeyCounter;
import cn.dancingsnow.neoecoae.api.math.ExactAmount;
import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.objects.Object2ObjectLinkedOpenHashMap;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.saveddata.SavedData;
import org.jspecify.annotations.Nullable;

/**
 * World-owned {@link SavedData} backing one L9 ECO Infinite Storage Domain.
 *
 * <p>Stores exact arbitrary-precision quantities via {@link ExactAmount} (zero {@code BigInteger},
 * primitive {@code long} fast path below {@code 2^64}), maintains O(channels) incremental per-channel
 * statistics, preserves undecodable third-party entries verbatim across reloads, and enforces single-token
 * host ownership claims to prevent item/controller duplication exploits.
 */
public final class EcoInfiniteStorageData extends SavedData {
    public static final int FORMAT_VERSION = 1;
    public static final long L9_BYTES_PER_TYPE = 1L << (12 + 3);

    public record ChannelUsage(
        AEKeyType keyType,
        long storedTypes,
        ExactAmount storedAmount,
        ExactAmount usedBytes
    ) {
    }

    private record DecodedEntry(AEKey key, ExactAmount amount) {
        private static final Codec<DecodedEntry> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            AEKey.CODEC.fieldOf("key").forGetter(DecodedEntry::key),
            ExactAmount.CODEC.fieldOf("amount").forGetter(DecodedEntry::amount)
        ).apply(instance, DecodedEntry::new));
    }

    private static final Codec<Either<DecodedEntry, CompoundTag>> ENTRY_CODEC =
        Codec.either(DecodedEntry.CODEC, CompoundTag.CODEC);

    public static final Codec<EcoInfiniteStorageData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        Codec.INT.optionalFieldOf("version", FORMAT_VERSION).forGetter(data -> FORMAT_VERSION),
        ENTRY_CODEC.listOf().optionalFieldOf("entries", List.of()).forGetter(EcoInfiniteStorageData::encodeEntries),
        UUIDUtil.CODEC.optionalFieldOf("claim_token").forGetter(data -> java.util.Optional.ofNullable(data.claimToken))
    ).apply(instance, (version, entries, claimTokenOpt) -> fromDecoded(entries, claimTokenOpt.orElse(null))));

    private final Object2ObjectLinkedOpenHashMap<AEKey, ExactAmount> amounts = new Object2ObjectLinkedOpenHashMap<>();
    private final List<CompoundTag> rawEntries = new ArrayList<>();
    private final Map<AEKeyType, MutableChannelStats> channelStats = new HashMap<>();
    private @Nullable UUID claimToken;
    private long revision = 0L;
    private List<ChannelUsage> cachedChannelUsages = List.of();
    private ExactAmount cachedTotalUsedBytes = ExactAmount.ZERO;
    private boolean statsDirty = true;

    public EcoInfiniteStorageData() {
    }

    private static EcoInfiniteStorageData fromDecoded(
        List<Either<DecodedEntry, CompoundTag>> entries,
        @Nullable UUID claimToken
    ) {
        EcoInfiniteStorageData data = new EcoInfiniteStorageData();
        data.claimToken = claimToken;
        for (Either<DecodedEntry, CompoundTag> entry : entries) {
            entry.ifLeft(decoded -> {
                if (decoded.amount().isPositive()) {
                    data.mergeInitial(decoded.key(), decoded.amount());
                }
            }).ifRight(raw -> data.rawEntries.add(raw.copy()));
        }
        data.statsDirty = true;
        return data;
    }

    private void mergeInitial(AEKey key, ExactAmount amount) {
        ExactAmount previous = amounts.get(key);
        ExactAmount next = previous == null ? amount : previous.add(amount);
        amounts.put(key, next);
        MutableChannelStats stats = channelStats.computeIfAbsent(key.getType(), ignored -> new MutableChannelStats());
        if (previous == null) {
            stats.types++;
        }
        stats.totalAmount = stats.totalAmount.add(amount);
    }

    private List<Either<DecodedEntry, CompoundTag>> encodeEntries() {
        List<Either<DecodedEntry, CompoundTag>> result = new ArrayList<>(amounts.size() + rawEntries.size());
        for (Map.Entry<AEKey, ExactAmount> entry : amounts.entrySet()) {
            if (entry.getValue().isPositive()) {
                result.add(Either.left(new DecodedEntry(entry.getKey(), entry.getValue())));
            }
        }
        for (CompoundTag raw : rawEntries) {
            result.add(Either.right(raw.copy()));
        }
        return result;
    }

    public long insert(AEKey key, long amount, Actionable mode) {
        if (amount <= 0L) {
            return 0L;
        }
        if (mode == Actionable.MODULATE) {
            addExact(key, ExactAmount.of(amount));
        }
        return amount;
    }

    public ExactAmount insertExact(AEKey key, ExactAmount amount, Actionable mode) {
        if (amount.isZero()) {
            return ExactAmount.ZERO;
        }
        if (mode == Actionable.MODULATE) {
            addExact(key, amount);
        }
        return amount;
    }

    private void addExact(AEKey key, ExactAmount delta) {
        ExactAmount previous = amounts.get(key);
        ExactAmount next = previous == null ? delta : previous.add(delta);
        amounts.put(key, next);
        MutableChannelStats stats = channelStats.computeIfAbsent(key.getType(), ignored -> new MutableChannelStats());
        if (previous == null) {
            stats.types++;
        }
        stats.totalAmount = stats.totalAmount.add(delta);
        statsDirty = true;
        revision++;
        setDirty();
    }

    public long extract(AEKey key, long amount, Actionable mode) {
        if (amount <= 0L) {
            return 0L;
        }
        ExactAmount current = amounts.get(key);
        if (current == null || current.isZero()) {
            return 0L;
        }
        long extracted = Math.min(amount, current.toLongClamped());
        if (extracted <= 0L || mode == Actionable.SIMULATE) {
            return extracted;
        }
        ExactAmount remaining = current.subtract(extracted);
        MutableChannelStats stats = channelStats.get(key.getType());
        if (remaining.isZero()) {
            amounts.remove(key);
            if (stats != null) {
                stats.totalAmount = stats.totalAmount.subtractSaturating(ExactAmount.of(extracted));
                if (--stats.types <= 0L) {
                    channelStats.remove(key.getType());
                }
            }
        } else {
            amounts.put(key, remaining);
            if (stats != null) {
                stats.totalAmount = stats.totalAmount.subtractSaturating(ExactAmount.of(extracted));
            }
        }
        statsDirty = true;
        revision++;
        setDirty();
        return extracted;
    }

    public ExactAmount exactAmount(AEKey key) {
        ExactAmount amount = amounts.get(key);
        return amount == null ? ExactAmount.ZERO : amount;
    }

    public boolean contains(AEKey key) {
        ExactAmount amount = amounts.get(key);
        return amount != null && amount.isPositive();
    }

    public void getAvailableStacks(KeyCounter out) {
        boolean empty = out.isEmpty();
        for (Map.Entry<AEKey, ExactAmount> entry : amounts.entrySet()) {
            long visible = entry.getValue().toLongClamped();
            if (visible <= 0L) {
                continue;
            }
            if (empty) {
                out.set(entry.getKey(), visible);
            } else {
                long existing = out.get(entry.getKey());
                long headroom = existing > 0L ? Long.MAX_VALUE - existing : Long.MAX_VALUE;
                if (headroom > 0L) {
                    out.add(entry.getKey(), Math.min(visible, headroom));
                }
            }
        }
    }

    public boolean isEmpty() {
        return amounts.isEmpty() && rawEntries.isEmpty();
    }

    public int preservedRawEntryCount() {
        return rawEntries.size();
    }

    public long revision() {
        return revision;
    }

    public @Nullable UUID claimToken() {
        return claimToken;
    }

    public boolean acceptsClaim(@Nullable UUID token) {
        return claimToken == null || (token != null && claimToken.equals(token));
    }

    public void setClaimToken(UUID token) {
        if (!token.equals(this.claimToken)) {
            this.claimToken = token;
            setDirty();
        }
    }

    public List<ChannelUsage> channelUsages() {
        refreshStatsIfNeeded();
        return cachedChannelUsages;
    }

    public ExactAmount totalUsedBytes() {
        refreshStatsIfNeeded();
        return cachedTotalUsedBytes;
    }

    private void refreshStatsIfNeeded() {
        if (!statsDirty) {
            return;
        }
        List<ChannelUsage> usages = new ArrayList<>(channelStats.size());
        ExactAmount totalBytes = ExactAmount.ZERO;
        for (Map.Entry<AEKeyType, MutableChannelStats> entry : channelStats.entrySet()) {
            AEKeyType keyType = entry.getKey();
            MutableChannelStats stats = entry.getValue();
            if (stats.types <= 0L && stats.totalAmount.isZero()) {
                continue;
            }
            ExactAmount usedBytes = computeChannelUsedBytes(keyType, stats.types, stats.totalAmount);
            usages.add(new ChannelUsage(keyType, stats.types, stats.totalAmount, usedBytes));
            totalBytes = totalBytes.add(usedBytes);
        }
        cachedChannelUsages = List.copyOf(usages);
        cachedTotalUsedBytes = totalBytes;
        statsDirty = false;
    }

    public static ExactAmount computeChannelUsedBytes(AEKeyType keyType, long storedTypes, ExactAmount storedAmount) {
        ExactAmount amountPerByte = ExactAmount.of(Math.max(1, keyType.getAmountPerByte()));
        ExactAmount contentBytes = storedAmount.isZero() ? ExactAmount.ZERO : storedAmount.divideCeil(amountPerByte);
        ExactAmount typeOverhead = ExactAmount.of(Math.max(0L, storedTypes)).multiply(L9_BYTES_PER_TYPE);
        return contentBytes.add(typeOverhead);
    }

    private static final class MutableChannelStats {
        private long types = 0L;
        private ExactAmount totalAmount = ExactAmount.ZERO;
    }
}
