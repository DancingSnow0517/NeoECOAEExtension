package cn.dancingsnow.neoecoae.integration.xei.multiblock;

import cn.dancingsnow.neoecoae.block.workstation.IntegratedWorkingStationBlock;
import cn.dancingsnow.neoecoae.client.multiblock.ClientMultiblockPreviewWorld;
import cn.dancingsnow.neoecoae.client.multiblock.ClientMultiblockScene;
import cn.dancingsnow.neoecoae.multiblock.StructureOrientation;
import cn.dancingsnow.neoecoae.multiblock.StructureSpec;
import cn.dancingsnow.neoecoae.multiblock.world.RequiredMaterial;
import cn.dancingsnow.neoecoae.ui.kit.EcoLayout;
import cn.dancingsnow.neoecoae.ui.kit.EcoModularUI;
import com.lowdragmc.lowdraglib2.gui.texture.ColorRectTexture;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ItemSlot;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Scene;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextElement;
import com.lowdragmc.lowdraglib2.gui.ui.event.HoverTooltips;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.IGUIContext;
import com.lowdragmc.lowdraglib2.gui.ui.utils.IModularUIProvider;
import com.lowdragmc.lowdraglib2.gui.util.UISoundUtils;
import com.lowdragmc.lowdraglib2.integration.xei.IngredientIO;
import dev.vfyjxf.taffy.style.AlignContent;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.TaffyDisplay;
import dev.vfyjxf.taffy.style.TaffyPosition;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.IntConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.Property;
import org.jspecify.annotations.Nullable;

/**
 * XEI-agnostic interactive 3D multiblock preview UI built with LDLib2 {@link Scene} and
 * {@link ClientMultiblockPreviewWorld}, styled exclusively through {@code assets/neoecoae/lss/eco.lss}.
 */
public final class EcoMultiblockPreviewUI {
    public static final int DEFAULT_WIDTH = 174;
    public static final int DEFAULT_HEIGHT = 154;

    private static final int INNER_WIDTH = DEFAULT_WIDTH - 12;
    private static final int MATERIAL_COLUMNS = 5;
    private static final int MATERIAL_ROWS = 2;
    private static final int VISIBLE_MATERIAL_SLOTS = MATERIAL_COLUMNS * MATERIAL_ROWS;
    private static final int INFO_ROW_COUNT = 3;
    private static final Map<Identifier, PreviewSelection> ACTIVE_SELECTIONS = new ConcurrentHashMap<>();

    public record PreviewSelection(int repeats, boolean smartCooling) {
    }

    private EcoMultiblockPreviewUI() {
    }

    public static PreviewSelection currentSelection(EcoMultiblockPreviewEntry entry) {
        PreviewSelection stored = ACTIVE_SELECTIONS.get(entry.id());
        if (stored != null) {
            return stored;
        }
        return new PreviewSelection(entry.spec(false).minRepeats(), false);
    }

    public static IModularUIProvider<EcoMultiblockPreviewEntry> provider() {
        return entry -> new PreviewInstance(entry).createModularUI();
    }

    private static final class PreviewInstance {
        private final EcoMultiblockPreviewEntry entry;
        private final ClientMultiblockPreviewWorld previewWorld = new ClientMultiblockPreviewWorld();
        private final Map<UIElement, List<Component>> controlTooltips = new IdentityHashMap<>();
        private final List<ItemSlot> materialSlots = new ArrayList<>(VISIBLE_MATERIAL_SLOTS);
        private final List<InfoRowView> infoRowViews = new ArrayList<>(INFO_ROW_COUNT);
        private List<RequiredMaterial> currentMaterials = List.of();

        private @Nullable Scene scene;
        private @Nullable ItemSlot selectedSlot;
        private @Nullable MiniGlyphButton lengthOrCoolingBtn;
        private @Nullable MiniGlyphButton layerBtn;
        private @Nullable MiniGlyphButton formedBtn;

        private int repeats;
        private int layerIndex = -1;
        private int layerCount = 1;
        private boolean formed = false;
        private boolean smartCooling = false;
        private int materialRowOffset = 0;

        private PreviewInstance(EcoMultiblockPreviewEntry entry) {
            this.entry = entry;
            PreviewSelection initial = currentSelection(entry);
            this.repeats = initial.repeats();
            this.smartCooling = entry.hasSmartCoolingVariant() && initial.smartCooling();
        }

