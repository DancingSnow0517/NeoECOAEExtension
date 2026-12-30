package cn.dancingsnow.neoecoae.registration;

import appeng.api.stacks.AEKeyType;
import cn.dancingsnow.neoecoae.api.registry.NERegistries;
import cn.dancingsnow.neoecoae.api.storage.EcoCellType;
import cn.dancingsnow.neoecoae.api.storage.InfiniteEcoCellType;
import cn.dancingsnow.neoecoae.api.storage.KeyedEcoCellType;
import cn.dancingsnow.neoecoae.api.storage.PrimaryEcoCellType;
import cn.dancingsnow.neoecoae.api.storage.SingularityEcoCellType;
import dev.anvilcraft.lib.v2.registrum.AbstractRegistrum;
import dev.anvilcraft.lib.v2.registrum.builders.AbstractBuilder;
import dev.anvilcraft.lib.v2.registrum.builders.BuilderCallback;
import dev.anvilcraft.lib.v2.registrum.providers.ProviderType;
import dev.anvilcraft.lib.v2.registrum.util.entry.RegistryEntry;
import java.util.Objects;
import java.util.function.Supplier;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.registries.DeferredHolder;
import org.jspecify.annotations.Nullable;

/**
 * Registrum builders for registering {@link EcoCellType} entries into {@link NERegistries#ECO_CELL_TYPE}:
 * <ul>
 *   <li>{@link Primary} for canonical byte/type channels ({@link PrimaryEcoCellType})</li>
 *   <li>{@link Singularity} for unbounded-capacity, finite-type channels ({@link SingularityEcoCellType})</li>
 *   <li>{@link Infinite} for keyless infinite-resource channels ({@link InfiniteEcoCellType})</li>
 * </ul>
 */
public abstract class EcoCellTypeBuilder<
    T extends EcoCellType,
    P,
    SELF extends EcoCellTypeBuilder<T, P, SELF>
> extends AbstractBuilder<EcoCellType, T, P, SELF> {
    protected Component displayName;
    protected int accentColor = 0xFF3CABFF;
    protected @Nullable Integer titleColor = null;
    protected @Nullable Identifier iconTexture = null;
    protected boolean visible = true;

    protected EcoCellTypeBuilder(
        AbstractRegistrum<?> owner,
        P parent,
        String name,
        BuilderCallback callback
    ) {
        super(owner, parent, name, callback, NERegistries.Keys.ECO_CELL_TYPE);
        this.displayName = Component.translatable("cell_type." + owner.getModid() + "." + name);
    }

    @SuppressWarnings("unchecked")
    protected final SELF self() {
        return (SELF) this;
    }

    public SELF displayName(Component displayName) {
        this.displayName = Objects.requireNonNull(displayName, "displayName");
        return self();
    }

    public SELF accentColor(int accentColor) {
        this.accentColor = accentColor;
        return self();
    }

    public SELF titleColor(int titleColor) {
        this.titleColor = titleColor;
        return self();
    }

    public SELF iconTexture(@Nullable Identifier iconTexture) {
        this.iconTexture = iconTexture;
        return self();
    }

    public SELF visible(boolean visible) {
        this.visible = visible;
        return self();
    }

    public SELF lang(String name) {
        String key = "cell_type." + getOwner().getModid() + "." + getName();
        return setData(ProviderType.LANG, (ctx, prov) -> prov.add(key, name));
    }

    protected final int resolvedTitleColor() {
        return titleColor != null ? titleColor : accentColor;
    }

    @Override
    protected RegistryEntry<EcoCellType, T> createEntryWrapper(DeferredHolder<EcoCellType, T> delegate) {
        return new EcoCellTypeEntry<>(getOwner(), delegate);
    }

    @Override
    public EcoCellTypeEntry<T> register() {
        return (EcoCellTypeEntry<T>) super.register();
    }

    public abstract static class Keyed<
        T extends KeyedEcoCellType,
        P,
        SELF extends Keyed<T, P, SELF>
    > extends EcoCellTypeBuilder<T, P, SELF> {
        protected final Supplier<AEKeyType> keyTypeSupplier;
        protected int maxTypes = 63;

        protected Keyed(
            AbstractRegistrum<?> owner,
            P parent,
            String name,
            BuilderCallback callback,
            Supplier<AEKeyType> keyTypeSupplier
        ) {
            super(owner, parent, name, callback);
            this.keyTypeSupplier = Objects.requireNonNull(keyTypeSupplier, "keyTypeSupplier");
        }

        public SELF maxTypes(int maxTypes) {
            this.maxTypes = maxTypes;
            return self();
        }
    }

    public static final class Primary<P> extends Keyed<PrimaryEcoCellType, P, Primary<P>> {
        public Primary(
            AbstractRegistrum<?> owner,
            P parent,
            String name,
            BuilderCallback callback,
            Supplier<AEKeyType> keyTypeSupplier
        ) {
            super(owner, parent, name, callback, keyTypeSupplier);
        }

        @Override
        protected PrimaryEcoCellType createEntry() {
            return new PrimaryEcoCellType(
                keyTypeSupplier,
                displayName,
                maxTypes,
                accentColor,
                resolvedTitleColor(),
                iconTexture,
                visible
            );
        }
    }

    public static final class Singularity<P> extends Keyed<SingularityEcoCellType, P, Singularity<P>> {
        public Singularity(
            AbstractRegistrum<?> owner,
            P parent,
            String name,
            BuilderCallback callback,
            Supplier<AEKeyType> keyTypeSupplier
        ) {
            super(owner, parent, name, callback, keyTypeSupplier);
        }

        @Override
        protected SingularityEcoCellType createEntry() {
            return new SingularityEcoCellType(
                keyTypeSupplier,
                displayName,
                maxTypes,
                accentColor,
                resolvedTitleColor(),
                iconTexture,
                visible
            );
        }
    }

    public static final class Infinite<P> extends EcoCellTypeBuilder<InfiniteEcoCellType, P, Infinite<P>> {
        public Infinite(
            AbstractRegistrum<?> owner,
            P parent,
            String name,
            BuilderCallback callback
        ) {
            super(owner, parent, name, callback);
        }

        @Override
        protected InfiniteEcoCellType createEntry() {
            return new InfiniteEcoCellType(
                displayName,
                accentColor,
                resolvedTitleColor(),
                iconTexture,
                visible
            );
        }
    }
}
