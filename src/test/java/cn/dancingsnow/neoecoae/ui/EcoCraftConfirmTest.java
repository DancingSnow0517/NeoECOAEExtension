package cn.dancingsnow.neoecoae.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import appeng.api.crafting.IPatternDetails;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;
import cn.dancingsnow.neoecoae.computation.engine.plan.Ae2CraftingPlannerBridge;
import cn.dancingsnow.neoecoae.computation.engine.plan.ComputatioPlanner;
import cn.dancingsnow.neoecoae.computation.engine.plan.EcoCraftingPlan;
import cn.dancingsnow.neoecoae.computation.engine.plan.PlanGraph;
import cn.dancingsnow.neoecoae.computation.engine.plan.PlanGraph.InputSpec;
import cn.dancingsnow.neoecoae.computation.engine.plan.PlanGraph.ProcessSpec;
import cn.dancingsnow.neoecoae.computation.engine.plan.PlanResult;
import cn.dancingsnow.neoecoae.computation.engine.plan.PlannerOptions;
import cn.dancingsnow.neoecoae.network.EcoCraftConfirmSyncPayload;
import cn.dancingsnow.neoecoae.network.EcoCraftConfirmSyncPayload.PlanEntry;
import cn.dancingsnow.neoecoae.ui.computation.EcoCraftConfirmMenu;
import cn.dancingsnow.neoecoae.ui.computation.EcoCraftConfirmPanel;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.style.Stylesheet;
import java.io.IOException;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.neoforged.testframework.junit.EphemeralTestServerProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

@ExtendWith(EphemeralTestServerProvider.class)
final class EcoCraftConfirmTest {
    private static BigInteger bi(long v) {
        return BigInteger.valueOf(v);
    }

    private static IPatternDetails dummyPattern(AEItemKey def, List<GenericStack> outputs) {
        return new IPatternDetails() {
            @Override
            public AEItemKey getDefinition() {
                return def;
            }

            @Override
            public IInput[] getInputs() {
                return new IInput[0];
            }

            @Override
            public List<GenericStack> getOutputs() {
                return outputs;
            }

            @Override
            public boolean supportsPushInputsToExternalInventory() {
                return true;
            }
        };
    }

    @Test
    void ecoCraftingPlanExtractsCyclesBorrowedAndReturnableSeedsConservingStock(
        net.minecraft.server.MinecraftServer server
    ) {
        AEKey template = AEItemKey.of(Items.NETHERITE_UPGRADE_SMITHING_TEMPLATE);
        AEKey diamond = AEItemKey.of(Items.DIAMOND);
        AEKey netherrack = AEItemKey.of(Items.NETHERRACK);
        AEKey sword = AEItemKey.of(Items.NETHERITE_SWORD);

        IPatternDetails dupPattern = dummyPattern(
            AEItemKey.of(Items.PAPER),
            List.of(new GenericStack(template, 2L))
        );
        IPatternDetails swordPattern = dummyPattern(
            AEItemKey.of(Items.BOOK),
            List.of(new GenericStack(sword, 1L))
        );

        ProcessSpec<AEKey, IPatternDetails> dup = new ProcessSpec<>(
            dupPattern,
            100L,
            List.of(
                new InputSpec<>(bi(1), List.of(template)),
                new InputSpec<>(bi(7), List.of(diamond)),
                new InputSpec<>(bi(1), List.of(netherrack))
            ),
            Map.of(template, bi(2)),
            false
        );
        ProcessSpec<AEKey, IPatternDetails> smith = new ProcessSpec<>(
            swordPattern,
            100L,
            List.of(new InputSpec<>(bi(1), List.of(template))),
            Map.of(sword, bi(1)),
            false
        );

        // Zero template in stock, 1 template loanable from another active ECO CPU.
        PlanGraph<AEKey, IPatternDetails> graph = new PlanGraph<>(
            Map.of(diamond, bi(1000), netherrack, bi(200)),
            List.of(dup, smith),
            Set.of(),
            false,
            Map.of(template, bi(1))
        );

        PlanResult<AEKey, IPatternDetails> result = ComputatioPlanner.plan(
            graph, sword, bi(10), PlannerOptions.defaults(false, true, false)
        );
        assertEquals(PlanResult.Status.SOLVED, result.status());

        EcoCraftingPlan plan = Ae2CraftingPlannerBridge.toAe2Plan(result, graph, 1_500_000L);
        assertFalse(plan.simulation());
        assertTrue(plan.hasBorrowedSeeds());
        assertEquals(1L, plan.borrowedSeeds().get(template));
        assertEquals(1L, plan.returnableSeeds().get(template));
        assertEquals(1, plan.cycleTaskCount());
        assertTrue(plan.cycleRoles().containsKey(template));
        assertTrue(plan.cycleRoles().get(template).selfAmplifying());

        List<PlanEntry> entries = EcoCraftConfirmMenu.buildEntries(plan);
        assertFalse(entries.isEmpty());

        // Cyclic template must sort ahead of normal craft and raw stored items.
        PlanEntry first = entries.getFirst();
        assertEquals(template, first.what());
        assertTrue(first.inCycle());
        assertTrue(first.selfAmplifying());
        assertEquals(0L, first.storedAmount(), "Borrowed seed must not double-count into storedAmount");
        assertEquals(1L, first.borrowedAmount());
        assertEquals(1L, first.returnSeedAmount());
        assertEquals(20L, first.craftAmount());
        // Conservation: stored + borrowed == plan.usedItems().get(key)
        for (PlanEntry entry : entries) {
            assertEquals(
                plan.usedItems().get(entry.what()),
                entry.storedAmount() + entry.borrowedAmount(),
                "stored + borrowed must equal total used for " + entry.what()
            );
        }
    }

