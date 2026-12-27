package cn.dancingsnow.neoecoae.integration.common.xei.multiblock;

import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.all.NEMultiBlocks;
import cn.dancingsnow.neoecoae.api.workstation.ECOWorkstationModules;
import cn.dancingsnow.neoecoae.blocks.ECOIntegratedWorkingStation;
import cn.dancingsnow.neoecoae.client.model.WorkstationModuleBakedModel;
import cn.dancingsnow.neoecoae.gui.NEGuiColors;
import cn.dancingsnow.neoecoae.gui.common.ElementRenderHooks;
import cn.dancingsnow.neoecoae.gui.common.HostElements;
import cn.dancingsnow.neoecoae.gui.multiblock.MultiblockPreviewScene;
import cn.dancingsnow.neoecoae.gui.theme.NEStyleSheets;
import cn.dancingsnow.neoecoae.multiblock.definition.MultiBlockContext;
import cn.dancingsnow.neoecoae.multiblock.definition.MultiBlockDefinition;
import cn.dancingsnow.neoecoae.multiblock.placement.RequiredItem;
import cn.dancingsnow.neoecoae.recipe.LargeWorkstationModule;
import com.lowdragmc.lowdraglib2.gui.sync.bindings.impl.SupplierDataSource;
import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.texture.SpriteTexture;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.TextWrap;
import com.lowdragmc.lowdraglib2.gui.ui.data.ScrollDisplay;
import com.lowdragmc.lowdraglib2.gui.ui.data.ScrollerMode;
import com.lowdragmc.lowdraglib2.gui.ui.event.HoverTooltips;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ItemSlot;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Scene;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ScrollerView;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextElement;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.GUIContext;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.IGUIContext;
import com.lowdragmc.lowdraglib2.gui.ui.style.StylesheetManager;
import com.lowdragmc.lowdraglib2.integration.xei.IngredientIO;
import com.lowdragmc.lowdraglib2.gui.util.UISoundUtils;
import com.lowdragmc.lowdraglib2.utils.virtuallevel.TrackedDummyWorld;
import lombok.Getter;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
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

    private static final int TOOLBAR_HEIGHT = 10;
    private static final int CONTROL_SIZE = 8;
    private static final int MATERIAL_COLUMNS = 5;
    private static final int TITLE_COLOR = NEGuiColors.textColor(0x3f3d52);
    private static final IGuiTexture BACKGROUND = SpriteTexture.of(
        NeoECOAE.id("textures/guis/multiblock_preview.png")).setSprite(0, 0, 168, 138);

    @Getter
    private final MultiBlockDefinition definition;
    // Keep the registered JEI recipe stable when switching the workstation preview.
    private MultiBlockDefinition previewDefinition;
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
    private ECOWorkstationModules.Module previewModule = ECOWorkstationModules.builtin(LargeWorkstationModule.REGULAR);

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
        this.previewDefinition = definition;
        this.world = new PreviewWorld();
        this.width = Math.max(width, DEFAULT_WIDTH);
        this.height = Math.max(height, MIN_HEIGHT);
        this.expandChanged = expandChanged;
        this.requiredItemsChanged = requiredItemsChanged;
        this.expand = definition.getExpandMin();
    }

    private final class PreviewWorld extends TrackedDummyWorld implements WorkstationModuleBakedModel.PreviewAppearance {
        @Override public net.minecraft.resources.Identifier previewModule(BlockPos pos) {
            return getBlockState(pos).getBlock() instanceof ECOIntegratedWorkingStation ? previewModule.id() : null;
        }
    }

    public ModularUI createModularUI() {
        int controlOffset = isWorkstation() ? 12 : 0;
        var root = new UIElement().layout(layout -> layout.width(width).height(height).paddingAll(0))
            .style(style -> style.backgroundTexture(IGuiTexture.EMPTY));
        root.addChild(HostElements.absolute(new TextElement()
            .setText(definition.getName())
            .textStyle(style -> style.adaptiveWidth(false).adaptiveHeight(false)
                .fontSize(8).textWrap(TextWrap.HOVER_ROLL).textColor(TITLE_COLOR).textShadow(false)),
            4, 0, 124 - controlOffset, TOOLBAR_HEIGHT));

        UIElement artwork = new UIElement().style(style -> style.backgroundTexture(BACKGROUND));
        root.addChild(HostElements.absolute(artwork, 0, TOOLBAR_HEIGHT, DEFAULT_WIDTH, 138));
        UIElement sceneContainer = new UIElement().style(style -> style.backgroundTexture(IGuiTexture.EMPTY));
        artwork.addChild(HostElements.absolute(sceneContainer, 6, 6, 156, 83));

        scene = MultiblockPreviewScene.create(world)
            .setOnSelected(this::onSelect);
        HostElements.absolute(scene, 0, 0, 0, 0).layout(layout -> layout.widthPercent(100).heightPercent(100));
        sceneContainer.addChild(scene);

        selectedSlot = new ItemSlot().bindDataSource(SupplierDataSource.of(() -> selectedItem));
        HostElements.absolute(selectedSlot, 3, 3, 18, 18).setDisplay(false);
        sceneContainer.addChild(selectedSlot);

        UIElement controls = new UIElement().style(style -> style.backgroundTexture(IGuiTexture.EMPTY));
        root.addChild(HostElements.absolute(controls, 132 - controlOffset, 1, 32 + controlOffset, CONTROL_SIZE));
        if (isWorkstation()) {
            smartCoolingButton = new MiniButton(Icon.SMART_COOLING).setOnClick(event -> toggleSmartCooling());
            controls.addChild(HostElements.absolute(smartCoolingButton, 0, 0, CONTROL_SIZE, CONTROL_SIZE));
        }
        expandButton = isWorkstation()
            ? cycleButton(this::cycleModule, Icon.MODULE)
            : cycleButton(this::cycleExpand, Icon.LENGTH);
        layerButton = cycleButton(this::cycleLayer, Icon.LAYER);
        formedButton = new MiniButton(Icon.FORMED).setOnClick(event -> toggleFormed());
        controls.addChildren(HostElements.absolute(expandButton, controlOffset, 0, CONTROL_SIZE, CONTROL_SIZE),
            HostElements.absolute(layerButton, controlOffset + 12, 0, CONTROL_SIZE, CONTROL_SIZE),
            HostElements.absolute(formedButton, controlOffset + 24, 0, CONTROL_SIZE, CONTROL_SIZE));

        UIElement info = new UIElement().style(style -> style.backgroundTexture(IGuiTexture.EMPTY));
        artwork.addChild(HostElements.absolute(info, 5, 99, 62, 34));
        for (int i = 0; i < 3; i++) {
            final int index = i;
            UIElement row = new UIElement() {
                @Override protected void drawBackgroundAdditional(IGUIContext context) {
                    if (context instanceof GUIContext guiContext) drawInfoRow(guiContext, this, index);
                }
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
        expandChanged.accept(expand);
        createScene();
        return new ModularUI(UI.of(root, List.of(StylesheetManager.INSTANCE.getStylesheetSafe(NEStyleSheets.ECO))));
    }

    /** Left click steps forward, right click steps back; both wrap around. */
    private Button cycleButton(IntConsumer step, Icon icon) {
        Button button = new MiniButton(icon).setOnClick(event -> step.accept(1));
        button.addEventListener(UIEvents.MOUSE_DOWN, event -> {
            if (event.button == 1) {
                UISoundUtils.playButtonClickSound();
                step.accept(-1);
            }
        });
        return button;
    }

    public List<RequiredItem> getRequiredItems() {
        var context = MultiBlockContext.dummyDelegated(expand, new TrackedDummyWorld());
        previewDefinition.createLevel(context);
        addPreviewCard(context);
        return context.getRequiredItems();
    }

    private boolean isWorkstation() {
        return definition.getOwner().value() instanceof ECOIntegratedWorkingStation;
    }

    private boolean isSmartCooling() {
        return previewDefinition == NEMultiBlocks.SMART_COOLING_WORKING_STATION;
    }

    private void toggleSmartCooling() {
        previewDefinition = isSmartCooling() ? NEMultiBlocks.LARGE_INTEGRATED_WORKING_STATION
            : NEMultiBlocks.SMART_COOLING_WORKING_STATION;
        createScene();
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
        formed = !formed;
        createScene();
    }

    private void cycleExpand(int step) {
        int min = definition.getExpandMin();
        expand = min + Math.floorMod(expand - min + step, definition.getExpandMax() - min + 1);
        expandChanged.accept(expand);
        formed = false;
        createScene();
    }

    private void cycleModule(int step) {
        previewModule = WorkstationPreviewModules.cycle(previewModule.id(), step);
        formed = layer == -1;
        createScene();
    }

    private void cycleLayer(int step) {
        layer = Math.floorMod(layer + 1 + step, layerMax + 2) - 1;
        formed = false;
        createScene();
    }

    private void updateControlText() {
        if (isWorkstation()) {
            setControlTooltip(smartCoolingButton, List.of(
                Component.translatable("gui.neoecoae.multiblock.preview.smart_cooling." + (isSmartCooling() ? "on" : "off")),
                Component.translatable("gui.neoecoae.multiblock.preview.smart_cooling.tooltip")));
            setControlTooltip(expandButton, List.of(
                Component.translatable("gui.neoecoae.multiblock.preview.module", previewModule.title()),
                Component.translatable("gui.neoecoae.multiblock.preview.module.tooltip"),
                Component.translatable("gui.neoecoae.multiblock.preview.cycle_hint")));
        } else {
            setControlTooltip(expandButton, List.of(
                Component.translatable("gui.neoecoae.multiblock.preview.length", expand + 4),
                Component.translatable("gui.neoecoae.multiblock.preview.length.tooltip",
                    definition.getExpandMin() + 4, definition.getExpandMax() + 4),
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
                event.hoverTooltips = HoverTooltips.create(controlTooltips.get(element).toArray()));
        }
        controlTooltips.put(element, lines);
    }

    private void createScene() {
        // Build without the previous layer/length filter hiding newly added preview blocks.
        world.setBlockFilter(null);
        world.clear();
        MultiBlockContext.DummyDelegated context = MultiBlockContext.dummyDelegated(expand, world);
        context.setFormed(formed);
        previewDefinition.createLevel(context);
        if (isWorkstation()) {
            for (BlockPos pos : context.allBlocks()) {
                BlockState state = world.getBlockState(pos);
                if (state.getBlock() instanceof ECOIntegratedWorkingStation) {
                    world.setBlockAndUpdate(pos, state.setValue(ECOIntegratedWorkingStation.MODULE, previewModule.legacy()));
                }
            }
            addPreviewCard(context);
        }
        this.layerMax = context.getYMax();
        layer = Math.clamp(layer, -1, layerMax);
        formedButton.setDisplay(layer == -1);
        if (layer == -1) {
            scene.setRenderedCore(context.allBlocks());
            world.setBlockFilter(context.allBlocks()::contains);
        } else {
            List<BlockPos> rendered = new ArrayList<>();
            for (BlockPos pos : context.allBlocks()) {
                if (pos.getY() == layer) {
                    rendered.add(pos);
                }
            }
            scene.setRenderedCore(rendered);
            world.setBlockFilter(rendered::contains);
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
        MultiBlockContext.DummyDelegated context = MultiBlockContext.dummyDelegated(
            definition.getExpandMax(),
            new TrackedDummyWorld()
        );
        // Reserve the extra material slot before JEI captures the widgets.
        (isWorkstation() ? NEMultiBlocks.SMART_COOLING_WORKING_STATION : definition).createLevel(context);

        int size = context.getRequiredItems().size() + (isWorkstation() ? 1 : 0);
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
        context.pose.translate(x + 1, y + (10 - 9 * scale) / 2);
        context.pose.scale(scale, scale);
        context.graphics.text(font, row.label(), 0, 0, 0xFF555563, false);
        context.graphics.text(font, row.value(), Math.round(60 / scale) - font.width(row.value()), 0, 0xFF242432, false);
        context.pose.popPose();
    }

    private enum Icon { LENGTH, LAYER, FORMED, MODULE, SMART_COOLING }

    /** Pixel glyphs remain legible without shrinking a normal 20px button's borders. */
    private final class MiniButton extends Button implements ElementRenderHooks.Background {
        static {
            ElementRenderHooks.register(MiniButton.class);
        }

        private final Icon icon;

        private MiniButton(Icon icon) {
            this.icon = icon;
            noText();
            layout(layout -> layout.width(CONTROL_SIZE).height(CONTROL_SIZE).paddingAll(0));
        }

        @Override
        public void drawBackgroundAdditional(IGUIContext iContext, Runnable drawParent) {
            if (!(iContext instanceof GUIContext context)) return;
            int x = Math.round(getPositionX()), y = Math.round(getPositionY());
            var graphics = context.graphics;
            boolean selected = (icon == Icon.FORMED && formed) || (icon == Icon.SMART_COOLING && isSmartCooling());
            graphics.fill(x, y, x + CONTROL_SIZE, y + CONTROL_SIZE, 0xff878fa5);
            graphics.fill(x + 1, y + 1, x + 7, y + 7,
                selected ? 0xffb9d4c4 : getState() == State.DEFAULT ? 0xffcbccd4 : 0xfff2f2f2);
            int ink = 0xff3f3d52;
            if (icon == Icon.LENGTH) {
                graphics.fill(x + 1, y + 3, x + 7, y + 4, ink);
                graphics.fill(x + 1, y + 2, x + 2, y + 5, ink);
                graphics.fill(x + 6, y + 2, x + 7, y + 5, ink);
            } else if (icon == Icon.LAYER) {
                graphics.fill(x + 2, y + 2, x + 6, y + 3, ink);
                graphics.fill(x + 2, y + 4, x + 6, y + 5, ink);
                graphics.fill(x + 2, y + 6, x + 6, y + 7, ink);
            } else if (icon == Icon.FORMED) {
                graphics.fill(x + 2, y + 2, x + 6, y + 6, ink);
                graphics.fill(x + 3, y + 3, x + 5, y + 5, 0xffcbccd4);
            } else if (icon == Icon.SMART_COOLING) {
                graphics.fill(x + 3, y + 1, x + 5, y + 5, ink);
                graphics.fill(x + 2, y + 4, x + 6, y + 7, ink);
                graphics.fill(x + 3, y + 5, x + 5, y + 6, 0xff75c9e8);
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
            return !requiredItem.isEmpty() && ItemStack.isSameItemSameComponents(requiredItem, stack);
        }

        private boolean isUnused() {
            return requiredItem.isEmpty();
        }

        @Override
        protected void drawItemStack(IGUIContext context, ItemStack itemStack) {
            if (itemStack.isEmpty() || !(context instanceof GUIContext guiContext)) {
                return;
            }
            ItemStack icon = itemStack.copyWithCount(1);
            // Vanilla decorations at full size, with the full required count as the label.
            guiContext.graphics.item(icon, 0, 0);
            guiContext.graphics.itemDecorations(guiContext.mc.font, icon, 0, 0,
                count == 1 ? null : String.valueOf(count));
        }
    }
}
