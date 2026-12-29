package cn.dancingsnow.neoecoae.registration;

import dev.anvilcraft.lib.v2.registrum.AbstractRegistrum;
import dev.anvilcraft.lib.v2.registrum.builders.AbstractCreativeTabBuilder;
import dev.anvilcraft.lib.v2.registrum.builders.BuilderCallback;
import java.util.function.Supplier;
import net.minecraft.util.Util;
import net.minecraft.world.level.ItemLike;

/**
 * {@link AbstractCreativeTabBuilder} subclass adding fluent {@link #lang(String)} so custom
 * creative tabs can override the default English title cleanly without duplicating lang keys.
 */
@SuppressWarnings("unused")
public class NECreativeTabBuilder<P> extends AbstractCreativeTabBuilder<P, NECreativeTabBuilder<P>> {
    protected NECreativeTabBuilder(
        AbstractRegistrum<?> owner,
        P parent,
        String name,
        BuilderCallback callback
    ) {
        super(owner, parent, name, callback);
    }

    public static <P> NECreativeTabBuilder<P> create(
        AbstractRegistrum<?> owner,
        P parent,
        String name,
        BuilderCallback callback,
        Supplier<ItemLike> icon
    ) {
        return new NECreativeTabBuilder<>(owner, parent, name, callback)
            .defaultTitle()
            .icon(() -> icon.get().asItem().getDefaultInstance());
    }

    /**
     * Overrides the generated English title for {@code itemGroup.<modid>.<name>}.
     */
    public NECreativeTabBuilder<P> lang(String englishTitle) {
        String key = Util.makeDescriptionId("itemGroup", getResourceKey().identifier());
        return lang(tab -> key, englishTitle);
    }
}
