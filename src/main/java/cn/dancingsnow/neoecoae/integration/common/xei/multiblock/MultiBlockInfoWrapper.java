package cn.dancingsnow.neoecoae.integration.common.xei.multiblock;

import cn.dancingsnow.neoecoae.all.NEMultiBlocks;
import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.blocks.ECOIntegratedWorkingStation;
import cn.dancingsnow.neoecoae.blocks.entity.computation.ECOComputationDriveBlockEntity;
import cn.dancingsnow.neoecoae.blocks.entity.computation.ECOComputationSystemBlockEntity;
import cn.dancingsnow.neoecoae.client.model.WorkstationModuleBakedModel;
import cn.dancingsnow.neoecoae.client.rendering.FixedBlockEntityRenderers;
import cn.dancingsnow.neoecoae.gui.common.HostElements;
import cn.dancingsnow.neoecoae.gui.theme.NEStyleSheets;
import cn.dancingsnow.neoecoae.gui.theme.NETextures;
import cn.dancingsnow.neoecoae.multiblock.definition.MultiBlockContext;
import cn.dancingsnow.neoecoae.multiblock.definition.MultiBlockDefinition;
import cn.dancingsnow.neoecoae.multiblock.placement.MultiBlockRotation;
import cn.dancingsnow.neoecoae.multiblock.placement.RequiredItem;
import cn.dancingsnow.neoecoae.platform.ui.runtime.gui.sync.bindings.impl.SupplierDataSource;
import cn.dancingsnow.neoecoae.platform.ui.runtime.gui.texture.IGuiTexture;
import cn.dancingsnow.neoecoae.platform.ui.runtime.gui.texture.SpriteTexture;
import cn.dancingsnow.neoecoae.platform.ui.runtime.gui.ui.ModularUI;
import cn.dancingsnow.neoecoae.platform.ui.runtime.gui.ui.UI;
import cn.dancingsnow.neoecoae.platform.ui.runtime.gui.ui.UIElement;
import cn.dancingsnow.neoecoae.platform.ui.runtime.gui.ui.data.TextWrap;
import cn.dancingsnow.neoecoae.platform.ui.runtime.gui.ui.data.ScrollDisplay;
import cn.dancingsnow.neoecoae.platform.ui.runtime.gui.ui.data.ScrollerMode;
import cn.dancingsnow.neoecoae.platform.ui.runtime.gui.ui.event.HoverTooltips;
import cn.dancingsnow.neoecoae.platform.ui.runtime.gui.ui.elements.Button;
import cn.dancingsnow.neoecoae.platform.ui.runtime.gui.ui.elements.ItemSlot;
import cn.dancingsnow.neoecoae.platform.ui.runtime.gui.ui.elements.Scene;
import cn.dancingsnow.neoecoae.platform.ui.runtime.gui.ui.elements.ScrollerView;
import cn.dancingsnow.neoecoae.platform.ui.runtime.gui.ui.elements.TextElement;
import cn.dancingsnow.neoecoae.platform.ui.runtime.gui.ui.event.UIEvents;
import cn.dancingsnow.neoecoae.platform.ui.runtime.gui.ui.rendering.GUIContext;
import cn.dancingsnow.neoecoae.platform.ui.runtime.gui.ui.style.StylesheetManager;
import com.lowdragmc.lowdraglib.jei.IngredientIO;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import com.lowdragmc.lowdraglib.utils.TrackedDummyWorld;
import cn.dancingsnow.neoecoae.recipe.LargeWorkstationModule;
import com.lowdragmc.lowdraglib.client.scene.ISceneBlockRenderHook;
import com.lowdragmc.lowdraglib.client.scene.WorldSceneRenderer;
import lombok.Getter;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

public class MultiBlockInfoWrapper {