    @Test
    void simulatedMissingPlanStillAnnotatesCycleAndSortsMissingFirst(
        net.minecraft.server.MinecraftServer server
    ) {
        AEKey template = AEItemKey.of(Items.NETHERITE_UPGRADE_SMITHING_TEMPLATE);
        AEKey diamond = AEItemKey.of(Items.DIAMOND);
        AEKey netherrack = AEItemKey.of(Items.NETHERRACK);

        IPatternDetails dupPattern = dummyPattern(
            AEItemKey.of(Items.PAPER),
            List.of(new GenericStack(template, 2L))
        );
        ProcessSpec<AEKey, IPatternDetails> dup = new ProcessSpec<>(
            dupPattern,
            100L,
            List.of(
                new InputSpec<>(bi(1), List.of(template)),
                new InputSpec<>(bi(7), List.of(diamond)),
                new InputSpec<>(bi(1), List.of(netherrack))
            ),
            Map.of(template, bi(2)),
            false
        );

        PlanGraph<AEKey, IPatternDetails> graph = new PlanGraph<>(
            Map.of(diamond, bi(10), netherrack, bi(10)), // Missing template seed + extra diamonds
            List.of(dup),
            Set.of(),
            false
        );

        PlanResult<AEKey, IPatternDetails> result = ComputatioPlanner.plan(
            graph, template, bi(5), PlannerOptions.defaults(false, true, false)
        );
        assertTrue(result.simulation());
        assertEquals(PlanResult.Status.MISSING_ITEMS, result.status());

        EcoCraftingPlan plan = Ae2CraftingPlannerBridge.toAe2Plan(result, graph, 900_000L);
        assertTrue(plan.simulation());
        assertTrue(plan.cycleRoles().containsKey(template), "Simulated missing plan should keep cycle annotation");

        List<PlanEntry> entries = EcoCraftConfirmMenu.buildEntries(plan);
        assertTrue(entries.getFirst().hasMissing(), "Missing entries must be sorted first");
    }

