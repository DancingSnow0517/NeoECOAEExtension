package cn.dancingsnow.neoecoae.client;

import appeng.api.behaviors.EmptyingAction;
import appeng.core.localization.ButtonToolTips;
import appeng.core.localization.Tooltips;
import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.api.client.EcoCellModels;
import cn.dancingsnow.neoecoae.api.workstation.WorkstationModule;
import cn.dancingsnow.neoecoae.block.workstation.IntegratedWorkingStationBlock;
import cn.dancingsnow.neoecoae.block.entity.workstation.LargeIntegratedWorkingStationBlockEntity;
import cn.dancingsnow.neoecoae.client.color.EcoCellStateTintSource;
import cn.dancingsnow.neoecoae.client.model.EcoDriveModel;
import cn.dancingsnow.neoecoae.client.multiblock.ClientConflictHighlighter;
import cn.dancingsnow.neoecoae.content.storage.StorageContent;
import cn.dancingsnow.neoecoae.content.workstation.WorkstationContent;
import cn.dancingsnow.neoecoae.ui.kit.EcoFilterSlot;
import cn.dancingsnow.neoecoae.ui.kit.EcoModularUI;
import cn.dancingsnow.neoecoae.ui.kit.EcoTextures;
import com.lowdragmc.lowdraglib2.gui.holder.ModularUIContainerScreen;
import com.lowdragmc.lowdraglib2.gui.holder.ModularUIScreen;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.core.registries.ClientRegistries;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.gui.screens.inventory.tooltip.DefaultTooltipPositioner;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.ClientHooks;
import net.neoforged.neoforge.client.event.InitializeClientRegistriesEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.registries.NeoForgeClientRegistries;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.registries.RegisterEvent;
import org.jspecify.annotations.Nullable;

/**
 * Client-only entrypoint registering UI resources and client render hooks.
 */
@Mod(value = NeoECOAE.MOD_ID, dist = Dist.CLIENT)
public final class NeoECOAEClient {
    public NeoECOAEClient(IEventBus modBus) {
        modBus.addListener(EcoTextures::onLoadBuiltinResource);
        modBus.addListener(NeoECOAEClient::onClientSetup);
        modBus.addListener(NeoECOAEClient::onRegisterBlockTintSources);
        modBus.addListener(NeoECOAEClient::onRegisterClientEntries);
        modBus.addListener(NeoECOAEClient::onInitializeClientRegistries);
        NeoForge.EVENT_BUS.addListener(NeoECOAEClient::onScreenRenderBackground);
        NeoForge.EVENT_BUS.addListener(NeoECOAEClient::onScreenRenderPost);
        NeoForge.EVENT_BUS.addListener(ClientConflictHighlighter::onSubmitCustomGeometry);
        NeoForge.EVENT_BUS.addListener(ClientConflictHighlighter::onClientTick);
        NeoForge.EVENT_BUS.addListener(ClientConflictHighlighter::onLoggingOut);
    }

    private static void onClientSetup(FMLClientSetupEvent event) {
        EcoCellModels.runDeferredRegistration();
    }

    private static void onRegisterClientEntries(RegisterEvent event) {
        event.register(NeoForgeClientRegistries.Keys.BLOCK_STATE_MODEL_TYPE, helper ->
            helper.register(EcoDriveModel.Unbaked.ID, EcoDriveModel.Unbaked.MAP_CODEC)
        );
        event.register(ClientRegistries.ITEM_TINT_SOURCE_TYPE, helper ->
            helper.register(EcoCellStateTintSource.ID, EcoCellStateTintSource.MAP_CODEC)
        );
    }

    private static void onInitializeClientRegistries(InitializeClientRegistriesEvent event) {
        EcoCellModels.register(StorageContent.ECO_ITEM_CELL_16M, NeoECOAE.id("block/cell/storage_cell_l4_item"));
        EcoCellModels.register(StorageContent.ECO_ITEM_CELL_64M, NeoECOAE.id("block/cell/storage_cell_l6_item"));
        EcoCellModels.register(StorageContent.ECO_ITEM_CELL_256M, NeoECOAE.id("block/cell/storage_cell_l9_item"));
        EcoCellModels.register(StorageContent.ECO_FLUID_CELL_16M, NeoECOAE.id("block/cell/storage_cell_l4_fluid"));
        EcoCellModels.register(StorageContent.ECO_FLUID_CELL_64M, NeoECOAE.id("block/cell/storage_cell_l6_fluid"));
        EcoCellModels.register(StorageContent.ECO_FLUID_CELL_256M, NeoECOAE.id("block/cell/storage_cell_l9_fluid"));
        EcoCellModels.register(StorageContent.ECO_INFINITE_ITEM_CELL, NeoECOAE.id("block/cell/storage_cell_l9_infinite_resource"));
        EcoCellModels.register(StorageContent.ECO_CREATIVE_STORAGE_CELL, NeoECOAE.id("block/cell/storage_cell_creative"));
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

    private static void onScreenRenderPost(ScreenEvent.Render.Post event) {
        if (!(event.getScreen() instanceof ModularUIContainerScreen containerScreen)) {
            return;
        }
        ModularUI mui = containerScreen.getMenu().getModularUI();
        if (!EcoModularUI.isEcoUI(mui) || mui.getDragHandler().isDragging()) {
            return;
        }
        ItemStack carried = containerScreen.getMenu().getCarried();
        if (carried.isEmpty()) {
            return;
        }
        UIElement hovered = mui.getLastHoveredElement();
        if (!hasAncestorClass(hovered, EcoFilterSlot.EMPTYING_TOOLTIP_CLASS)) {
            return;
        }
        Player player = Minecraft.getInstance().player;
        if (player == null) {
            return;
        }
        EmptyingAction emptying = EcoFilterSlot.resolveEmptyingAction(carried, player);
        if (emptying == null) {
            return;
        }
        List<Component> lines = Tooltips.getEmptyingTooltip(ButtonToolTips.SetAction, carried, emptying);
        if (!lines.isEmpty()) {
            GuiGraphicsExtractor graphics = event.getGuiGraphics();
            Font font = Minecraft.getInstance().font;
            int mouseX = (int) mui.getLastMouseX();
            int mouseY = (int) mui.getLastMouseY();
            List<ClientTooltipComponent> components = ClientHooks.gatherTooltipComponents(
                ItemStack.EMPTY, lines, mouseX, graphics.guiWidth(), graphics.guiHeight(), font
            );
            if (!components.isEmpty()) {
                graphics.nextStratum();
                graphics.tooltip(font, components, mouseX, mouseY, DefaultTooltipPositioner.INSTANCE, null, 0);
            }
        }
    }

    private static boolean hasAncestorClass(@Nullable UIElement element, String className) {
        for (UIElement current = element; current != null; current = current.getParent()) {
            if (current.hasClass(className)) {
                return true;
            }
        }
        return false;
    }
}