        private ModularUI createModularUI() {
            boolean hasAlternate = entry.hasSmartCoolingVariant();
            StructureSpec<BlockState> baseSpec = entry.spec(false);
            boolean variableLength = baseSpec.maxRepeats() > baseSpec.minRepeats();

            // 1. Header bar: clipped title + compact right-aligned AE-style mini controls
            int btnCount = (variableLength || hasAlternate ? 1 : 0) + 2;
            int controlsWidth = btnCount * 10 + (btnCount - 1) * 2;
            int titleWidth = INNER_WIDTH - controlsWidth - 4;
            TextElement titleLabel = new TextElement();
            titleLabel.setText(entry.title());
            titleLabel.addClass("eco-title");
            titleLabel.setOverflowVisible(false);
            titleLabel.layout(l -> l.width(titleWidth).height(10).flexShrink(1));

            UIElement controlsRow = EcoLayout.row()
                .layout(l -> l.width(controlsWidth).height(10).gapColumn(2)
                    .justifyContent(AlignContent.FLEX_END).alignItems(AlignItems.CENTER).flexShrink(0));

            if (hasAlternate) {
                lengthOrCoolingBtn = new MiniGlyphButton(MiniGlyphButton.Glyph.COOLING);
                lengthOrCoolingBtn.button.setOnClick(e -> {
                    smartCooling = !smartCooling;
                    rebuildPreview();
                });
                controlsRow.addChild(lengthOrCoolingBtn.button);
            } else if (variableLength) {
                lengthOrCoolingBtn = cycleButton(MiniGlyphButton.Glyph.EXPAND, this::stepRepeats);
                controlsRow.addChild(lengthOrCoolingBtn.button);
            }

            layerBtn = cycleButton(MiniGlyphButton.Glyph.LAYER, this::stepLayer);
            formedBtn = new MiniGlyphButton(MiniGlyphButton.Glyph.FORMED);
            formedBtn.button.setOnClick(e -> {
                if (layerIndex == -1) {
                    formed = !formed;
                    rebuildPreview();
                }
            });
            controlsRow.addChild(layerBtn.button);
            controlsRow.addChild(formedBtn.button);

            UIElement headerRow = EcoLayout.row(titleLabel, controlsRow)
                .layout(l -> l.width(INNER_WIDTH).height(11)
                    .justifyContent(AlignContent.SPACE_BETWEEN).alignItems(AlignItems.CENTER));

            // 2. 3D scene viewport with floating clicked-block inspector slot
            scene = ClientMultiblockScene.createScene(previewWorld, true);
            scene.setOnSelected((pos, face) -> onBlockSelected(pos));
            scene.layout(l -> l.widthPercent(100).heightPercent(100));

            selectedSlot = new ItemSlot();
            selectedSlot.layout(l -> l
                .positionType(TaffyPosition.ABSOLUTE)
                .left(3)
                .top(3)
                .width(18)
                .height(18)
                .display(TaffyDisplay.NONE));

            UIElement viewport = new UIElement()
                .addClass("eco-preview-viewport")
                .layout(l -> l.width(INNER_WIDTH - 2).height(80));
            viewport.addChild(scene);
            viewport.addChild(selectedSlot);

            UIElement viewportFrame = new UIElement()
                .addClass("eco-preview-frame")
                .layout(l -> l.width(INNER_WIDTH).height(82).marginTop(3));
            viewportFrame.addChild(viewport);

            // 3. Bottom strip: left 3-row spec table (68x38) + right fixed 2x5 AE material slots (92x38)
            UIElement infoCol = EcoLayout.column()
                .addClass("eco-group-frame-compact")
                .layout(l -> l.width(68).height(38).gapRow(2).justifyContent(AlignContent.CENTER));
            for (int i = 0; i < INFO_ROW_COUNT; i++) {
                InfoRowView rowView = new InfoRowView(i % 2 == 0);
                infoRowViews.add(rowView);
                infoCol.addChild(rowView.root);
            }

            UIElement matGrid = EcoLayout.column().addClass("panel_border");
            for (int row = 0; row < MATERIAL_ROWS; row++) {
                UIElement rowEl = EcoLayout.row();
                for (int col = 0; col < MATERIAL_COLUMNS; col++) {
                    ItemSlot slot = new ItemSlot();
                    slot.layout(l -> l.width(18).height(18).flexShrink(0));
                    slot.xeiRecipeIngredient(IngredientIO.INPUT);
                    slot.xeiRecipeSlot(IngredientIO.INPUT, 1.0F);
                    materialSlots.add(slot);
                    rowEl.addChild(slot);
                }
                matGrid.addChild(rowEl);
            }
            matGrid.addEventListener(UIEvents.MOUSE_WHEEL, event -> {
                if (event.deltaY == 0.0D) {
                    return;
                }
                int maxRowOffset = Math.max(
                    0,
                    (currentMaterials.size() + MATERIAL_COLUMNS - 1) / MATERIAL_COLUMNS - MATERIAL_ROWS
                );
                if (maxRowOffset <= 0) {
                    return;
                }
                int nextOffset = Math.clamp(materialRowOffset + (event.deltaY > 0.0D ? -1 : 1), 0, maxRowOffset);
                if (nextOffset != materialRowOffset) {
                    materialRowOffset = nextOffset;
                    renderMaterialWindow();
                }
                event.hasHandler = true;
                event.stopImmediatePropagation();
            }, true);

            UIElement bottomRow = EcoLayout.row(infoCol, matGrid)
                .layout(l -> l.width(INNER_WIDTH).height(38).marginTop(4).gapColumn(2)
                    .justifyContent(AlignContent.SPACE_BETWEEN).alignItems(AlignItems.CENTER));

            UIElement root = EcoLayout.column(headerRow, viewportFrame, bottomRow)
                .addClass("eco-xei-recipe-root")
                .layout(l -> l.width(DEFAULT_WIDTH).height(DEFAULT_HEIGHT).alignItems(AlignItems.CENTER));

            rebuildPreview();
            return EcoModularUI.createPreview(root);
        }