    @Test
    void missingUpstreamCycleSeedReportsTemplateSeedInsteadOfFinalNetheriteSword(
        net.minecraft.server.MinecraftServer server
    ) {
        // Exact reproduction of user bug: removing the smithing template from storage and
        // requesting 1,000 Netherite Swords must report missing 1 template seed (NOT 1,000 swords),
        // and must NOT falsely report an unrelated zero-stock cycle seed.
        AEKey template = AEItemKey.of(Items.NETHERITE_UPGRADE_SMITHING_TEMPLATE);
        AEKey diamond = AEItemKey.of(Items.DIAMOND);
        AEKey netherrack = AEItemKey.of(Items.NETHERRACK);
        AEKey sword = AEItemKey.of(Items.NETHERITE_SWORD);
        AEKey unrelatedSeed = AEItemKey.of(Items.ECHO_SHARD);

        IPatternDetails dupPattern = dummyPattern(AEItemKey.of(Items.PAPER), List.of(new GenericStack(template, 2L)));
        IPatternDetails swordPattern = dummyPattern(AEItemKey.of(Items.BOOK), List.of(new GenericStack(sword, 1L)));
        IPatternDetails unrelatedDup = dummyPattern(AEItemKey.of(Items.MAP), List.of(new GenericStack(unrelatedSeed, 2L)));

        ProcessSpec<AEKey, IPatternDetails> dup = new ProcessSpec<>(
            dupPattern, 100L,
            List.of(
                new InputSpec<>(bi(1), List.of(template)),
                new InputSpec<>(bi(7), List.of(diamond)),
                new InputSpec<>(bi(1), List.of(netherrack))
            ),
            Map.of(template, bi(2)),
            false
        );
        ProcessSpec<AEKey, IPatternDetails> smith = new ProcessSpec<>(
            swordPattern, 100L,
            List.of(new InputSpec<>(bi(1), List.of(template))),
            Map.of(sword, bi(1)),
            false
        );
        ProcessSpec<AEKey, IPatternDetails> unrelated = new ProcessSpec<>(
            unrelatedDup, 100L,
            List.of(new InputSpec<>(bi(1), List.of(unrelatedSeed)), new InputSpec<>(bi(1), List.of(diamond))),
            Map.of(unrelatedSeed, bi(2)),
            false
        );

        // Case 1: Only template seed is missing; all diamonds & netherrack are abundant.
        PlanGraph<AEKey, IPatternDetails> graphSeedOnly = new PlanGraph<>(
            Map.of(diamond, bi(100_000), netherrack, bi(10_000)),
            List.of(dup, smith, unrelated),
            Set.of(),
            false
        );
        PlanResult<AEKey, IPatternDetails> res1 = ComputatioPlanner.plan(
            graphSeedOnly, sword, bi(1_000), PlannerOptions.defaults(false, true, false)
        );
        assertTrue(res1.simulation());
        assertEquals(PlanResult.Status.MISSING_ITEMS, res1.status());
        assertEquals(bi(1), res1.missingItems().get(template), "Must report exact 1 missing template seed");
        assertFalse(res1.missingItems().containsKey(sword), "Must NOT report final Netherite Sword as missing");
        assertFalse(res1.missingItems().containsKey(unrelatedSeed), "Must NOT report unrelated zero-stock cycle seed");

        EcoCraftingPlan plan1 = Ae2CraftingPlannerBridge.toAe2Plan(res1, graphSeedOnly, 500_000L);
        List<PlanEntry> entries1 = EcoCraftConfirmMenu.buildEntries(plan1);
        PlanEntry first1 = entries1.getFirst();
        assertEquals(template, first1.what());
        assertTrue(first1.hasMissing());
        assertTrue(first1.inCycle());
        assertTrue(first1.isCycleSeed());
        assertEquals(1L, first1.missingAmount());

        // Case 2: Both template seed AND some diamonds are missing -> both must be reported accurately.
        PlanGraph<AEKey, IPatternDetails> graphSeedAndDiamond = new PlanGraph<>(
            Map.of(diamond, bi(2_000), netherrack, bi(10_000)),
            List.of(dup, smith, unrelated),
            Set.of(),
            false
        );
        PlanResult<AEKey, IPatternDetails> res2 = ComputatioPlanner.plan(
            graphSeedAndDiamond, sword, bi(1_000), PlannerOptions.defaults(false, true, false)
        );
        assertTrue(res2.simulation());
        assertEquals(bi(1), res2.missingItems().get(template), "Must still report 1 missing template seed");
        assertTrue(res2.missingItems().getOrDefault(diamond, BigInteger.ZERO).signum() > 0,
            "Must also report missing diamonds alongside missing seed");
        assertFalse(res2.missingItems().containsKey(sword));
        assertFalse(res2.missingItems().containsKey(unrelatedSeed));
    }