    public static final int DEFAULT_WIDTH = 168;
    public static final int DEFAULT_HEIGHT = 148;
    public static final int MIN_HEIGHT = DEFAULT_HEIGHT;
    // Rendering limits are independent of the server's real structure/build limits.
    public static final int MAX_PREVIEW_REPEATS = 32;

    private static final int TOOLBAR_HEIGHT = 10;
    private static final int CONTROL_SIZE = 8;
    private static final int MATERIAL_COLUMNS = 5;
    private static final int TITLE_COLOR = 0x3f3d52;
    private static final IGuiTexture BACKGROUND = SpriteTexture.of(
        NeoECOAE.id("textures/guis/multiblock_preview.png")).setSprite(0, 0, 168, 138);
    private static final ISceneBlockRenderHook COMPUTATION_PREVIEW = new ISceneBlockRenderHook() {
        @Override
        public void applyVertexConsumerWrapper(Level world, BlockPos pos, BlockState state,
                                               WorldSceneRenderer.VertexConsumerWrapper buffer,
                                               RenderType layer, float partialTicks) {
            var blockEntity = world.getBlockEntity(pos);
            if (blockEntity != null) {
                FixedBlockEntityRenderers.renderPreviewLayer(world, blockEntity, layer, buffer, partialTicks);
            }
        }
    };

    @Getter
    private final MultiBlockDefinition definition;
    private final TrackedDummyWorld world;
    private final int width;
    private final int height;
    private final IntConsumer expandChanged;
    private final Consumer<List<RequiredItem>> requiredItemsChanged;

    private Scene scene;
    private final java.util.Map<UIElement, List<Component>> controlTooltips = new java.util.IdentityHashMap<>();
    private Button expandButton;
    private Button layerButton;
    private Button formedButton;
    private Button smartCoolingButton;
    private UIElement selectedSlot;

    private int expand = 1;
    private int layer = -1;
    private int layerMax = 0;
    private boolean formed = false;
    @Getter
    private boolean smartCooling;
    private LargeWorkstationModule previewModule = LargeWorkstationModule.REGULAR;

    private ItemStack selectedItem = ItemStack.EMPTY;
    private ScrollerView requiredItems;
    private int materialRowOffset;
    private List<MultiBlockPreviewInfo.Row> infoRows = List.of();
    private final List<RequiredItemSlot> requiredItemSlots = new ArrayList<>();

    public MultiBlockInfoWrapper(MultiBlockDefinition definition) {
        this(definition, DEFAULT_WIDTH, DEFAULT_HEIGHT);
    }

    public MultiBlockInfoWrapper(MultiBlockDefinition definition, int width, int height) {
        this(definition, width, height, ignored -> {});
    }

    public MultiBlockInfoWrapper(
        MultiBlockDefinition definition,
        int width,
        int height,
        IntConsumer expandChanged
    ) {
        this(definition, width, height, expandChanged, ignored -> {});
    }

    public MultiBlockInfoWrapper(
        MultiBlockDefinition definition,
        int width,
        int height,
        IntConsumer expandChanged,
        Consumer<List<RequiredItem>> requiredItemsChanged
    ) {
        this.definition = definition;
        // Built-in modules select the formed appearance through the controller's MODULE block state.
        this.world = new TrackedDummyWorld();
        this.width = Math.max(width, DEFAULT_WIDTH);
        this.height = Math.max(height, MIN_HEIGHT);
        this.expandChanged = expandChanged;
        this.requiredItemsChanged = requiredItemsChanged;
        this.expand = getPreviewExpandMin();
    }

