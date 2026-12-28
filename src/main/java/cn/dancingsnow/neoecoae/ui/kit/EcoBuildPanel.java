package cn.dancingsnow.neoecoae.ui.kit;

import cn.dancingsnow.neoecoae.client.multiblock.ClientConflictHighlighter;
import cn.dancingsnow.neoecoae.client.multiblock.ClientMultiblockScene;
import cn.dancingsnow.neoecoae.multiblock.BuildPlan;
import cn.dancingsnow.neoecoae.multiblock.BuildPlanner;
import cn.dancingsnow.neoecoae.multiblock.StructureOrientation;
import cn.dancingsnow.neoecoae.multiblock.StructureSpec;
import cn.dancingsnow.neoecoae.multiblock.world.LevelWorldView;
import cn.dancingsnow.neoecoae.multiblock.world.RequiredMaterial;
import cn.dancingsnow.neoecoae.multiblock.world.WorldBuildExecutor;
import com.lowdragmc.lowdraglib2.gui.sync.rpc.RPCEmitter;
import com.lowdragmc.lowdraglib2.gui.sync.rpc.RPCEventBuilder;
import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.texture.ItemStackTexture;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextElement;
import com.lowdragmc.lowdraglib2.gui.ui.event.HoverTooltips;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.gui.util.WindowDragHelper;
import dev.vfyjxf.taffy.style.AlignContent;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.TaffyDisplay;
import dev.vfyjxf.taffy.style.TaffyPosition;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/**
 * Reusable floating LDLib2 multiblock builder window driven directly by {@link StructureSpec}{@code <BlockState>}.
 *
 * <p>The 3D virtual preview ({@code TrackedDummyWorld} + {@code Scene}) is strictly client-only and attached
 * exclusively inside {@code player.level().isClientSide()} via {@link ClientMultiblockScene}; the server never
 * instantiates any virtual world or scene renderer.
 */
public final class EcoBuildPanel {
    private static final int MATERIAL_COLS = 5;
    private static final int MATERIAL_VISIBLE_ROWS = 2;
    private static final int VISIBLE_MATERIAL_SLOTS = MATERIAL_COLS * MATERIAL_VISIBLE_ROWS;
    private static final int CONFLICT_TOOLTIP_LIMIT = 8;

    public record VariantOption(
        Component label,
        Component description,
        Supplier<ItemStack> icon,
        Supplier<StructureSpec<BlockState>> spec
    ) {
        public VariantOption(Component label, Supplier<ItemStack> icon, Supplier<StructureSpec<BlockState>> spec) {
            this(label, Component.empty(), icon, spec);
        }
    }

    private EcoBuildPanel() {
    }

