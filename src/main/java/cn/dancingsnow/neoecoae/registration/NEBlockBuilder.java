package cn.dancingsnow.neoecoae.registration;

import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import dev.anvilcraft.lib.v2.registrum.builders.AbstractBlockBuilder;
import dev.anvilcraft.lib.v2.registrum.builders.BuilderCallback;
import dev.anvilcraft.lib.v2.registrum.providers.ProviderType;
import dev.anvilcraft.lib.v2.util.nullness.NonNullBiFunction;
import dev.anvilcraft.lib.v2.util.nullness.NonNullFunction;
import dev.anvilcraft.lib.v2.util.nullness.NonNullSupplier;
import java.util.function.Supplier;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelDispatcher;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;

/**
 * {@link AbstractBlockBuilder} subclass adding {@link #ecoItem()} / {@link #ecoItem(NonNullBiFunction)}
 * (returning {@link NEItemBuilder}) and shorthand creative-tab ordering helpers
 * ({@link #simpleItemFirst()}, {@link #simpleItemBefore(Supplier)}, {@link #simpleItemAfter(Supplier)})
 * while preserving full fluent chaining via CRTP.
 */
@SuppressWarnings("unused")
public class NEBlockBuilder<T extends Block, P> extends AbstractBlockBuilder<T, P, NEBlockBuilder<T, P>> {
    private final NERegistrum neOwner;

    protected NEBlockBuilder(
        NERegistrum owner,
        P parent,
        String name,
        BuilderCallback callback,
        NonNullFunction<BlockBehaviour.Properties, T> factory,
        NonNullSupplier<BlockBehaviour.Properties> initialProperties
    ) {
        super(owner, parent, name, callback, factory, initialProperties);
        this.neOwner = owner;
    }

    public static <T extends Block, P> NEBlockBuilder<T, P> create(
        NERegistrum owner,
        P parent,
        String name,
        BuilderCallback callback,
        NonNullFunction<BlockBehaviour.Properties, T> factory
    ) {
        return new NEBlockBuilder<>(owner, parent, name, callback, factory, BlockBehaviour.Properties::of)
            .defaultBlockstate()
            .defaultLoot()
            .defaultLang();
    }

    public NEItemBuilder<BlockItem, NEBlockBuilder<T, P>> ecoItem() {
        return ecoItem(BlockItem::new);
    }

    public <I extends Item> NEItemBuilder<I, NEBlockBuilder<T, P>> ecoItem(
        NonNullBiFunction<? super T, Item.Properties, ? extends I> factory
    ) {
        return neOwner.<I, NEBlockBuilder<T, P>>ecoItem(self(), getName(), p -> factory.apply(getEntry(), p))
            .model(() -> (ctx, prov) -> {
                var model = getOwner().getDataProvider(ProviderType.BLOCKSTATE)
                    .map(g -> g.seenBlockstates.get(getEntry()))
                    .flatMap(BlockStateModelDispatcher::simpleModels)
                    .map(b -> b.models().get(""))
                    .flatMap(ub -> BlockStateModel.Unbaked.CODEC.encodeStart(JsonOps.INSTANCE, ub).result())
                    .filter(JsonElement::isJsonObject)
                    .map(j -> j.getAsJsonObject().get("model"))
                    .map(JsonElement::getAsString);
                model.ifPresent(s -> prov.createWithExistingModel(ctx.get(), Identifier.parse(s)));
            });
    }

    public NEBlockBuilder<T, P> simpleItemFirst() {
        return ecoItem().defaultLang().addFirst().build();
    }

    public NEBlockBuilder<T, P> simpleItemBefore(ItemLike anchor) {
        return ecoItem().defaultLang().addBefore(anchor).build();
    }

    public NEBlockBuilder<T, P> simpleItemBefore(Supplier<? extends ItemLike> anchor) {
        return ecoItem().defaultLang().addBefore(anchor).build();
    }

    public NEBlockBuilder<T, P> simpleItemAfter(ItemLike anchor) {
        return ecoItem().defaultLang().addAfter(anchor).build();
    }

    public NEBlockBuilder<T, P> simpleItemAfter(Supplier<? extends ItemLike> anchor) {
        return ecoItem().defaultLang().addAfter(anchor).build();
    }
}