    public ModularUI createModularUI() {
        var root = new UIElement().layout(layout -> layout.width(width).height(height).paddingAll(0))
            .style(style -> style.backgroundTexture(IGuiTexture.EMPTY));
        root.addChild(HostElements.absolute(new TextElement()
            .setText(definition.getName())
            .textStyle(style -> style.adaptiveWidth(false).adaptiveHeight(false)
                .fontSize(8).textWrap(TextWrap.HOVER_ROLL).textColor(TITLE_COLOR).textShadow(false)),
            4, 0, 124, TOOLBAR_HEIGHT));

        UIElement artwork = new UIElement().style(style -> style.backgroundTexture(BACKGROUND));
        root.addChild(HostElements.absolute(artwork, 0, TOOLBAR_HEIGHT, DEFAULT_WIDTH, 138));
        UIElement sceneContainer = new UIElement().style(style -> style.backgroundTexture(IGuiTexture.EMPTY));
        artwork.addChild(HostElements.absolute(sceneContainer, 6, 6, 156, 83));

        scene = new Scene()
            .createScene(world)
            .setDraggable(true)
            .setScalable(true)
            .setRenderSelect(true)
            .setRenderFacing(false)
            .setShowHoverBlockTips(true)
            .useCacheBuffer()
            .setOnSelected(this::onSelect);
        HostElements.absolute(scene, 0, 0, 0, 0).layout(layout -> layout.widthPercent(100).heightPercent(100));
        sceneContainer.addChild(scene);

        selectedSlot = new ItemSlot().bindDataSource(SupplierDataSource.of(() -> selectedItem));
        HostElements.absolute(selectedSlot, 3, 3, 18, 18).setDisplay(false);
        sceneContainer.addChild(selectedSlot);

        UIElement controls = new UIElement().style(style -> style.backgroundTexture(IGuiTexture.EMPTY));
        root.addChild(HostElements.absolute(controls, 132, 1, 32, CONTROL_SIZE));
        int controlOffset = isWorkstation() ? 12 : 0;
        if (isWorkstation()) {
            smartCoolingButton = new MiniButton(4).setOnClick(event -> setSmartCooling(!smartCooling));
            controls.addChild(HostElements.absolute(smartCoolingButton, 0, 0, CONTROL_SIZE, CONTROL_SIZE));
        }
        expandButton = isWorkstation() ? cycleButton(this::cycleModule, 3) : cycleButton(this::cycleExpand, 0);
        layerButton = cycleButton(this::cycleLayer, 1);
        formedButton = new MiniButton(2).setOnClick(event -> toggleFormed());
        controls.addChildren(HostElements.absolute(expandButton, controlOffset, 0, CONTROL_SIZE, CONTROL_SIZE),
            HostElements.absolute(layerButton, controlOffset + 12, 0, CONTROL_SIZE, CONTROL_SIZE),
            HostElements.absolute(formedButton, controlOffset + 24, 0, CONTROL_SIZE, CONTROL_SIZE));

        UIElement info = new UIElement().style(style -> style.backgroundTexture(IGuiTexture.EMPTY));
        artwork.addChild(HostElements.absolute(info, 5, 99, 62, 34));
        for (int i = 0; i < 3; i++) {
            final int index = i;
            UIElement row = new UIElement() {
                @Override public void drawBackgroundAdditional(GUIContext context) { drawInfoRow(context, this, index); }
            };
            row.addEventListener(UIEvents.HOVER_TOOLTIPS, event -> {
                if (index < infoRows.size()) {
                    var value = infoRows.get(index);
                    event.hoverTooltips = HoverTooltips.empty().append(
                        value.label().copy().append(": ").append(value.value()), value.help(),
                        Component.translatable(MultiBlockPreviewInfo.PREFIX + "scope"));
                }
            });
            info.addChild(HostElements.absolute(row, 0, 2 + i * 10, 62, 10));
        }

        requiredItems = new ScrollerView().scrollerStyle(style -> style.mode(ScrollerMode.VERTICAL)
            .horizontalScrollDisplay(ScrollDisplay.NEVER).verticalScrollDisplay(ScrollDisplay.NEVER));
        requiredItems.style(style -> style.backgroundTexture(IGuiTexture.EMPTY));
        requiredItems.viewPort(view -> view.layout(layout -> layout.paddingAll(0))
            .style(style -> style.backgroundTexture(IGuiTexture.EMPTY)));
        requiredItems.viewContainer(view -> view.layout(layout -> layout.width(90).paddingAll(0))
            .style(style -> style.backgroundTexture(IGuiTexture.EMPTY)));
        HostElements.tooltips(requiredItems, Component.translatable(MultiBlockPreviewInfo.PREFIX + "materials_scroll"));
        requiredItems.addEventListener(UIEvents.MOUSE_WHEEL, event -> {
            if (event.deltaY == 0) return;
            int lastRow = Math.max(0, (requiredItemSlots.size() + 4) / 5 - 2);
            if (lastRow == 0) return;
            materialRowOffset = Math.max(0, Math.min(lastRow, materialRowOffset + (event.deltaY > 0 ? -1 : 1)));
            requiredItems.verticalScroller(scroller -> scroller.setValue(materialRowOffset / (float) lastRow));
            event.hasHandler = true;
            event.stopImmediatePropagation();
        }, true);
        artwork.addChild(HostElements.absolute(requiredItems, 74, 98, 90, 36));

        initializeRequiredItemSlots();
        createScene();
        return new ModularUI(UI.of(root, List.of(StylesheetManager.INSTANCE.getStylesheetSafe(NEStyleSheets.ECO))));
    }