    public static UIElement createFloatingWindow(
        Component title,
        Player player,
        BlockPos controllerPos,
        Supplier<Direction> frontFacingSupplier,
        List<VariantOption> variants,
        Runnable onBuildCompleted
    ) {
        if (variants.isEmpty()) {
            throw new IllegalArgumentException("EcoBuildPanel requires at least one VariantOption");
        }

        StructureSpec<BlockState> initialSpec = variants.getFirst().spec().get();
        boolean variableLength = initialSpec.maxRepeats() > initialSpec.minRepeats();
        boolean mirrorable = initialSpec.mirrorable();
        boolean hasOptionalVariants = variants.size() > 1;

        AtomicInteger selectedVariant = new AtomicInteger(0);
        AtomicInteger selectedRepeats = new AtomicInteger(initialSpec.maxRepeats());
        AtomicBoolean selectedMirrored = new AtomicBoolean(false);
        // If a variable-length / mirrorable structure is already formed at controllerPos, seed the controls from it.
        if (variableLength || mirrorable) {
            LevelWorldView initWorld = new LevelWorldView(player.level());
            Direction initFacing = frontFacingSupplier.get();
            Integer normalRep = detectCurrentRepeats(initialSpec, initWorld, controllerPos, StructureOrientation.of(initFacing, false));
            if (normalRep != null) {
                selectedRepeats.set(normalRep);
                selectedMirrored.set(false);
            } else if (mirrorable) {
                Integer mirroredRep = detectCurrentRepeats(initialSpec, initWorld, controllerPos, StructureOrientation.of(initFacing, true));
                if (mirroredRep != null) {
                    selectedRepeats.set(mirroredRep);
                    selectedMirrored.set(true);
                }
            }
        }
        AtomicInteger materialRowOffset = new AtomicInteger(0);
        AtomicInteger previewRevision = new AtomicInteger(0);

        List<RequiredMaterial> currentMaterials = new ArrayList<>();
        List<Component> currentStatusTooltip = new ArrayList<>();
        List<BlockPos> currentConflicts = new ArrayList<>();
        List<BlockPos> currentUnloaded = new ArrayList<>();

        UIElement window = EcoLayout.column()
            .addClass("panel_bg")
            .addClass("eco-builder-window")
            .layout(l -> l
                .positionType(TaffyPosition.ABSOLUTE)
                .left(0)
                .top(-8)
                .width(176)
                .display(TaffyDisplay.NONE));
        window.setOverflowVisible(true);

        // Server-authoritative build RPC: bit-packed (variantIdx:8 | repeats:16 | mirrored:1)
        RPCEmitter buildRpc = window.addRPCEvent(RPCEventBuilder.simple(Integer.class, packed -> {
            if (!(player instanceof ServerPlayer serverPlayer) || packed == null) {
                return;
            }
            int variantIdx = Math.clamp(packed & 0xFF, 0, variants.size() - 1);
            StructureSpec<BlockState> spec = variants.get(variantIdx).spec().get();
            int repeats = Math.clamp((packed >>> 8) & 0xFFFF, spec.minRepeats(), spec.maxRepeats());
            boolean mirrored = spec.mirrorable() && ((packed >>> 24) & 1) != 0;
            StructureOrientation orientation = StructureOrientation.of(frontFacingSupplier.get(), mirrored);

            ServerLevel serverLevel = serverPlayer.level();
            LevelWorldView serverWorld = new LevelWorldView(serverLevel);
            Integer currentRepeats = detectCurrentRepeats(spec, serverWorld, controllerPos, orientation);
            BuildPlan<BlockState> plan = BuildPlanner.plan(
                spec,
                serverWorld,
                controllerPos,
                orientation,
                repeats,
                currentRepeats,
                state -> state.isAir() || state.canBeReplaced()
            );
            List<RequiredMaterial> mats = RequiredMaterial.summarize(plan);
            if (!plan.canBuild() || !WorldBuildExecutor.hasAllMaterials(serverPlayer, mats)) {
                return;
            }
            if (WorldBuildExecutor.buildInstant(serverLevel, plan, serverPlayer)) {
                onBuildCompleted.run();
                serverPlayer.closeContainer();
            }
        }));

        // 1. Header bar + top-right AE2 Back button (matching AE2/legacy floating builder chrome)
        TextElement titleLabel = new TextElement();
        titleLabel.setText(title);
        titleLabel.addClass("eco-title");
        titleLabel.layout(l -> l.width(136).marginLeft(1).height(10));

        UIElement titleBar = EcoLayout.row(titleLabel)
            .layout(l -> l.width(162).height(11).alignItems(AlignItems.CENTER));
        window.addChild(titleBar);
        WindowDragHelper.setDragMove(titleBar, window, e -> true, e -> {});

        Button closeBtn = EcoSideBar.createIconButton("eco-icon-back");
        closeBtn.layout(l -> l
            .positionType(TaffyPosition.ABSOLUTE)
            .right(5)
            .top(-7)
            .width(18)
            .height(20)
            .paddingAll(0));
        closeBtn.setOnClick(e -> window.layout(l -> l.display(TaffyDisplay.NONE)));
        closeBtn.addEventListener(UIEvents.HOVER_TOOLTIPS, event -> event.hoverTooltips = HoverTooltips.create(
            Component.translatable("gui.neoecoae.builder.close").withStyle(ChatFormatting.WHITE)
        ));
        window.addChild(closeBtn);

        // 2. 3D Preview Viewport (162x92; strictly client-only TrackedDummyWorld + Scene)
        UIElement sceneHost = new UIElement().layout(l -> l.width(158).height(88));
        UIElement previewViewport = EcoLayout.row(sceneHost)
            .addClass("eco-preview-viewport")
            .layout(l -> l.width(160).height(90));
        UIElement previewFrame = EcoLayout.row(previewViewport)
            .addClass("eco-preview-frame")
            .layout(l -> l.width(162).height(92));
        window.addChild(previewFrame);

        if (player.level().isClientSide()) {
            attachClientScene(
                sceneHost,
                () -> variants.get(selectedVariant.get()).spec().get(),
                selectedRepeats::get,
                selectedMirrored::get,
                previewRevision::get
            );
        }

        // 3. Middle Row (162px = 68px Controls Card + 4px gap + 90px 5x2 Materials Grid)
        TextElement lengthLabel = new TextElement();
        lengthLabel.addClass("eco-label-xxs-center");
        lengthLabel.layout(l -> l.width(variableLength ? 36 : 64).height(7));
        lengthLabel.setOverflowVisible(false);

        Button decLengthBtn = EcoSideBar.createTextButton(Component.literal("-"), 13, 13);
        Button incLengthBtn = EcoSideBar.createTextButton(Component.literal("+"), 13, 13);

        UIElement row1 = variableLength
            ? EcoLayout.row(decLengthBtn, lengthLabel, incLengthBtn)
                .layout(l -> l.width(64).height(14).justifyContent(AlignContent.SPACE_BETWEEN).alignItems(AlignItems.CENTER))
            : EcoLayout.row(lengthLabel)
                .layout(l -> l.width(64).height(14).justifyContent(AlignContent.CENTER).alignItems(AlignItems.CENTER));

        TextElement switchLabel = new TextElement();
        switchLabel.addClass("eco-label-xxs");
        switchLabel.layout(l -> l.width(38).height(7));
        switchLabel.setOverflowVisible(false);

        Button optionSwitch = new Button().noText();
        optionSwitch.addClass("eco-switch-off");
        optionSwitch.layout(l -> l.width(22).height(12).paddingAll(0));

        UIElement row2;
        if (mirrorable) {
            switchLabel.setText("gui.neoecoae.builder.mirror", true);
            row2 = EcoLayout.row(switchLabel, optionSwitch)
                .layout(l -> l.width(64).height(14).justifyContent(AlignContent.SPACE_BETWEEN).alignItems(AlignItems.CENTER));
        } else if (hasOptionalVariants) {
            switchLabel.setText("gui.neoecoae.builder.optional_module", true);
            row2 = EcoLayout.row(switchLabel, optionSwitch)
                .layout(l -> l.width(64).height(14).justifyContent(AlignContent.SPACE_BETWEEN).alignItems(AlignItems.CENTER));
        } else {
            row2 = new UIElement().layout(l -> l.width(64).height(14));
        }

        UIElement controlsCard = EcoLayout.column(row1, row2)
            .addClass("eco-builder-card")
            .layout(l -> l.width(68).height(36).justifyContent(AlignContent.SPACE_BETWEEN));

        // 5x2 Materials Grid (90x36 = 5*18 x 2*18, wheel-scrollable across all required items)
        List<MaterialSlotView> materialSlots = new ArrayList<>(VISIBLE_MATERIAL_SLOTS);
        UIElement materialsGrid = EcoLayout.column()
            .addClass("panel_border")
            .layout(l -> l.width(MATERIAL_COLS * 18).height(MATERIAL_VISIBLE_ROWS * 18));
        for (int r = 0; r < MATERIAL_VISIBLE_ROWS; r++) {
            UIElement matRow = EcoLayout.row();
            for (int c = 0; c < MATERIAL_COLS; c++) {
                MaterialSlotView view = new MaterialSlotView();
                materialSlots.add(view);
                matRow.addChild(view.root);
            }
            materialsGrid.addChild(matRow);
        }

        UIElement middleRow = EcoLayout.row(controlsCard, materialsGrid)
            .layout(l -> l.width(162).height(36).gapColumn(4).alignItems(AlignItems.CENTER));
        window.addChild(middleRow);

        // 4. Footer Row (162px = Status Bar [86 or 106] + Optional Variant Icon [18x20] + Build Button [54x18])
        int statusWidth = hasOptionalVariants ? 86 : 106;
        TextElement statusText = new TextElement();
        statusText.addClass("eco-label-xxs-ok");
        statusText.layout(l -> l.width(statusWidth - 8).height(7));
        statusText.setOverflowVisible(false);

        UIElement statusBar = EcoLayout.row(statusText)
            .addClass("eco-builder-status-bar")
            .layout(l -> l.width(statusWidth).height(18).alignItems(AlignItems.CENTER));
        statusBar.addEventListener(UIEvents.HOVER_TOOLTIPS, event -> {
            if (!currentStatusTooltip.isEmpty()) {
                event.hoverTooltips = HoverTooltips.create(currentStatusTooltip.toArray(Object[]::new));
            }
        });

        Button variantIconBtn = new Button().noText();
        variantIconBtn.addClass("eco-toolbar-btn");
        variantIconBtn.layout(l -> l.width(18).height(20).paddingAll(0));
        UIElement variantIconEl = new UIElement()
            .addClass("eco-icon-layer")
            .layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(1).top(1).width(16).height(16));
        variantIconEl.setAllowHitTest(false);
        variantIconBtn.addChild(variantIconEl);
        variantIconBtn.addEventListener(UIEvents.MOUSE_ENTER, e -> variantIconEl.layout(l -> l.top(2)));
        variantIconBtn.addEventListener(UIEvents.MOUSE_LEAVE, e -> variantIconEl.layout(l -> l.top(1)));
        variantIconBtn.addEventListener(UIEvents.HOVER_TOOLTIPS, event -> {
            VariantOption active = variants.get(selectedVariant.get());
            List<Object> lines = new ArrayList<>();
            lines.add(active.label().copy().withStyle(ChatFormatting.WHITE));
            if (!active.description().getString().isEmpty()) {
                lines.add(active.description().copy().withStyle(ChatFormatting.GRAY));
            }
            lines.add(Component.translatable("gui.neoecoae.builder.variant_hint").withStyle(ChatFormatting.GRAY));
            event.hoverTooltips = HoverTooltips.create(lines.toArray());
        });