    @Test
    void craftConfirmPanelMatchesEcoLssAndLayoutDimensions() throws IOException {
        String lss;
        try (var in = Objects.requireNonNull(
            EcoCraftConfirmTest.class.getResourceAsStream("/assets/neoecoae/lss/eco.lss"),
            "eco.lss missing from classpath"
        )) {
            lss = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        Stylesheet sheet = Stylesheet.parse(lss);

        // Verify exact AE2 Card Grid geometry (overlapping 1px #696d88 borders + 1px outer white frame)
        assertEquals(205, EcoCraftConfirmPanel.TABLE_VIEWPORT_WIDTH);
        assertEquals(116, EcoCraftConfirmPanel.TABLE_VIEWPORT_HEIGHT);
        assertEquals(207, EcoCraftConfirmPanel.TABLE_BOX_WIDTH);
        assertEquals(118, EcoCraftConfirmPanel.TABLE_BOX_HEIGHT);
        assertEquals(238, EcoCraftConfirmPanel.PANEL_WIDTH);
        assertEquals(208, EcoCraftConfirmPanel.PANEL_HEIGHT);

        // Verify reusable EcoCardGrid virtualized scrolling math & pool sizing
        List<String> boundSnapshot = new java.util.ArrayList<>();
        var grid = cn.dancingsnow.neoecoae.ui.kit.EcoCardGrid.<String, UIElement>create(
            EcoCraftConfirmPanel.TABLE_COLS,
            EcoCraftConfirmPanel.TABLE_ROWS,
            EcoCraftConfirmPanel.CARD_WIDTH,
            EcoCraftConfirmPanel.CARD_HEIGHT,
            UIElement::new,
            el -> el,
            (el, item) -> {
                if (item != null) boundSnapshot.add(item);
            }
        );
        assertEquals(205, grid.viewportWidth());
        assertEquals(116, grid.viewportHeight());
        assertEquals(207, grid.frameWidth());
        assertEquals(118, grid.frameHeight());
        assertEquals(222, grid.totalWidth());

        List<String> many = new java.util.ArrayList<>();
        for (int i = 0; i < 30; i++) {
            many.add("item-" + i);
        }
        grid.setItems(many); // 10 rows total, 5 visible -> 5 scrollable rows * 23px = 115px
        assertEquals(115.0F, grid.maxScrollPx(), 0.01F);
        grid.scrollByRowsSmooth(2.0F);
        assertEquals(46.0F, grid.targetScrollPx(), 0.01F);
        grid.setScrollImmediate(69.0F);
        assertEquals(69.0F, grid.currentScrollPx(), 0.01F);

        UIElement root = new UIElement().addClass("panel_bg").addClass("eco-craft-confirm-root");
        root.getLayout().width(EcoCraftConfirmPanel.PANEL_WIDTH).height(EcoCraftConfirmPanel.PANEL_HEIGHT);
        UIElement frame = new UIElement().addClass("eco-card-grid-frame");
        frame.getLayout().width(EcoCraftConfirmPanel.TABLE_BOX_WIDTH).height(EcoCraftConfirmPanel.TABLE_BOX_HEIGHT);
        UIElement cellNormal = new UIElement().addClass("eco-plan-cell-normal");
        UIElement cellMissing = new UIElement().addClass("eco-plan-cell-missing");
        UIElement cellCycle = new UIElement().addClass("eco-plan-cell-cycle");
        UIElement cellBorrowed = new UIElement().addClass("eco-plan-cell-borrowed");
        frame.addChildren(cellNormal, cellMissing, cellCycle, cellBorrowed);
        root.addChild(frame);

        ModularUI mui = ModularUI.of(UI.of(root, sheet));
        mui.init(800, 600);

        assertEquals(EcoCraftConfirmPanel.PANEL_WIDTH, Math.round(root.getSizeWidth()));
        assertEquals(EcoCraftConfirmPanel.PANEL_HEIGHT, Math.round(root.getSizeHeight()));
        assertEquals(EcoCraftConfirmPanel.TABLE_BOX_WIDTH, Math.round(frame.getSizeWidth()));
        assertEquals(EcoCraftConfirmPanel.TABLE_BOX_HEIGHT, Math.round(frame.getSizeHeight()));
    }

    @Test
    void craftConfirmSyncPayloadRoundTripsThroughStreamCodec(net.minecraft.server.MinecraftServer server) {
        AEKey template = AEItemKey.of(Items.NETHERITE_UPGRADE_SMITHING_TEMPLATE);
        AEKey diamond = AEItemKey.of(Items.DIAMOND);
        EcoCraftConfirmSyncPayload original = new EcoCraftConfirmSyncPayload(
            7,
            false,
            true,
            false,
            false,
            248_600L,
            10_000L,
            10_000L,
            1_800_000L,
            2,
            true,
            false,
            true,
            true,
            17_700_000_000L,
            11_000,
            Component.literal("Auto (ECO-L9 Cluster)"),
            Component.empty(),
            List.of(
                new PlanEntry(
                    template, 0L, 1L, 10_000L, 0L, 0L, 1L,
                    (byte) (EcoCraftConfirmSyncPayload.FLAG_IN_CYCLE
                        | EcoCraftConfirmSyncPayload.FLAG_SELF_AMPLIFYING
                        | EcoCraftConfirmSyncPayload.FLAG_CYCLE_SEED),
                    10_000L,
                    0
                ),
                new PlanEntry(diamond, 89_976L, 0L, 0L, 0L, 0L, 0L, (byte) 0, 0L, -1)
            )
        );

        io.netty.buffer.ByteBuf raw = io.netty.buffer.Unpooled.buffer();
        try {
            net.minecraft.network.RegistryFriendlyByteBuf buf = new net.minecraft.network.RegistryFriendlyByteBuf(
                raw,
                server.registryAccess(),
                net.neoforged.neoforge.network.connection.ConnectionType.NEOFORGE
            );
            EcoCraftConfirmSyncPayload.STREAM_CODEC.encode(buf, original);
            EcoCraftConfirmSyncPayload decoded = EcoCraftConfirmSyncPayload.STREAM_CODEC.decode(buf);
            assertEquals(original, decoded);
        } finally {
            raw.release();
        }
    }
}
