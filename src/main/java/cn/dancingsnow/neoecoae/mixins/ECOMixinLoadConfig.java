package cn.dancingsnow.neoecoae.mixins;

import java.util.List;
import java.util.Set;
import net.neoforged.fml.loading.FMLLoader;
import net.neoforged.fml.loading.LoadingModList;
import org.jspecify.annotations.Nullable;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/**
 * Centralized Mixin load gating by target mod package ({@code mixins.<modid>.*}) per repository rules.
 */
public final class ECOMixinLoadConfig implements IMixinConfigPlugin {
    private static final String BASE_PACKAGE = "cn.dancingsnow.neoecoae.mixins.";

    @Override
    public void onLoad(String mixinPackage) {
    }

    @Override
    public @Nullable String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        if (!mixinClassName.startsWith(BASE_PACKAGE)) {
            return true;
        }
        String relative = mixinClassName.substring(BASE_PACKAGE.length());
        int dot = relative.indexOf('.');
        if (dot <= 0) {
            return true;
        }
        String modId = relative.substring(0, dot);
        LoadingModList modList = FMLLoader.getCurrent().getLoadingModList();
        if (mixinClassName.endsWith("LDFontManagerMixin")
            || mixinClassName.endsWith("LDGlyphRenderStateMixin")
            || mixinClassName.endsWith("GlyphRenderStateMixin")
            || mixinClassName.endsWith("GuiRendererMixin")) {
            boolean hasAnvilLibFont = modList != null && modList.getModFileById("anvillib_font") != null;
            if (!hasAnvilLibFont) {
                return false;
            }
        }
        if ("minecraft".equals(modId)) {
            return true;
        }
        return modList != null && modList.getModFileById(modId) != null;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
    }

    @Override
    public @Nullable List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }
}
