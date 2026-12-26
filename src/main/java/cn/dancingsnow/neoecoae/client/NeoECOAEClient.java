package cn.dancingsnow.neoecoae.client;

import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.api.workstation.WorkstationModule;
import cn.dancingsnow.neoecoae.block.workstation.IntegratedWorkingStationBlock;
import cn.dancingsnow.neoecoae.block.entity.workstation.LargeIntegratedWorkingStationBlockEntity;
import cn.dancingsnow.neoecoae.client.multiblock.ClientConflictHighlighter;
import cn.dancingsnow.neoecoae.content.workstation.WorkstationContent;
import cn.dancingsnow.neoecoae.ui.kit.EcoModularUI;
import cn.dancingsnow.neoecoae.ui.kit.EcoTextures;
import com.lowdragmc.lowdraglib2.gui.holder.ModularUIContainerScreen;
import com.lowdragmc.lowdraglib2.gui.holder.ModularUIScreen;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import java.util.List;
import java.util.Set;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Client-only entrypoint registering UI resources and client render hooks.
 */
@Mod(value = NeoECOAE.MOD_ID, dist = Dist.CLIENT)
public final class NeoECOAEClient {
    public NeoECOAEClient(IEventBus modBus) {
        modBus.addListener(EcoTextures::onLoadBuiltinResource);
        modBus.addListener(NeoECOAEClient::onRegisterBlockTintSources);
        NeoForge.EVENT_BUS.addListener(NeoECOAEClient::onScreenRenderBackground);
        NeoForge.EVENT_BUS.addListener(ClientConflictHighlighter::onSubmitCustomGeometry);
        NeoForge.EVENT_BUS.addListener(ClientConflictHighlighter::onClientTick);
        NeoForge.EVENT_BUS.addListener(ClientConflictHighlighter::onLoggingOut);
    }

    private static void onRegisterBlockTintSources(RegisterColorHandlersEvent.BlockTintSources event) {
        event.register(
            List.of(
                workstationTintSource(0),
                workstationTintSource(1),
                workstationTintSource(2),
                workstationTintSource(3),
                workstationTintSource(4),
                workstationTintSource(5)
            ),
            WorkstationContent.INTEGRATED_WORKING_STATION.get()
        );
    }

    private static BlockTintSource workstationTintSource(int tintIndex) {
        return new BlockTintSource() {
            @Override
            public int color(BlockState state) {
                boolean working = state.hasProperty(IntegratedWorkingStationBlock.WORKING)
                    && state.getValue(IntegratedWorkingStationBlock.WORKING);
                return WorkstationModule.ModulePalette.DEFAULT.colorForTint(tintIndex, working);
            }

            @Override
            public int colorInWorld(BlockState state, BlockAndTintGetter level, BlockPos pos) {
                boolean working = state.hasProperty(IntegratedWorkingStationBlock.WORKING)
                    && state.getValue(IntegratedWorkingStationBlock.WORKING);
                WorkstationModule.ModulePalette palette = WorkstationModule.ModulePalette.DEFAULT;
                if (level.getBlockEntity(pos) instanceof LargeIntegratedWorkingStationBlockEntity large) {
                    palette = large.activePalette();
                }
                return palette.colorForTint(tintIndex, working);
            }

            @Override
            public Set<Property<?>> relevantProperties() {
                return Set.of(IntegratedWorkingStationBlock.WORKING);
            }
        };
    }

    private static void onScreenRenderBackground(ScreenEvent.Render.Background event) {
        Screen screen = event.getScreen();
        ModularUI mui = null;
        if (screen instanceof ModularUIContainerScreen containerScreen) {
            mui = containerScreen.getMenu().getModularUI();
        } else if (screen instanceof ModularUIScreen uiScreen) {
            mui = uiScreen.getModularUI();
        }
        if (EcoModularUI.isEcoUI(mui)) {
            screen.extractTransparentBackground(event.getGuiGraphics());
        }
    }
}