        private MiniGlyphButton cycleButton(MiniGlyphButton.Glyph glyph, IntConsumer step) {
            MiniGlyphButton btn = new MiniGlyphButton(glyph);
            btn.button.setOnClick(e -> step.accept(1));
            btn.button.addEventListener(UIEvents.MOUSE_DOWN, event -> {
                if (event.button == 1) {
                    UISoundUtils.playButtonClickSound();
                    step.accept(-1);
                }
            });
            return btn;
        }

        private void stepRepeats(int delta) {
            StructureSpec<BlockState> spec = entry.spec(smartCooling);
            int span = spec.maxRepeats() - spec.minRepeats() + 1;
            if (span <= 1) {
                return;
            }
            repeats = spec.minRepeats() + Math.floorMod(repeats - spec.minRepeats() + delta, span);
            formed = false;
            rebuildPreview();
        }

        private void stepLayer(int delta) {
            layerIndex = Math.floorMod(layerIndex + 1 + delta, layerCount + 1) - 1;
            if (layerIndex != -1) {
                formed = false;
            }
            rebuildPreview();
        }

        private void onBlockSelected(BlockPos pos) {
            if (selectedSlot == null) {
                return;
            }
            BlockState state = previewWorld.world().getBlockState(pos);
            ItemStack stack = state.isAir() ? ItemStack.EMPTY : new ItemStack(state.getBlock());
            selectedSlot.setItem(stack, false);
            selectedSlot.layout(l -> l.display(stack.isEmpty() ? TaffyDisplay.NONE : TaffyDisplay.FLEX));
        }

        private void rebuildPreview() {
            StructureSpec<BlockState> activeSpec = entry.spec(smartCooling);
            repeats = Math.clamp(repeats, activeSpec.minRepeats(), activeSpec.maxRepeats());
            ACTIVE_SELECTIONS.put(entry.id(), new PreviewSelection(repeats, smartCooling));

            Set<BlockPos> allPositions = previewWorld.populate(
                activeSpec,
                StructureOrientation.of(Direction.NORTH, false),
                repeats,
                (slot, state) -> decoratePreviewState(state, formed, smartCooling)
            );

            int minY = Integer.MAX_VALUE;
            int maxY = Integer.MIN_VALUE;
            for (BlockPos pos : allPositions) {
                if (pos.getY() < minY) {
                    minY = pos.getY();
                }
                if (pos.getY() > maxY) {
                    maxY = pos.getY();
                }
            }
            layerCount = minY <= maxY ? (maxY - minY + 1) : 1;
            layerIndex = Math.clamp(layerIndex, -1, layerCount - 1);

            Set<BlockPos> rendered;
            if (layerIndex == -1) {
                rendered = allPositions;
            } else {
                int targetY = minY + layerIndex;
                rendered = new LinkedHashSet<>();
                for (BlockPos pos : allPositions) {
                    if (pos.getY() == targetY) {
                        rendered.add(pos);
                    }
                }
            }

            previewWorld.world().setBlockFilter(rendered::contains);
            if (scene != null) {
                scene.setRenderedCore(rendered);
            }
            if (selectedSlot != null) {
                selectedSlot.setItem(ItemStack.EMPTY, false);
                selectedSlot.layout(l -> l.display(TaffyDisplay.NONE));
            }

            currentMaterials = entry.requiredMaterials(repeats, smartCooling);
            materialRowOffset = 0;
            renderMaterialWindow();
            updateInfoRows(currentMaterials);
            updateControlVisuals(activeSpec);
        }

