package cn.dancingsnow.neoecoae.client.model;

import java.util.Collection;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.event.ModelEvent;

/**
 * Wraps the block-state models of named blocks by key. With ModernFix dynamic resources, keyed get/put
 * bakes only these variants and stores them as permanent overrides; replaceAll goes through its slower
 * emulation instead.
 */
final class TargetedModelWrapping {
    private TargetedModelWrapping() {}

    static void wrap(ModelEvent.ModifyBakingResult event, Collection<ResourceLocation> blocks,
            Predicate<ModelResourceLocation> target, Class<? extends BakedModel> wrapperType,
            UnaryOperator<BakedModel> wrapper) {
        var models = event.getModels();
        for (var id : blocks) {
            var block = BuiltInRegistries.BLOCK.getOptional(id);
            if (block.isEmpty()) continue;
            for (var state : block.get().getStateDefinition().getPossibleStates()) {
                var location = BlockModelShaper.stateToModelLocation(state);
                if (!target.test(location)) continue;
                var model = models.get(location);
                if (model == null || wrapperType.isInstance(model)) continue;
                models.put(location, wrapper.apply(model));
            }
        }
    }
}
