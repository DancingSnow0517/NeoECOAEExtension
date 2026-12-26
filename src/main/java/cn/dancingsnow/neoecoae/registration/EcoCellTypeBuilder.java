package cn.dancingsnow.neoecoae.registration;

import appeng.api.stacks.AEKeyType;
import cn.dancingsnow.neoecoae.api.registry.NERegistries;
import cn.dancingsnow.neoecoae.api.storage.EcoCellType;
import dev.anvilcraft.lib.v2.registrum.AbstractRegistrum;
import dev.anvilcraft.lib.v2.registrum.builders.AbstractBuilder;
import dev.anvilcraft.lib.v2.registrum.builders.BuilderCallback;
import dev.anvilcraft.lib.v2.registrum.util.entry.RegistryEntry;
import java.util.Objects;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.registries.DeferredHolder;

/**
 * Registrum builder for registering {@link EcoCellType} entries into {@link NERegistries#ECO_CELL_TYPE}.
 */
public final class EcoCellTypeBuilder<P>
    extends AbstractBuilder<EcoCellType, EcoCellType, P, EcoCellTypeBuilder<P>> {
    private final AEKeyType keyType;
    private Component displayName;
    private int maxTypes = 63;
    private int accentColor = 0xFF3CABFF;
    private boolean visible = true;

    public EcoCellTypeBuilder(
        AbstractRegistrum<?> owner,
        P parent,
        String name,
        BuilderCallback callback,
        AEKeyType keyType
    ) {
        super(owner, parent, name, callback, NERegistries.Keys.ECO_CELL_TYPE);
        this.keyType = Objects.requireNonNull(keyType, "keyType");
        this.displayName = Component.translatable("cell_type." + owner.getModid() + "." + name);
    }

    public EcoCellTypeBuilder<P> displayName(Component displayName) {
        this.displayName = Objects.requireNonNull(displayName, "displayName");
        return this;
    }

    public EcoCellTypeBuilder<P> maxTypes(int maxTypes) {
        this.maxTypes = maxTypes;
        return this;
    }

    public EcoCellTypeBuilder<P> accentColor(int accentColor) {
        this.accentColor = accentColor;
        return this;
    }

    public EcoCellTypeBuilder<P> visible(boolean visible) {
        this.visible = visible;
        return this;
    }

    @Override
    protected EcoCellType createEntry() {
        return new EcoCellType(keyType, displayName, maxTypes, accentColor, visible);
    }

    @Override
    protected RegistryEntry<EcoCellType, EcoCellType> createEntryWrapper(
        DeferredHolder<EcoCellType, EcoCellType> delegate
    ) {
        return new EcoCellTypeEntry(getOwner(), delegate);
    }

    @Override
    public EcoCellTypeEntry register() {
        return (EcoCellTypeEntry) super.register();
    }
}
