package cn.dancingsnow.neoecoae.integration.common;

import appeng.api.stacks.AEKey;
import cn.dancingsnow.neoecoae.api.math.ExactAmount;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * Immutable stack DataComponent persisting arbitrary-precision {@link ExactAmount} entries for
 * finite-type, unbounded-capacity ECO storage matrices (such as BiggerAE2 Digital Singularity).
 */
public record EcoUnboundedCellContents(List<Entry> entries) {
    public static final int MAX_ENTRIES = 63;
    public static final EcoUnboundedCellContents EMPTY = new EcoUnboundedCellContents(List.of());

    public record Entry(AEKey key, ExactAmount amount) {
        public static final Codec<Entry> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            AEKey.CODEC.fieldOf("key").forGetter(Entry::key),
            ExactAmount.CODEC.fieldOf("amount").forGetter(Entry::amount)
        ).apply(instance, Entry::new));

        public static final StreamCodec<RegistryFriendlyByteBuf, Entry> STREAM_CODEC = StreamCodec.composite(
            AEKey.STREAM_CODEC,
            Entry::key,
            ExactAmount.STREAM_CODEC,
            Entry::amount,
            Entry::new
        );

        public Entry {
            Objects.requireNonNull(key, "key");
            Objects.requireNonNull(amount, "amount");
            if (!amount.isPositive()) {
                throw new IllegalArgumentException("Stored unbounded cell amount must be positive");
            }
        }
    }

    public static final Codec<EcoUnboundedCellContents> CODEC = Entry.CODEC.listOf(0, MAX_ENTRIES)
        .xmap(EcoUnboundedCellContents::new, EcoUnboundedCellContents::entries);

    public static final StreamCodec<RegistryFriendlyByteBuf, EcoUnboundedCellContents> STREAM_CODEC = StreamCodec.composite(
        Entry.STREAM_CODEC.apply(ByteBufCodecs.list(MAX_ENTRIES)),
        EcoUnboundedCellContents::entries,
        EcoUnboundedCellContents::new
    );

    public EcoUnboundedCellContents {
        entries = List.copyOf(entries);
        if (entries.size() > MAX_ENTRIES) {
            throw new IllegalArgumentException("Too many unbounded cell entries: " + entries.size());
        }
        Set<AEKey> unique = new LinkedHashSet<>(entries.size());
        for (Entry e : entries) {
            if (!unique.add(e.key())) {
                throw new IllegalArgumentException("Duplicate key in unbounded cell contents: " + e.key());
            }
        }
    }

    public boolean isEmpty() {
        return entries.isEmpty();
    }
}