    /** Left click steps forward, right click steps back; both wrap around. */
    private Button cycleButton(IntConsumer step, int icon) {
        Button button = new MiniButton(icon).setAcceptedButtons(0, 1).setOnClick(event -> {
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
            step.accept(event.button == 1 ? -1 : 1);
        });
        button.layout(layout -> layout.width(CONTROL_SIZE).height(CONTROL_SIZE).paddingAll(0));
        return button;
    }

    public List<RequiredItem> getRequiredItems() {
        var items = new java.util.ArrayList<>(previewDefinition().getRequiredItems(clampExpand(expand)));
        if (isWorkstation()) {
            var card = WorkstationPreviewModules.requiredCard(previewModule);
            if (!card.isEmpty()) items.add(new RequiredItem(card, 1));
        }
        return items;
    }

    private int getPreviewExpandMax() {
        return Math.max(0, Math.min(MAX_PREVIEW_REPEATS, definition.getExpandMax()));
    }

    private int getPreviewExpandMin() {
        return Math.max(0, Math.min(definition.getExpandMin(), getPreviewExpandMax()));
    }

    private int clampExpand(int value) {
        return Math.max(getPreviewExpandMin(), Math.min(value, getPreviewExpandMax()));
    }

    private boolean isWorkstation() {
        return definition.getOwner().value() instanceof ECOIntegratedWorkingStation;
    }

    private MultiBlockDefinition previewDefinition() {
        return smartCooling && isWorkstation() ? NEMultiBlocks.SMART_COOLING_WORKING_STATION_PREVIEW : definition;
    }

    public void setSmartCooling(boolean enabled) {
        if (!isWorkstation() || smartCooling == enabled) return;
        smartCooling = enabled;
        if (scene != null) createScene();
    }

    private void addPreviewCard(MultiBlockContext.DummyDelegated context) {
        if (isWorkstation()) context.addRequiredItem(WorkstationPreviewModules.requiredCard(previewModule));
    }

    private void onSelect(BlockPos blockPos, Direction direction) {
        BlockState state = world.getBlockState(blockPos);
        selectedItem = state.isAir() ? ItemStack.EMPTY : new ItemStack(state.getBlock());
        selectedSlot.setDisplay(!selectedItem.isEmpty());
    }

    private void toggleFormed() {
        if (layer != -1) return;
        setFormed(!formed);
        createScene();
    }

    private void setFormed(boolean formed) {
        this.formed = formed && layer == -1;
        formedButton.buttonStyle(style -> style
            .baseTexture(this.formed ? NETextures.BUTTON_HIGHLIGHTED : NETextures.BUTTON)
            .hoverTexture(NETextures.BUTTON_HIGHLIGHTED)
            .pressedTexture(NETextures.BUTTON_HIGHLIGHTED));
    }