        Button buildBtn = EcoSideBar.createTextButton(
            Component.translatable("gui.neoecoae.builder.build"),
            54,
            18
        );
        buildBtn.addEventListener(UIEvents.HOVER_TOOLTIPS, event -> {
            if (!currentStatusTooltip.isEmpty()) {
                event.hoverTooltips = HoverTooltips.create(currentStatusTooltip.toArray(Object[]::new));
            }
        });

        UIElement footerRow = hasOptionalVariants
            ? EcoLayout.row(statusBar, variantIconBtn, buildBtn)
                .layout(l -> l.width(162).height(20).gapColumn(2).alignItems(AlignItems.CENTER))
            : EcoLayout.row(statusBar, buildBtn)
                .layout(l -> l.width(162).height(20).gapColumn(2).alignItems(AlignItems.CENTER));
        window.addChild(footerRow);

        // Live refresh logic (client-side preview, materials, status & tooltips)
        Runnable refreshMaterialsGrid = () -> {
            int totalRows = Math.ceilDiv(currentMaterials.size(), MATERIAL_COLS);
            int maxOffset = Math.max(0, totalRows - MATERIAL_VISIBLE_ROWS);
            int offset = Math.clamp(materialRowOffset.get(), 0, maxOffset);
            materialRowOffset.set(offset);

            int startIdx = offset * MATERIAL_COLS;
            boolean creative = player.isCreative();
            for (int i = 0; i < VISIBLE_MATERIAL_SLOTS; i++) {
                int idx = startIdx + i;
                MaterialSlotView view = materialSlots.get(i);
                if (idx < currentMaterials.size()) {
                    RequiredMaterial mat = currentMaterials.get(idx);
                    int owned = creative ? mat.count() : WorldBuildExecutor.countAvailable(player, mat.item());
                    view.show(new ItemStack(mat.item()), mat.count(), owned, creative);
                } else {
                    view.clear();
                }
            }
        };