        private void renderMaterialWindow() {
            int start = materialRowOffset * MATERIAL_COLUMNS;
            for (int i = 0; i < materialSlots.size(); i++) {
                int idx = start + i;
                ItemSlot slot = materialSlots.get(i);
                if (idx < currentMaterials.size()) {
                    RequiredMaterial mat = currentMaterials.get(idx);
                    slot.setItem(new ItemStack(mat.item(), mat.count()), true);
                } else {
                    slot.setItem(ItemStack.EMPTY, true);
                }
            }
        }

        private void updateInfoRows(List<RequiredMaterial> materials) {
            List<EcoMultiblockPreviewInfo.Row> rows = EcoMultiblockPreviewInfo.rows(entry.controllerBlock(), materials);
            for (int i = 0; i < infoRowViews.size(); i++) {
                if (i < rows.size()) {
                    infoRowViews.get(i).bind(rows.get(i));
                } else {
                    infoRowViews.get(i).clear();
                }
            }
        }

        private void updateControlVisuals(StructureSpec<BlockState> activeSpec) {
            if (lengthOrCoolingBtn != null) {
                if (entry.hasSmartCoolingVariant()) {
                    lengthOrCoolingBtn.setSelected(smartCooling);
                    setControlTooltip(lengthOrCoolingBtn.button, List.of(
                        Component.translatable("gui.neoecoae.multiblock.preview.smart_cooling." + (smartCooling ? "on" : "off")),
                        Component.translatable("gui.neoecoae.multiblock.preview.smart_cooling.tooltip")
                    ));
                } else {
                    setControlTooltip(lengthOrCoolingBtn.button, List.of(
                        Component.translatable("gui.neoecoae.multiblock.preview.length", repeats + 4),
                        Component.translatable(
                            "gui.neoecoae.multiblock.preview.length.tooltip",
                            activeSpec.minRepeats() + 4,
                            activeSpec.maxRepeats() + 4
                        ),
                        Component.translatable("gui.neoecoae.multiblock.preview.cycle_hint")
                    ));
                }
            }
            if (layerBtn != null) {
                layerBtn.setSelected(layerIndex != -1);
                setControlTooltip(layerBtn.button, List.of(
                    layerIndex == -1
                        ? Component.translatable("gui.neoecoae.multiblock.preview.layer.all")
                        : Component.translatable("gui.neoecoae.multiblock.preview.layer", layerIndex + 1, layerCount),
                    Component.translatable("gui.neoecoae.multiblock.preview.layer.tooltip"),
                    Component.translatable("gui.neoecoae.multiblock.preview.cycle_hint")
                ));
            }
            if (formedBtn != null) {
                formedBtn.button.layout(l -> l.display(layerIndex == -1 ? TaffyDisplay.FLEX : TaffyDisplay.NONE));
                formedBtn.setSelected(formed);
                setControlTooltip(formedBtn.button, List.of(
                    Component.translatable("gui.neoecoae.multiblock.preview.formed.tooltip"),
                    Component.translatable(EcoMultiblockPreviewInfo.PREFIX + (formed ? "formed_on" : "formed_off"))
                ));
            }
        }

        private void setControlTooltip(UIElement element, List<Component> lines) {
            if (!controlTooltips.containsKey(element)) {
                element.addEventListener(UIEvents.HOVER_TOOLTIPS, event -> {
                    List<Component> current = controlTooltips.get(element);
                    if (current != null && !current.isEmpty()) {
                        event.hoverTooltips = HoverTooltips.create(current.toArray(Object[]::new));
                    }
                });
            }
            controlTooltips.put(element, lines);
        }
    }

    private static BlockState decoratePreviewState(BlockState state, boolean formed, boolean smartCooling) {
        BlockState decorated = state;
        for (Property<?> prop : decorated.getProperties()) {
            if (prop instanceof BooleanProperty boolProp && "formed".equals(boolProp.getName())) {
                decorated = decorated.setValue(boolProp, formed);
            }
        }
        if (decorated.getBlock() instanceof IntegratedWorkingStationBlock
            && decorated.hasProperty(IntegratedWorkingStationBlock.SMART_COOLING)) {
            decorated = decorated.setValue(IntegratedWorkingStationBlock.SMART_COOLING, formed && smartCooling);
        }
        return decorated;
    }