    private void cycleExpand(int step) {
        int min = getPreviewExpandMin();
        expand = min + Math.floorMod(clampExpand(expand) - min + step, getPreviewExpandMax() - min + 1);
        setFormed(false);
        createScene();
    }

    private void cycleModule(int step) {
        previewModule = WorkstationPreviewModules.cycle(previewModule, step);
        setFormed(true);
        createScene();
    }

    private void cycleLayer(int step) {
        layer = Math.floorMod(layer + 1 + step, layerMax + 2) - 1;
        setFormed(false);
        createScene();
    }

    private void updateControlText() {
        if (smartCoolingButton != null) setControlTooltip(smartCoolingButton, List.of(
            Component.translatable("gui.neoecoae.multiblock.preview.smart_cooling." + (smartCooling ? "on" : "off")),
            Component.translatable("gui.neoecoae.multiblock.preview.smart_cooling.tooltip")));
        if (isWorkstation()) {
            setControlTooltip(expandButton, List.of(
                Component.translatable("gui.neoecoae.multiblock.preview.module", previewModule.title()),
                Component.translatable("gui.neoecoae.multiblock.preview.module.tooltip"),
                Component.translatable("gui.neoecoae.multiblock.preview.cycle_hint")));
        } else {
            setControlTooltip(expandButton, List.of(
                Component.translatable("gui.neoecoae.multiblock.preview.length", expand + 4),
                Component.translatable("gui.neoecoae.multiblock.preview.length.tooltip",
                    getPreviewExpandMin() + 4, getPreviewExpandMax() + 4),
                Component.translatable("gui.neoecoae.multiblock.preview.cycle_hint")));
        }
        setControlTooltip(layerButton, List.of(layer == -1
            ? Component.translatable("gui.neoecoae.multiblock.preview.layer.all")
            : Component.translatable("gui.neoecoae.multiblock.preview.layer", layer + 1, layerMax + 1),
            Component.translatable("gui.neoecoae.multiblock.preview.layer.tooltip"),
            Component.translatable("gui.neoecoae.multiblock.preview.cycle_hint")));
        setControlTooltip(formedButton, List.of(
            Component.translatable("gui.neoecoae.multiblock.preview.formed.tooltip"),
            Component.translatable(MultiBlockPreviewInfo.PREFIX + (formed ? "formed_on" : "formed_off"))));
    }

    private void setControlTooltip(UIElement element, List<Component> lines) {
        if (!controlTooltips.containsKey(element)) {
            element.addEventListener(UIEvents.HOVER_TOOLTIPS, event ->
                event.hoverTooltips = HoverTooltips.empty().append(controlTooltips.get(element).toArray(Component[]::new)));
        }
        controlTooltips.put(element, lines);
    }