        Runnable refreshAll = () -> {
            VariantOption active = variants.get(selectedVariant.get());
            StructureSpec<BlockState> spec = active.spec().get();
            int repeats = Math.clamp(selectedRepeats.get(), spec.minRepeats(), spec.maxRepeats());
            selectedRepeats.set(repeats);
            boolean mirrored = spec.mirrorable() && selectedMirrored.get();
            selectedMirrored.set(mirrored);

            if (variableLength) {
                lengthLabel.setText(Component.translatable("gui.neoecoae.builder.length", repeats));
            } else {
                lengthLabel.setText(Component.translatable("gui.neoecoae.builder.fixed_size"));
            }

            boolean switchOn = mirrorable ? mirrored : selectedVariant.get() > 0;
            optionSwitch.removeClass(switchOn ? "eco-switch-off" : "eco-switch-on");
            optionSwitch.addClass(switchOn ? "eco-switch-on" : "eco-switch-off");

            if (hasOptionalVariants) {
                ItemStack iconStack = active.icon().get();
                variantIconEl.getStyle().backgroundTexture(
                    iconStack.isEmpty() ? IGuiTexture.EMPTY : new ItemStackTexture(iconStack)
                );
            }

            Level level = player.level();
            LevelWorldView levelView = new LevelWorldView(level);
            StructureOrientation orientation = StructureOrientation.of(frontFacingSupplier.get(), mirrored);
            Integer currentRepeats = detectCurrentRepeats(spec, levelView, controllerPos, orientation);
            BuildPlan<BlockState> plan = BuildPlanner.plan(
                spec,
                levelView,
                controllerPos,
                orientation,
                repeats,
                currentRepeats,
                state -> state.isAir() || state.canBeReplaced()
            );

            currentMaterials.clear();
            currentMaterials.addAll(RequiredMaterial.summarize(plan));
            currentConflicts.clear();
            currentConflicts.addAll(plan.conflicts());
            currentUnloaded.clear();
            currentUnloaded.addAll(plan.unloadedPositions());
            refreshMaterialsGrid.run();

            if (level.isClientSide() && window.isDisplayed()) {
                if (!currentConflicts.isEmpty() || !currentUnloaded.isEmpty()) {
                    highlightConflictsClient(level, currentConflicts, currentUnloaded);
                } else {
                    clearConflictsClient();
                }
            }

            boolean hasItems = WorldBuildExecutor.hasAllMaterials(player, currentMaterials);
            boolean okStatus;
            Component statusComponent;
            if (!plan.canBuild()) {
                okStatus = false;
                statusComponent = Component.translatable("gui.neoecoae.builder.status.conflicts");
            } else if (plan.isAlreadyComplete()) {
                okStatus = true;
                statusComponent = Component.translatable("gui.neoecoae.builder.status.complete");
            } else if (!hasItems) {
                okStatus = false;
                statusComponent = Component.translatable("gui.neoecoae.builder.status.missing_items");
            } else {
                okStatus = true;
                statusComponent = Component.translatable("gui.neoecoae.builder.status.ready");
            }

            statusText.setText(statusComponent);
            statusText.removeClass(okStatus ? "eco-label-xxs-danger" : "eco-label-xxs-ok");
            statusText.addClass(okStatus ? "eco-label-xxs-ok" : "eco-label-xxs-danger");

            currentStatusTooltip.clear();
            currentStatusTooltip.add(statusComponent.copy().withStyle(ChatFormatting.WHITE));
            currentStatusTooltip.add(Component.translatable(
                "gui.neoecoae.builder.summary",
                plan.placeQueue().size(),
                plan.reusedCount()
            ).withStyle(ChatFormatting.GRAY));
            if (!plan.conflicts().isEmpty() || !plan.unloadedPositions().isEmpty()) {
                currentStatusTooltip.add(Component.translatable(
                    "gui.neoecoae.builder.conflicts",
                    plan.conflicts().size(),
                    plan.unloadedPositions().size()
                ).withStyle(ChatFormatting.GRAY));
                int limit = Math.min(CONFLICT_TOOLTIP_LIMIT, plan.conflicts().size());
                for (int i = 0; i < limit; i++) {
                    BlockPos pos = plan.conflicts().get(i);
                    currentStatusTooltip.add(Component.literal(
                        pos.getX() + ", " + pos.getY() + ", " + pos.getZ()
                    ).withStyle(ChatFormatting.GRAY));
                }
                currentStatusTooltip.add(Component.translatable(
                    "gui.neoecoae.builder.click_highlight"
                ).withStyle(ChatFormatting.GRAY));
            }
        };

