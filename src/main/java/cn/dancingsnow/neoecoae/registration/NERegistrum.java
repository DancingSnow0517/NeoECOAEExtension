package cn.dancingsnow.neoecoae.registration;

import appeng.api.stacks.AEKeyType;
import cn.dancingsnow.neoecoae.api.tier.EcoTierSpec;
import cn.dancingsnow.neoecoae.registration.CreativeTabOrdering.TabPlacement;
import com.google.common.collect.ArrayListMultimap;
import com.google.common.collect.ListMultimap;
import dev.anvilcraft.lib.v2.registrum.AbstractRegistrum;
import dev.anvilcraft.lib.v2.registrum.builders.NoConfigBuilder;
import dev.anvilcraft.lib.v2.util.nullness.NonNullFunction;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import org.jspecify.annotations.Nullable;

/**
 * Custom {@link AbstractRegistrum} subclass adding:
 * <ul>
 *   <li>Fluent builders for NeoECOAE's native registries ({@code ecoTier}, {@code workstationModule}, {@code ecoCellType})</li>
 *   <li>{@link NEItemBuilder} ({@code ecoItem}) and {@link NEBlockBuilder} ({@code ecoBlock}) extending
 *       {@code AbstractItemBuilder} / {@code AbstractBlockBuilder} directly for CRTP fluent chaining and
 *       declarative creative-tab ordering ({@code addFirst}, {@code addBefore}, {@code addAfter})</li>
 *   <li>{@link NECreativeTabBuilder} via {@link #defaultCreativeTab(String, Supplier)} with {@code .lang(title)}</li>
 * </ul>
 */
public final class NERegistrum extends AbstractRegistrum<NERegistrum> {
    private ResourceKey<CreativeModeTab> currentDefaultCreativeTab = CreativeModeTabs.SEARCH;
    private final ListMultimap<ResourceKey<CreativeModeTab>, TabPlacement> tabPlacements = ArrayListMultimap.create();

    private NERegistrum(String modid) {
        super(modid);
    }

    public static NERegistrum create(String modid) {
        NERegistrum registrum = new NERegistrum(modid);
        ModList.get()
            .getModContainerById(modid)
            .map(ModContainer::getEventBus)
            .ifPresentOrElse(
                registrum::registerEventListeners,
                () -> {
                    throw new IllegalStateException("Cannot find mod container event bus for modid: " + modid);
                }
            );
        return registrum;
    }

    public ResourceKey<CreativeModeTab> currentDefaultCreativeTab() {
        return currentDefaultCreativeTab;
    }

    @Override
    public NERegistrum defaultCreativeTab(@Nullable ResourceKey<CreativeModeTab> creativeModeTab) {
        ResourceKey<CreativeModeTab> resolved = Objects.requireNonNullElse(creativeModeTab, CreativeModeTabs.SEARCH);
        this.currentDefaultCreativeTab = resolved;
        return super.defaultCreativeTab(resolved);
    }

    @Override
    public <P> NoConfigBuilder<CreativeModeTab, CreativeModeTab, P> defaultCreativeTab(
        P parent,
        String name,
        Consumer<CreativeModeTab.Builder> config
    ) {
        this.currentDefaultCreativeTab = ResourceKey.create(
            Registries.CREATIVE_MODE_TAB,
            Identifier.fromNamespaceAndPath(getModid(), name)
        );
        return super.defaultCreativeTab(parent, name, config);
    }

    /**
     * Registers a {@link CreativeModeTab} via {@link NECreativeTabBuilder} (supporting {@code .lang(title)})
     * and sets it as the default creative tab for subsequent item/block registrations.
     */
    public NECreativeTabBuilder<NERegistrum> ecoDefaultCreativeTab(String name, ItemLike icon) {
        return ecoDefaultCreativeTab(name, () -> icon);
    }

    /**
     * Registers a {@link CreativeModeTab} via {@link NECreativeTabBuilder} (supporting {@code .lang(title)})
     * and sets it as the default creative tab for subsequent item/block registrations.
     */
    public NECreativeTabBuilder<NERegistrum> ecoDefaultCreativeTab(String name, Supplier<ItemLike> icon) {
        NECreativeTabBuilder<NERegistrum> builder = ecoCreativeTab(self(), name, icon);
        defaultCreativeTab(ResourceKey.create(
            Registries.CREATIVE_MODE_TAB,
            Identifier.fromNamespaceAndPath(getModid(), name)
        ));
        return builder;
    }

    public NECreativeTabBuilder<NERegistrum> ecoCreativeTab(String name, ItemLike icon) {
        return ecoCreativeTab(self(), name, () -> icon);
    }

    public NECreativeTabBuilder<NERegistrum> ecoCreativeTab(String name, Supplier<ItemLike> icon) {
        return ecoCreativeTab(self(), name, icon);
    }

    public <P> NECreativeTabBuilder<P> ecoCreativeTab(P parent, String name, Supplier<ItemLike> icon) {
        return entry(name, callback -> NECreativeTabBuilder.create(this, parent, name, callback, icon));
    }

    // Extended CRTP item & block builders with creative-tab ordering

    public <T extends Item> NEItemBuilder<T, NERegistrum> ecoItem(NonNullFunction<Item.Properties, T> factory) {
        return ecoItem(self(), factory);
    }

