package cn.dancingsnow.neoecoae.client.model;

import java.util.function.UnaryOperator;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraftforge.client.event.ModelEvent;

/** Keyed reads also work with ModernFix's on-demand registry; enumerating the model map does not. */
final class TargetedModelWrapping {
    private TargetedModelWrapping() {}

    static void wrapFormed(ModelEvent.ModifyBakingResult event, BooleanProperty formed,
            Class<? extends BakedModel> wrapperType, UnaryOperator<BakedModel> wrap, Block... blocks) {
        var models = event.getModels();
        for (var block : blocks) {
            for (var state : block.getStateDefinition().getPossibleStates()) {
                if (!state.getValue(formed)) continue;
                var id = BlockModelShaper.stateToModelLocation(state);
                var model = models.get(id);
                if (model != null && !wrapperType.isInstance(model)) models.put(id, wrap.apply(model));
            }
        }
    }
}