        statusBar.addEventListener(UIEvents.MOUSE_DOWN, e -> {
            if (e.button == 0
                && player.level().isClientSide()
                && (!currentConflicts.isEmpty() || !currentUnloaded.isEmpty())) {
                highlightConflictsClient(player.level(), currentConflicts, currentUnloaded);
                player.closeContainer();
            }
        });

        // Wire controls
        decLengthBtn.setOnClick(e -> {
            StructureSpec<BlockState> spec = variants.get(selectedVariant.get()).spec().get();
            selectedRepeats.set(Math.max(spec.minRepeats(), selectedRepeats.get() - 1));
            previewRevision.incrementAndGet();
            refreshAll.run();
        });
        incLengthBtn.setOnClick(e -> {
            StructureSpec<BlockState> spec = variants.get(selectedVariant.get()).spec().get();
            selectedRepeats.set(Math.min(spec.maxRepeats(), selectedRepeats.get() + 1));
            previewRevision.incrementAndGet();
            refreshAll.run();
        });
        optionSwitch.setOnClick(e -> {
            if (mirrorable) {
                selectedMirrored.set(!selectedMirrored.get());
            } else if (hasOptionalVariants) {
                selectedVariant.set((selectedVariant.get() + 1) % variants.size());
            }
            previewRevision.incrementAndGet();
            refreshAll.run();
        });
        optionSwitch.addEventListener(UIEvents.HOVER_TOOLTIPS, event -> {
            if (mirrorable) {
                event.hoverTooltips = HoverTooltips.create(
                    Component.translatable("gui.neoecoae.builder.mirror").withStyle(ChatFormatting.WHITE),
                    Component.translatable(selectedMirrored.get()
                        ? "gui.neoecoae.common.enabled"
                        : "gui.neoecoae.common.disabled").withStyle(ChatFormatting.GRAY)
                );
            } else if (hasOptionalVariants) {
                VariantOption active = variants.get(selectedVariant.get());
                event.hoverTooltips = HoverTooltips.create(
                    Component.translatable("gui.neoecoae.builder.optional_module").withStyle(ChatFormatting.WHITE),
                    active.label().copy().withStyle(ChatFormatting.GRAY)
                );
            }
        });
        variantIconBtn.setOnClick(e -> {
            int step = e.button == 1 ? -1 : 1;
            selectedVariant.set(Math.floorMod(selectedVariant.get() + step, variants.size()));
            previewRevision.incrementAndGet();
            refreshAll.run();
        });
        buildBtn.setOnClick(e -> {
            if (!currentConflicts.isEmpty() || !currentUnloaded.isEmpty()) {
                if (player.level().isClientSide()) {
                    highlightConflictsClient(player.level(), currentConflicts, currentUnloaded);
                    player.closeContainer();
                }
                return;
            }
            if (player.level().isClientSide()) {
                clearConflictsClient();
            }
            int packed = (selectedVariant.get() & 0xFF)
                | ((selectedRepeats.get() & 0xFFFF) << 8)
                | ((selectedMirrored.get() ? 1 : 0) << 24);
            buildRpc.send(packed);
            refreshAll.run();
        });
        materialsGrid.addEventListener(UIEvents.MOUSE_WHEEL, e -> {
            int totalRows = Math.ceilDiv(currentMaterials.size(), MATERIAL_COLS);
            int maxOffset = Math.max(0, totalRows - MATERIAL_VISIBLE_ROWS);
            if (maxOffset <= 0 || e.deltaY == 0) {
                return;
            }
            int next = Math.clamp(materialRowOffset.get() + (e.deltaY > 0 ? -1 : 1), 0, maxOffset);
            if (next != materialRowOffset.get()) {
                materialRowOffset.set(next);
                refreshMaterialsGrid.run();
            }
            e.hasHandler = true;
            e.stopImmediatePropagation();
        });