    public <T extends Item> NEItemBuilder<T, NERegistrum> ecoItem(
        String name,
        NonNullFunction<Item.Properties, T> factory
    ) {
        return ecoItem(self(), name, factory);
    }

    public <T extends Item, P> NEItemBuilder<T, P> ecoItem(P parent, NonNullFunction<Item.Properties, T> factory) {
        return ecoItem(parent, currentName(), factory);
    }

    public <T extends Item, P> NEItemBuilder<T, P> ecoItem(
        P parent,
        String name,
        NonNullFunction<Item.Properties, T> factory
    ) {
        return entry(
            name,
            callback -> NEItemBuilder.create(this, parent, name, callback, factory)
                .tab(this.currentDefaultCreativeTab)
        );
    }

    public <T extends Block> NEBlockBuilder<T, NERegistrum> ecoBlock(NonNullFunction<BlockBehaviour.Properties, T> factory) {
        return ecoBlock(self(), factory);
    }

    public <T extends Block> NEBlockBuilder<T, NERegistrum> ecoBlock(
        String name,
        NonNullFunction<BlockBehaviour.Properties, T> factory
    ) {
        return ecoBlock(self(), name, factory);
    }

    public <T extends Block, P> NEBlockBuilder<T, P> ecoBlock(
        P parent,
        NonNullFunction<BlockBehaviour.Properties, T> factory
    ) {
        return ecoBlock(parent, currentName(), factory);
    }

    public <T extends Block, P> NEBlockBuilder<T, P> ecoBlock(
        P parent,
        String name,
        NonNullFunction<BlockBehaviour.Properties, T> factory
    ) {
        return entry(name, callback -> NEBlockBuilder.create(this, parent, name, callback, factory));
    }

    void addCreativeTabPlacement(ResourceKey<CreativeModeTab> tab, TabPlacement placement) {
        tabPlacements.put(tab, placement);
    }

    @Override
    protected void onBuildCreativeModeTabContents(BuildCreativeModeTabContentsEvent event) {
        super.onBuildCreativeModeTabContents(event);
        CreativeTabOrdering.apply(event, tabPlacements.get(event.getTabKey()));
    }

    // Custom NeoECOAE registries

    public EcoTierBuilder<NERegistrum> ecoTier(String name, int level) {
        return ecoTier(self(), name, level);
    }

    public <P> EcoTierBuilder<P> ecoTier(P parent, String name, int level) {
        return entry(name, callback -> new EcoTierBuilder<>(this, parent, name, callback, level));
    }

    public <P> EcoTierBuilder<P> ecoTier(P parent, String name, EcoTierSpec preset) {
        return entry(name, callback -> new EcoTierBuilder<>(this, parent, name, callback, preset));
    }

    public WorkstationModuleBuilder<NERegistrum> workstationModule(
        String name,
        Supplier<? extends ItemLike> moduleItem
    ) {
        return workstationModule(self(), name, moduleItem);
    }

    public <P> WorkstationModuleBuilder<P> workstationModule(
        P parent,
        String name,
        Supplier<? extends ItemLike> moduleItem
    ) {
        return entry(name, callback -> new WorkstationModuleBuilder<>(this, parent, name, callback, moduleItem));
    }

    public EcoCellTypeBuilder.Primary<NERegistrum> ecoCellType(String name, AEKeyType keyType) {
        return ecoCellType(self(), name, keyType);
    }

    public EcoCellTypeBuilder.Primary<NERegistrum> ecoCellType(String name, Supplier<AEKeyType> keyTypeSupplier) {
        return ecoCellType(self(), name, keyTypeSupplier);
    }

    public <P> EcoCellTypeBuilder.Primary<P> ecoCellType(P parent, String name, AEKeyType keyType) {
        return entry(name, callback -> new EcoCellTypeBuilder.Primary<>(this, parent, name, callback, () -> keyType));
    }

    public <P> EcoCellTypeBuilder.Primary<P> ecoCellType(P parent, String name, Supplier<AEKeyType> keyTypeSupplier) {
        return entry(name, callback -> new EcoCellTypeBuilder.Primary<>(this, parent, name, callback, keyTypeSupplier));
    }

    public EcoCellTypeBuilder.Singularity<NERegistrum> ecoSingularityCellType(
        String name,
        Supplier<AEKeyType> keyTypeSupplier
    ) {
        return ecoSingularityCellType(self(), name, keyTypeSupplier);
    }

    public <P> EcoCellTypeBuilder.Singularity<P> ecoSingularityCellType(
        P parent,
        String name,
        Supplier<AEKeyType> keyTypeSupplier
    ) {
        return entry(name, callback -> new EcoCellTypeBuilder.Singularity<>(this, parent, name, callback, keyTypeSupplier));
    }

    public EcoCellTypeBuilder.Infinite<NERegistrum> ecoInfiniteCellType(String name) {
        return ecoInfiniteCellType(self(), name);
    }

    public <P> EcoCellTypeBuilder.Infinite<P> ecoInfiniteCellType(P parent, String name) {
        return entry(name, callback -> new EcoCellTypeBuilder.Infinite<>(this, parent, name, callback));
    }
}