    private void createScene() {
        expand = clampExpand(expand);
        expandChanged.accept(expand);
        // Build without the previous layer/length filter hiding newly added preview blocks.
        world.setRenderFilter(null);
        world.clear();
        MultiBlockContext.DummyDelegated context = MultiBlockContext.dummyDelegated(expand, world);
        context.setFormed(formed);
        previewDefinition().createLevel(context);
        ISceneBlockRenderHook renderHook = null;
        if (formed && world.getBlockEntity(MultiBlockRotation.CONTROLLER_ANCHOR) instanceof ECOComputationSystemBlockEntity controller) {
            for (BlockPos pos : context.allBlocks()) {
                if (world.getBlockEntity(pos) instanceof ECOComputationDriveBlockEntity drive) {
                    drive.setTier(controller.getTier());
                    drive.setLowerDrive(drive.resolveLowerDrive(world));
                    drive.setFormed(true);
                }
            }
            renderHook = COMPUTATION_PREVIEW;
        }
        if (isWorkstation()) {
            for (BlockPos pos : context.allBlocks()) {
                BlockState state = world.getBlockState(pos);
                if (state.getBlock() instanceof ECOIntegratedWorkingStation) {
                    world.setBlockAndUpdate(pos, state.setValue(ECOIntegratedWorkingStation.MODULE, previewModule));
                }
            }
            addPreviewCard(context);
        }
        this.layerMax = context.getYMax();
        layer = cn.dancingsnow.neoecoae.platform.JdkCompat.clamp(layer, -1, layerMax);
        formedButton.setDisplay(layer == -1);
        if (layer == -1) {
            scene.setRenderedCore(context.allBlocks(), renderHook);
            world.setRenderFilter(context.allBlocks()::contains);
        } else {
            List<BlockPos> rendered = new ArrayList<>();
            for (BlockPos pos : context.allBlocks()) {
                if (pos.getY() == layer) {
                    rendered.add(pos);
                }
            }
            scene.setRenderedCore(rendered, renderHook);
            world.setRenderFilter(rendered::contains);
        }
        updateControlText();
        infoRows = MultiBlockPreviewInfo.rows(definition.getOwner().value(), context.getRequiredItems());
        updateRequiredItemSlots(context.getRequiredItems());
        requiredItemsChanged.accept(List.copyOf(context.getRequiredItems()));
    }

    /**
     * JEI keeps references to the recipe slot widgets after the recipe UI is
     * created. Keep those widgets alive while the preview length changes, so
     * JEI and AE2 observe the updated stack count instead of the initial one.
     */
    private void initializeRequiredItemSlots() {
        requiredItemSlots.clear();
        // Builder instructions have fixed material types. One repeated section
        // includes every type, regardless of the configured maximum length.
        int size = previewDefinition().getRequiredItems(1).size() + (isWorkstation() ? 1 : 0);
        requiredItems.viewContainer(view -> view.layout(layout -> layout.height(Math.max(36, ((size + 4) / 5) * 18))));
        for (int i = 0; i < size; i++) {
            RequiredItemSlot slot = new RequiredItemSlot(0);
            slot.xeiRecipeIngredient(IngredientIO.INPUT)
                .xeiRecipeSlot(IngredientIO.INPUT, 1);
            requiredItemSlots.add(slot);
            requiredItems.addScrollViewChild(HostElements.absolute(slot, i % MATERIAL_COLUMNS * 18,
                i / MATERIAL_COLUMNS * 18, 18, 18));
        }
    }

    private void updateRequiredItemSlots(List<RequiredItem> items) {
        for (RequiredItemSlot slot : requiredItemSlots) {
            slot.setRequiredItem(null);
        }

        for (RequiredItem item : items) {
            RequiredItemSlot slot = requiredItemSlots.stream()
                .filter(candidate -> candidate.matches(item.stack()))
                .findFirst()
                .orElseGet(() -> requiredItemSlots.stream()
                    .filter(RequiredItemSlot::isUnused)
                    .findFirst()
                    .orElse(null));
            if (slot != null) {
                slot.setRequiredItem(item);
            }
        }
    }

    private void drawInfoRow(GUIContext context, UIElement element, int index) {
        if (index >= infoRows.size()) return;
        var row = infoRows.get(index);
        var font = Minecraft.getInstance().font;
        int x = Math.round(element.getPositionX()), y = Math.round(element.getPositionY());
        context.graphics.fill(x, y, x + 62, y + 10, index % 2 == 0 ? 0xffadb0c4 : 0xff9a9fb4);
        // Fit both columns as one line, including languages with wider labels.
        float scale = Math.min(0.7f, 59f / Math.max(1, font.width(row.label()) + font.width(row.value()) + 4));
        context.pose.pushPose();
        context.pose.translate(x + 1, y + (10 - 9 * scale) / 2, 0);
        context.pose.scale(scale, scale, 1);
        context.graphics.drawString(font, row.label(), 0, 0, 0x555563, false);
        context.graphics.drawString(font, row.value(), Math.round(60 / scale) - font.width(row.value()), 0, 0x242432, false);
        context.pose.popPose();
    }