        // Periodic client refresh while open so inventory / block changes reflect live
        if (player.level().isClientSide()) {
            AtomicInteger tickCounter = new AtomicInteger(0);
            window.addEventListener(UIEvents.TICK, e -> {
                if (!window.isDisplayed()) {
                    return;
                }
                if (tickCounter.getAndIncrement() % 10 == 0) {
                    refreshAll.run();
                }
            });
        }

        refreshAll.run();
        return window;
    }

    private static @Nullable Integer detectCurrentRepeats(
        StructureSpec<BlockState> spec,
        LevelWorldView world,
        BlockPos controllerPos,
        StructureOrientation orientation
    ) {
        if (spec.maxRepeats() <= spec.minRepeats()) {
            return null;
        }
        for (int rep = spec.maxRepeats(); rep >= spec.minRepeats(); rep--) {
            boolean allMatch = true;
            for (var slot : spec.resolveSlots(rep)) {
                BlockPos pos = orientation.localToWorld(controllerPos, slot.localPos());
                if (!world.isLoaded(pos) || !slot.rule().matches(world.get(pos), orientation)) {
                    allMatch = false;
                    break;
                }
            }
            if (allMatch) {
                return rep;
            }
        }
        return null;
    }

    private static void highlightConflictsClient(
        Level level,
        List<BlockPos> conflicts,
        List<BlockPos> unloaded
    ) {
        ClientConflictHighlighter.highlight(level.dimension(), conflicts, unloaded);
    }

    private static void clearConflictsClient() {
        ClientConflictHighlighter.clear();
    }

    /**
     * Kept as an isolated helper invoked strictly when {@code player.level().isClientSide()} so dedicated servers
     * never instantiate {@code TrackedDummyWorld} or LDLib2 {@code Scene}.
     */
    private static void attachClientScene(
        UIElement sceneHost,
        Supplier<StructureSpec<BlockState>> specSupplier,
        java.util.function.IntSupplier repeatsSupplier,
        java.util.function.BooleanSupplier mirroredSupplier,
        java.util.function.IntSupplier revisionSupplier
    ) {
        ClientMultiblockScene.attach(sceneHost, () -> {
            StructureSpec<BlockState> spec = specSupplier.get();
            int repeats = Math.clamp(repeatsSupplier.getAsInt(), spec.minRepeats(), spec.maxRepeats());
            boolean mirrored = spec.mirrorable() && mirroredSupplier.getAsBoolean();
            return new ClientMultiblockScene.PreviewRequest(
                spec,
                StructureOrientation.of(Direction.NORTH, mirrored),
                repeats,
                revisionSupplier.getAsInt()
            );
        });
    }

    private static final class MaterialSlotView {
        private final UIElement root;
        private final UIElement iconEl;
        private final TextElement countEl;
        private ItemStack currentStack = ItemStack.EMPTY;
        private int requiredCount = 0;
        private int ownedCount = 0;
        private boolean creativeMode = false;

        private MaterialSlotView() {
            this.iconEl = new UIElement().layout(l -> l
                .positionType(TaffyPosition.ABSOLUTE)
                .left(1)
                .top(1)
                .width(16)
                .height(16));
            this.iconEl.setAllowHitTest(false);

            this.countEl = new TextElement();
            this.countEl.addClass("eco-material-count-ok");
            this.countEl.layout(l -> l
                .positionType(TaffyPosition.ABSOLUTE)
                .right(1)
                .bottom(0)
                .width(16)
                .height(8));
            this.countEl.setAllowHitTest(false);

            this.root = new UIElement()
                .addClass("eco-material-slot")
                .addChild(iconEl)
                .addChild(countEl)
                .layout(l -> l.width(18).height(18));

            this.root.addEventListener(UIEvents.HOVER_TOOLTIPS, event -> {
                if (currentStack.isEmpty()) {
                    return;
                }
                Component statusLine = creativeMode || ownedCount >= requiredCount
                    ? Component.translatable("gui.neoecoae.builder.material_enough")
                    : Component.translatable("gui.neoecoae.builder.material_missing", ownedCount, requiredCount);
                event.hoverTooltips = HoverTooltips.create(
                    currentStack.getHoverName().copy().withStyle(ChatFormatting.WHITE),
                    Component.translatable("gui.neoecoae.builder.material_required", requiredCount)
                        .withStyle(ChatFormatting.GRAY),
                    statusLine.copy().withStyle(ChatFormatting.GRAY)
                );
            });
        }

        private void show(ItemStack stack, int required, int owned, boolean creative) {
            this.currentStack = stack;
            this.requiredCount = required;
            this.ownedCount = owned;
            this.creativeMode = creative;
            this.iconEl.getStyle().backgroundTexture(new ItemStackTexture(stack));
            this.countEl.setText(Component.literal(String.valueOf(required)));
            boolean enough = creative || owned >= required;
            this.countEl.removeClass(enough ? "eco-material-count-missing" : "eco-material-count-ok");
            this.countEl.addClass(enough ? "eco-material-count-ok" : "eco-material-count-missing");
        }

        private void clear() {
            this.currentStack = ItemStack.EMPTY;
            this.requiredCount = 0;
            this.ownedCount = 0;
            this.iconEl.getStyle().backgroundTexture(IGuiTexture.EMPTY);
            this.countEl.setText(Component.empty());
        }
    }
}
