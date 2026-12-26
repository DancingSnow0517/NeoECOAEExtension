package cn.dancingsnow.neoecoae.api.component;

import appeng.api.orientation.RelativeSide;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * Immutable set of relative sides permitted for automatic output export.
 * Stored as a DataComponent for AE2 Memory Card copy/paste and persisted on machines that support side export.
 */
public final class AutoExportSides {
    private static final AutoExportSides ALL = new AutoExportSides(EnumSet.allOf(RelativeSide.class));
    private static final AutoExportSides NONE = new AutoExportSides(EnumSet.noneOf(RelativeSide.class));

    private static final Codec<RelativeSide> SIDE_CODEC = Codec.STRING.comapFlatMap(
        name -> {
            try {
                return DataResult.success(RelativeSide.valueOf(name.toUpperCase(Locale.ROOT)));
            } catch (IllegalArgumentException e) {
                return DataResult.error(() -> "Unknown RelativeSide: " + name);
            }
        },
        side -> side.name().toLowerCase(Locale.ROOT)
    );

    public static final Codec<AutoExportSides> CODEC = SIDE_CODEC.listOf()
        .xmap(AutoExportSides::of, AutoExportSides::toSortedList);

    public static final StreamCodec<ByteBuf, AutoExportSides> STREAM_CODEC = ByteBufCodecs.VAR_INT
        .map(AutoExportSides::fromMask, AutoExportSides::toMask);

    private final EnumSet<RelativeSide> sides;

    private AutoExportSides(EnumSet<RelativeSide> sides) {
        this.sides = sides;
    }

    public static AutoExportSides all() {
        return ALL;
    }

    public static AutoExportSides none() {
        return NONE;
    }

    public static AutoExportSides of(Collection<RelativeSide> sides) {
        EnumSet<RelativeSide> copy = EnumSet.noneOf(RelativeSide.class);
        copy.addAll(sides);
        if (copy.isEmpty()) {
            return NONE;
        }
        if (copy.size() == RelativeSide.values().length) {
            return ALL;
        }
        return new AutoExportSides(copy);
    }

    public static AutoExportSides fromMask(int mask) {
        EnumSet<RelativeSide> set = EnumSet.noneOf(RelativeSide.class);
        for (RelativeSide side : RelativeSide.values()) {
            if ((mask & (1 << side.ordinal())) != 0) {
                set.add(side);
            }
        }
        return of(set);
    }

    public int toMask() {
        int mask = 0;
        for (RelativeSide side : sides) {
            mask |= (1 << side.ordinal());
        }
        return mask;
    }

    public boolean contains(RelativeSide side) {
        return sides.contains(side);
    }

    public Set<RelativeSide> sides() {
        return Collections.unmodifiableSet(sides);
    }

    public AutoExportSides withToggled(RelativeSide side) {
        EnumSet<RelativeSide> next = EnumSet.copyOf(sides);
        if (!next.remove(side)) {
            next.add(side);
        }
        return of(next);
    }

    public AutoExportSides withSide(RelativeSide side, boolean enabled) {
        if (sides.contains(side) == enabled) {
            return this;
        }
        EnumSet<RelativeSide> next = EnumSet.copyOf(sides);
        if (enabled) {
            next.add(side);
        } else {
            next.remove(side);
        }
        return of(next);
    }

    private List<RelativeSide> toSortedList() {
        List<RelativeSide> list = new ArrayList<>(sides.size());
        for (RelativeSide side : RelativeSide.values()) {
            if (sides.contains(side)) {
                list.add(side);
            }
        }
        return list;
    }

    @Override
    public boolean equals(Object obj) {
        return this == obj || (obj instanceof AutoExportSides other && this.sides.equals(other.sides));
    }

    @Override
    public int hashCode() {
        return sides.hashCode();
    }

    @Override
    public String toString() {
        return "AutoExportSides" + sides;
    }
}