    private static final class InfoRowView {
        private final UIElement root;
        private final TextElement label;
        private final TextElement value;
        private EcoMultiblockPreviewInfo.@Nullable Row bound;

        private InfoRowView(boolean even) {
            this.label = new TextElement();
            this.label.addClass("eco-preview-info-label");
            this.label.layout(l -> l.width(32).height(10));

            this.value = new TextElement();
            this.value.addClass("eco-preview-info-value");
            this.value.layout(l -> l.width(26).height(10));

            this.root = EcoLayout.row(label, value)
                .addClass(even ? "eco-preview-info-row-even" : "eco-preview-info-row-odd")
                .layout(l -> l.width(62).height(10).justifyContent(AlignContent.SPACE_BETWEEN).alignItems(AlignItems.CENTER));
            this.root.addEventListener(UIEvents.HOVER_TOOLTIPS, event -> {
                EcoMultiblockPreviewInfo.Row current = bound;
                if (current != null) {
                    event.hoverTooltips = HoverTooltips.create(
                        current.label().copy().append(": ").append(current.value()),
                        current.help(),
                        Component.translatable(EcoMultiblockPreviewInfo.PREFIX + "scope")
                    );
                }
            });
        }

        private void bind(EcoMultiblockPreviewInfo.Row row) {
            this.bound = row;
            this.label.setText(row.label());
            this.value.setText(row.value());
            this.root.layout(l -> l.display(TaffyDisplay.FLEX));
        }

        private void clear() {
            this.bound = null;
            this.root.layout(l -> l.display(TaffyDisplay.NONE));
        }
    }

    /**
     * Compact 10x10 light AE-style toolbar button composed around a real {@link Button} so
     * {@code button.eco-preview-mini-btn:host} LSS selectors always match, overlaid with crisp 1px glyphs.
     */
    private static final class MiniGlyphButton {
        private static final ColorRectTexture INK = new ColorRectTexture(0xFF3F3D52);
        private static final ColorRectTexture COOL_ACCENT = new ColorRectTexture(0xFF39A7D6);

        enum Glyph {
            EXPAND,
            LAYER,
            FORMED,
            COOLING
        }

        private final Button button;
        private boolean selected = false;

        private MiniGlyphButton(Glyph glyph) {
            this.button = new Button().noText();
            this.button.addClass("eco-preview-mini-btn");
            this.button.layout(l -> l.width(10).height(10).paddingAll(0));

            UIElement icon = new UIElement() {
                @Override
                protected void drawBackgroundAdditional(IGUIContext context) {
                    float x = getPositionX() + 1;
                    float y = getPositionY() + 1;
                    switch (glyph) {
                        case EXPAND -> {
                            context.drawTexture(INK, x + 1, y + 3, 6, 1);
                            context.drawTexture(INK, x + 1, y + 2, 1, 3);
                            context.drawTexture(INK, x + 6, y + 2, 1, 3);
                        }
                        case LAYER -> {
                            context.drawTexture(INK, x + 1, y + 1, 6, 1);
                            context.drawTexture(INK, x + 1, y + 3, 6, 1);
                            context.drawTexture(INK, x + 1, y + 5, 6, 1);
                        }
                        case FORMED -> {
                            context.drawTexture(INK, x + 1, y + 1, 6, 1);
                            context.drawTexture(INK, x + 1, y + 6, 6, 1);
                            context.drawTexture(INK, x + 1, y + 2, 1, 4);
                            context.drawTexture(INK, x + 6, y + 2, 1, 4);
                        }
                        case COOLING -> {
                            context.drawTexture(INK, x + 3, y + 1, 2, 4);
                            context.drawTexture(COOL_ACCENT, x + 2, y + 4, 4, 3);
                        }
                    }
                }
            };
            icon.setAllowHitTest(false);
            icon.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(0).top(0).widthPercent(100).heightPercent(100));
            this.button.addChild(icon);
        }

        private void setSelected(boolean selected) {
            if (this.selected == selected) {
                return;
            }
            this.selected = selected;
            button.removeClass(selected ? "eco-preview-mini-btn" : "eco-preview-mini-btn-active");
            button.addClass(selected ? "eco-preview-mini-btn-active" : "eco-preview-mini-btn");
        }
    }
}