    /** Pixel glyphs remain legible without shrinking a normal 20px button's borders. */
    private final class MiniButton extends Button {
        private final int icon;
        private MiniButton(int icon) {
            this.icon = icon;
            noText();
            layout(layout -> layout.width(CONTROL_SIZE).height(CONTROL_SIZE).paddingAll(0));
        }

        @Override public void drawBackgroundAdditional(GUIContext context) {
            int x = Math.round(getPositionX()), y = Math.round(getPositionY());
            var graphics = context.graphics;
            graphics.fill(x, y, x + 8, y + 8, 0xff878fa5);
            graphics.fill(x + 1, y + 1, x + 7, y + 7,
                icon == 2 && formed ? 0xffb9d4c4 : getState() == State.DEFAULT ? 0xffcbccd4 : 0xfff2f2f2);
            int ink = 0xff3f3d52;
            if (icon == 4) {
                graphics.fill(x + 3, y + 1, x + 5, y + 7, ink);
                graphics.fill(x + 1, y + 3, x + 7, y + 5, ink);
            } else if (icon == 0) {
                graphics.fill(x + 1, y + 3, x + 7, y + 4, ink);
                graphics.fill(x + 1, y + 2, x + 2, y + 5, ink);
                graphics.fill(x + 6, y + 2, x + 7, y + 5, ink);
            } else if (icon == 1) {
                graphics.fill(x + 2, y + 2, x + 6, y + 3, ink);
                graphics.fill(x + 2, y + 4, x + 6, y + 5, ink);
                graphics.fill(x + 2, y + 6, x + 6, y + 7, ink);
            } else if (icon == 2) {
                graphics.fill(x + 2, y + 2, x + 6, y + 6, ink);
                graphics.fill(x + 3, y + 3, x + 5, y + 5, 0xffcbccd4);
            } else {
                graphics.fill(x + 2, y + 1, x + 6, y + 7, ink);
                graphics.fill(x + 3, y + 2, x + 5, y + 4, 0xff000000 | previewModule.color());
                graphics.fill(x + 3, y + 5, x + 5, y + 6, 0xffcbccd4);
            }
        }
    }

    private static final class RequiredItemSlot extends ItemSlot {
        private int count;
        private ItemStack requiredItem = ItemStack.EMPTY;

        private RequiredItemSlot(int count) {
            this.count = count;
            getStyle().backgroundTexture(IGuiTexture.EMPTY);
            layout(layout -> layout.width(18).height(18).paddingAll(1).flexShrink(0));
            slotStyle(style -> style.slotOverlay(IGuiTexture.EMPTY));
        }

        private void setRequiredItem(@Nullable RequiredItem requiredItem) {
            if (requiredItem == null || requiredItem.isEmpty()) {
                this.requiredItem = ItemStack.EMPTY;
                this.count = 0;
                setItem(ItemStack.EMPTY, false);
            } else {
                this.requiredItem = requiredItem.stack();
                this.count = requiredItem.count();
                setItem(requiredItem.stackWithCount(), false);
            }
        }

        private boolean matches(ItemStack stack) {
            return !requiredItem.isEmpty() && ItemStack.isSameItemSameTags(requiredItem, stack);
        }

        private boolean isUnused() {
            return requiredItem.isEmpty();
        }

        @Override
        protected void drawItemStack(GUIContext guiContext, ItemStack itemStack) {
            if (itemStack.isEmpty()) {
                return;
            }
            ItemStack icon = itemStack.copyWithCount(1);
            guiContext.graphics.renderItem(icon, 0, 0);
            guiContext.graphics.renderItemDecorations(Minecraft.getInstance().font, icon, 0, 0,
                count == 1 ? null : String.valueOf(count));
        }
    }
}
