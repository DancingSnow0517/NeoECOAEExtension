package cn.dancingsnow.neoecoae.api.storage;

import java.util.Objects;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

/**
 * Non-keyed infinite-resource channel implementation for fixed-resource and creative infinite
 * matrices (which supply keys across arbitrary {@code AEKeyType}s with no byte or type capacity).
 */
public final class InfiniteEcoCellType implements EcoCellType {
    private final Component displayName;
    private final int accentColor;
    private final int titleColor;
    private final @Nullable Identifier iconTexture;
    private final boolean visible;

    public InfiniteEcoCellType(
        Component displayName,
        int accentColor,
        int titleColor,
        @Nullable Identifier iconTexture,
        boolean visible
    ) {
        this.displayName = Objects.requireNonNull(displayName, "displayName");
        this.accentColor = accentColor;
        this.titleColor = titleColor;
        this.iconTexture = iconTexture;
        this.visible = visible;
    }

    @Override
    public Component displayName() {
        return displayName;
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
        return CardStyle.INFINITE_RESOURCES;
    }
}
