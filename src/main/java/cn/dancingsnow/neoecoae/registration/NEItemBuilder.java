package cn.dancingsnow.neoecoae.registration;

import cn.dancingsnow.neoecoae.registration.CreativeTabOrdering.PlacementKind;
import cn.dancingsnow.neoecoae.registration.CreativeTabOrdering.TabPlacement;
import dev.anvilcraft.lib.v2.registrum.builders.AbstractItemBuilder;
import dev.anvilcraft.lib.v2.registrum.builders.BuilderCallback;
import dev.anvilcraft.lib.v2.registrum.providers.DataGenContext;
import dev.anvilcraft.lib.v2.registrum.util.CreativeModeTabModifier;
import dev.anvilcraft.lib.v2.util.nullness.NonNullBiConsumer;
import dev.anvilcraft.lib.v2.util.nullness.NonNullFunction;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.ItemLike;
import org.jspecify.annotations.Nullable;

/**
 * {@link AbstractItemBuilder} subclass adding declarative creative tab ordering ({@link #addFirst()},
 * {@link #addBefore(Supplier)}, {@link #addAfter(Supplier)}) while preserving full fluent chaining
 * via CRTP without overriding standard builder methods.
 */
@SuppressWarnings("unused")
public class NEItemBuilder<T extends Item, P> extends AbstractItemBuilder<T, P, NEItemBuilder<T, P>> {
    private record PendingPlacement(
        PlacementKind kind,
        @Nullable Supplier<? extends ItemLike> anchor,
        CreativeModeTab.TabVisibility visibility
    ) {
    }

    private final NERegistrum neOwner;
    private final Map<ResourceKey<CreativeModeTab>, PendingPlacement> pendingPlacements = new LinkedHashMap<>();

    protected NEItemBuilder(
        NERegistrum owner,
        P parent,
        String name,
        BuilderCallback callback,
        NonNullFunction<Item.Properties, T> factory
    ) {
        super(owner, parent, name, callback, factory);
        this.neOwner = owner;
        onRegister(item -> {
            pendingPlacements.forEach((tab, pending) -> neOwner.addCreativeTabPlacement(
                tab,
                new TabPlacement(pending.kind(), pending.anchor(), item::getDefaultInstance, pending.visibility())
            ));
            pendingPlacements.clear();
        });
    }

    public static <T extends Item, P> NEItemBuilder<T, P> create(
        NERegistrum owner,
        P parent,
        String name,
        BuilderCallback callback,
        NonNullFunction<Item.Properties, T> factory
    ) {
        return new NEItemBuilder<>(owner, parent, name, callback, factory)
            .defaultModel()
            .defaultLang();
    }

    public NEItemBuilder<T, P> addFirst() {
        return addFirst(requireDefaultTab(), CreativeModeTab.TabVisibility.PARENT_AND_SEARCH_TABS);
    }

    public NEItemBuilder<T, P> addFirst(ResourceKey<CreativeModeTab> tab) {
        return addFirst(tab, CreativeModeTab.TabVisibility.PARENT_AND_SEARCH_TABS);
    }

    public NEItemBuilder<T, P> addFirst(
        ResourceKey<CreativeModeTab> tab,
        CreativeModeTab.TabVisibility visibility
    ) {
        return place(tab, PlacementKind.FIRST, null, visibility);
    }

    public NEItemBuilder<T, P> addBefore(ItemLike anchor) {
        Objects.requireNonNull(anchor, "anchor");
        return addBefore(requireDefaultTab(), () -> anchor, CreativeModeTab.TabVisibility.PARENT_AND_SEARCH_TABS);
    }

    public NEItemBuilder<T, P> addBefore(Supplier<? extends ItemLike> anchor) {
        return addBefore(requireDefaultTab(), anchor, CreativeModeTab.TabVisibility.PARENT_AND_SEARCH_TABS);
    }

    public NEItemBuilder<T, P> addBefore(ResourceKey<CreativeModeTab> tab, Supplier<? extends ItemLike> anchor) {
        return addBefore(tab, anchor, CreativeModeTab.TabVisibility.PARENT_AND_SEARCH_TABS);
    }

    public NEItemBuilder<T, P> addBefore(
        ResourceKey<CreativeModeTab> tab,
        Supplier<? extends ItemLike> anchor,
        CreativeModeTab.TabVisibility visibility
    ) {
        return place(tab, PlacementKind.BEFORE, Objects.requireNonNull(anchor, "anchor"), visibility);
    }

    public NEItemBuilder<T, P> addAfter(ItemLike anchor) {
        Objects.requireNonNull(anchor, "anchor");
        return addAfter(requireDefaultTab(), () -> anchor, CreativeModeTab.TabVisibility.PARENT_AND_SEARCH_TABS);
    }

    public NEItemBuilder<T, P> addAfter(Supplier<? extends ItemLike> anchor) {
        return addAfter(requireDefaultTab(), anchor, CreativeModeTab.TabVisibility.PARENT_AND_SEARCH_TABS);
    }

    public NEItemBuilder<T, P> addAfter(ResourceKey<CreativeModeTab> tab, Supplier<? extends ItemLike> anchor) {
        return addAfter(tab, anchor, CreativeModeTab.TabVisibility.PARENT_AND_SEARCH_TABS);
    }

    public NEItemBuilder<T, P> addAfter(
        ResourceKey<CreativeModeTab> tab,
        Supplier<? extends ItemLike> anchor,
        CreativeModeTab.TabVisibility visibility
    ) {
        return place(tab, PlacementKind.AFTER, Objects.requireNonNull(anchor, "anchor"), visibility);
    }

    private NEItemBuilder<T, P> place(
        ResourceKey<CreativeModeTab> tab,
        PlacementKind kind,
        @Nullable Supplier<? extends ItemLike> anchor,
        CreativeModeTab.TabVisibility visibility
    ) {
        Objects.requireNonNull(tab, "tab");
        // Remove any normal accept callback for this tab so the item is never inserted twice.
        super.removeTab(tab);
        pendingPlacements.put(tab, new PendingPlacement(kind, anchor, visibility));
        return self();
    }

    private ResourceKey<CreativeModeTab> requireDefaultTab() {
        return neOwner.currentDefaultCreativeTab();
    }

    @Override
    @Deprecated
    public NEItemBuilder<T, P> tab(ResourceKey<CreativeModeTab> tab, Consumer<CreativeModeTabModifier> modifier) {
        pendingPlacements.remove(tab);
        return super.tab(tab, modifier);
    }

    @Override
    public NEItemBuilder<T, P> tab(
        ResourceKey<CreativeModeTab> tab,
        NonNullBiConsumer<DataGenContext<Item, T>, CreativeModeTabModifier> modifier
    ) {
        pendingPlacements.remove(tab);
        return super.tab(tab, modifier);
    }

    @Override
    public NEItemBuilder<T, P> tab(ResourceKey<CreativeModeTab> tab) {
        pendingPlacements.remove(tab);
        return super.tab(tab);
    }

    @Override
    public NEItemBuilder<T, P> removeTab(ResourceKey<CreativeModeTab> tab) {
        pendingPlacements.remove(tab);
        return super.removeTab(tab);
    }
}
