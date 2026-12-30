package cn.dancingsnow.neoecoae.api.storage;

import appeng.api.stacks.AEKeyType;
import java.util.Objects;
import java.util.function.Supplier;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

/**
 * Primary byte/type storage channel implementation (Item, Fluid, Chemical, Quantum, and addon channels).
 *
 * <p>Accepts a lazy {@link Supplier} for {@link AEKeyType} so optional addon channels resolved via
 * {@code AEKeyTypes} do not touch AE2's key-type registry before AE2 completes initialization.</p>
 */
public final class PrimaryEcoCellType implements KeyedEcoCellType {
    private final Supplier<AEKeyType> keyTypeSupplier;
    private volatile @Nullable AEKeyType resolvedKeyType;
    private final Component displayName;
    private final int maxTypes;
    private final int accentColor;
    private final int titleColor;
    private final @Nullable Identifier iconTexture;
    private final boolean visible;

    public PrimaryEcoCellType(
        AEKeyType keyType,
        Component displayName,
        int maxTypes,
        int accentColor,
        int titleColor,
        @Nullable Identifier iconTexture,
        boolean visible
    ) {
        this(
            () -> Objects.requireNonNull(keyType, "keyType"),
            displayName,
            maxTypes,
            accentColor,
            titleColor,
            iconTexture,
            visible
        );
        this.resolvedKeyType = Objects.requireNonNull(keyType, "keyType");
    }

    public PrimaryEcoCellType(
        Supplier<AEKeyType> keyTypeSupplier,
        Component displayName,
        int maxTypes,
        int accentColor,
        int titleColor,
        @Nullable Identifier iconTexture,
        boolean visible
    ) {
        this.keyTypeSupplier = Objects.requireNonNull(keyTypeSupplier, "keyTypeSupplier");
        this.displayName = Objects.requireNonNull(displayName, "displayName");
        if (maxTypes < 1) {
            throw new IllegalArgumentException("maxTypes must be >= 1: " + maxTypes);
        }
        this.maxTypes = maxTypes;
        this.accentColor = accentColor;
        this.titleColor = titleColor;
        this.iconTexture = iconTexture;
        this.visible = visible;
    }

    @Override
    public AEKeyType keyType() {
        AEKeyType cached = this.resolvedKeyType;
        if (cached != null) {
            return cached;
        }
        AEKeyType resolved = Objects.requireNonNull(keyTypeSupplier.get(), "keyType");
        this.resolvedKeyType = resolved;
        return resolved;
    }

    @Override
    public Component displayName() {
        return displayName;
    }

    @Override
    public int maxTypes() {
        return maxTypes;
    }

    @Override
    public int accentColor() {
        return accentColor;
    }

    @Override
    public int titleColor() {
        return titleColor;
    }

    @Override
    public @Nullable Identifier iconTexture() {
        return iconTexture;
    }

    @Override
    public boolean visible() {
        return visible;
    }

    @Override
    public CardStyle cardStyle() {
        return CardStyle.STANDARD;
    }
}
