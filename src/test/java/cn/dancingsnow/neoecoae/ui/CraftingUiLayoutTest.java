package cn.dancingsnow.neoecoae.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import appeng.api.config.YesNo;
import cn.dancingsnow.neoecoae.block.entity.crafting.EcoCraftingPatternBusBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.workstation.LargeWorkstationInterfaceBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.crafting.EcoCraftingSystemBlockEntity.CoolantMetrics;
import cn.dancingsnow.neoecoae.block.entity.crafting.EcoCraftingSystemBlockEntity.CoreMetrics;
import cn.dancingsnow.neoecoae.block.entity.crafting.EcoCraftingSystemBlockEntity.HostSnapshot;
import cn.dancingsnow.neoecoae.block.entity.crafting.EcoCraftingSystemBlockEntity.ThroughputMetrics;
import cn.dancingsnow.neoecoae.block.entity.crafting.EcoCraftingSystemBlockEntity.WorkerCellInfo;
import cn.dancingsnow.neoecoae.content.crafting.CraftingContent;
import cn.dancingsnow.neoecoae.content.workstation.WorkstationContent;
import cn.dancingsnow.neoecoae.ui.crafting.CraftingFluidHatchPanel;
import cn.dancingsnow.neoecoae.ui.crafting.CraftingHostPanel;
import cn.dancingsnow.neoecoae.ui.crafting.CraftingPatternManagerPanel;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.style.Stylesheet;
import com.mojang.serialization.JsonOps;
import dev.vfyjxf.taffy.style.FlexDirection;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.testframework.junit.EphemeralTestServerProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

@ExtendWith(EphemeralTestServerProvider.class)
final class CraftingUiLayoutTest {

    @Test
    void craftingHost253x214GeometryAndHatchPanelAlignWithLiveEcoLss() throws IOException {
        String lss;
        try (var in = Objects.requireNonNull(
            CraftingUiLayoutTest.class.getResourceAsStream("/assets/neoecoae/lss/eco.lss"),
            "eco.lss missing from classpath"
        )) {
            lss = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        Stylesheet sheet = Stylesheet.parse(lss);

        UIElement root = new UIElement().addClass("panel_bg").addClass("eco-crafting-host-root");
        root.getLayout().flexDirection(FlexDirection.COLUMN)
            .width(CraftingHostPanel.PANEL_WIDTH)
            .height(CraftingHostPanel.PANEL_HEIGHT);

        UIElement header = new UIElement();
        header.getLayout().flexDirection(FlexDirection.ROW).width(CraftingHostPanel.INNER_WIDTH).height(18);
        UIElement rack = new UIElement();
        rack.getLayout().flexDirection(FlexDirection.ROW)
            .width(CraftingHostPanel.INNER_WIDTH)
            .height(CraftingHostPanel.RACK_HEIGHT)
            .marginTop(3);
        UIElement headings = new UIElement();
        headings.getLayout().flexDirection(FlexDirection.ROW).width(CraftingHostPanel.INNER_WIDTH).height(9).marginTop(2);
        UIElement middle = new UIElement();
        middle.getLayout().flexDirection(FlexDirection.ROW)
            .width(CraftingHostPanel.INNER_WIDTH)
            .height(CraftingHostPanel.MIDDLE_HEIGHT)
            .marginTop(1);

        UIElement controls = new UIElement().addClass("eco-crafting-controls-card");
        controls.getLayout().width(44).height(CraftingHostPanel.MIDDLE_HEIGHT);
        UIElement queue = new UIElement().addClass("eco-crafting-stat-card");
        queue.getLayout().width(56).height(CraftingHostPanel.MIDDLE_HEIGHT).marginLeft(3);
        UIElement parallel = new UIElement().addClass("eco-crafting-stat-card");
        parallel.getLayout().width(56).height(CraftingHostPanel.MIDDLE_HEIGHT).marginLeft(3);
        UIElement energy = new UIElement();
        energy.getLayout().width(18).height(CraftingHostPanel.MIDDLE_HEIGHT).marginLeft(4);
        UIElement coolant = new UIElement();
        coolant.getLayout().width(28).height(CraftingHostPanel.MIDDLE_HEIGHT).marginLeft(1);
        UIElement output = new UIElement();
        output.getLayout().width(28).height(CraftingHostPanel.MIDDLE_HEIGHT).marginLeft(1);
        middle.addChild(controls).addChild(queue).addChild(parallel).addChild(energy).addChild(coolant).addChild(output);

        UIElement pipes = new UIElement();
        pipes.getLayout().flexDirection(FlexDirection.ROW).width(CraftingHostPanel.INNER_WIDTH).height(4);

        UIElement bottom = new UIElement();
        bottom.getLayout().flexDirection(FlexDirection.ROW).width(CraftingHostPanel.INNER_WIDTH).height(76);
        UIElement playerInv = new UIElement();
        playerInv.getLayout().width(162).height(76);
        UIElement status = new UIElement().addClass("eco-status-panel");
        status.getLayout().width(76).height(76).marginLeft(4);
        bottom.addChild(playerInv).addChild(status);

        root.addChild(header).addChild(rack).addChild(headings).addChild(middle).addChild(pipes).addChild(bottom);

        ModularUI mui = ModularUI.of(UI.of(root, sheet));
        mui.init(854, 480);

        assertEquals(253.0F, root.getSizeWidth(), 0.01F);
        assertEquals(219.0F, root.getSizeHeight(), 0.01F);
        assertEquals(root.getPositionX() + 6.0F, header.getPositionX(), 0.01F);
        assertEquals(root.getPositionY() + 5.0F, header.getPositionY(), 0.01F);
        // Left 3 middle cards align flush with 162px player inventory
        assertEquals(parallel.getPositionX() + parallel.getSizeWidth(), playerInv.getPositionX() + playerInv.getSizeWidth(), 0.01F);
        // Right 3 vertical gauges align flush with 76px status card
        assertEquals(energy.getPositionX(), status.getPositionX(), 0.01F);
        assertEquals(output.getPositionX() + output.getSizeWidth(), middle.getPositionX() + 242.0F, 0.01F);
        assertEquals(status.getPositionX() + status.getSizeWidth(), bottom.getPositionX() + 242.0F, 0.01F);
        assertEquals(root.getPositionY() + 210.0F, bottom.getPositionY() + bottom.getSizeHeight(), 0.01F);

        // Input hatch 178px root width check
        UIElement hatchRoot = new UIElement().addClass("panel_bg").addClass("eco-panel-root");
        hatchRoot.getLayout().flexDirection(FlexDirection.COLUMN).width(CraftingFluidHatchPanel.PANEL_WIDTH);
        UIElement hatchWork = new UIElement();
        hatchWork.getLayout().flexDirection(FlexDirection.ROW).width(162).height(58);
        UIElement hatchInv = new UIElement();
        hatchInv.getLayout().width(162).height(76);
        hatchRoot.addChild(hatchWork).addChild(hatchInv);
        ModularUI hatchMui = ModularUI.of(UI.of(hatchRoot, sheet));
        hatchMui.init(854, 480);
        assertEquals(178.0F, hatchRoot.getSizeWidth(), 0.01F);
        assertTrue(hatchRoot.getSizeHeight() > 140.0F);

        // Pattern manager 193px root width check (162px 9x6 smooth slot frame + 3px gap + 12px wide AE2 scrollbar = 177px + 16px pad)
        UIElement pmRoot = new UIElement().addClass("panel_bg").addClass("eco-panel-root");
        pmRoot.getLayout().flexDirection(FlexDirection.COLUMN).width(CraftingPatternManagerPanel.PANEL_WIDTH);
        UIElement pmContent = new UIElement();
        pmContent.getLayout().width(162).height(144);
        cn.dancingsnow.neoecoae.ui.kit.EcoScrollContainer.Smooth pmScroll =
            cn.dancingsnow.neoecoae.ui.kit.EcoScrollContainer.ae2SmoothSlots(pmContent, 162, 108, 18, 18);
        UIElement pmInv = new UIElement();
        pmInv.getLayout().width(162).height(76).marginTop(4);
        pmRoot.addChild(pmScroll.root()).addChild(pmInv);
        ModularUI pmMui = ModularUI.of(UI.of(pmRoot, sheet));
        pmMui.init(854, 480);
        assertEquals(193.0F, pmRoot.getSizeWidth(), 0.01F);
        assertEquals(
            pmScroll.root().getPositionX() + 177.0F,
            pmScroll.scrollTrack().getPositionX() + pmScroll.scrollTrack().getSizeWidth(),
            0.01F
        );

        // Pattern bus direct 9x7 (63-slot) 178px panel check (no search bar, no scrollbar)
        UIElement busRoot = new UIElement().addClass("panel_bg").addClass("eco-panel-root");
        busRoot.getLayout().flexDirection(FlexDirection.COLUMN).width(CraftingPatternManagerPanel.BUS_PANEL_WIDTH);
        UIElement busGrid = new UIElement().addClass("panel_border");
        busGrid.getLayout().width(162).height(CraftingPatternManagerPanel.BUS_GRID_ROWS * 18);
        UIElement busInv = new UIElement();
        busInv.getLayout().width(162).height(76).marginTop(4);
        busRoot.addChild(busGrid).addChild(busInv);
        ModularUI busMui = ModularUI.of(UI.of(busRoot, sheet));
        busMui.init(854, 480);
        assertEquals(178.0F, busRoot.getSizeWidth(), 0.01F);
        assertEquals(126.0F, busGrid.getSizeHeight(), 0.01F);
    }

    @Test
    void craftingHostSnapshotCodecRoundTripsCleanly(MinecraftServer server) {
        var ops = server.registryAccess().createSerializationContext(JsonOps.INSTANCE);
        HostSnapshot snapshot = new HostSnapshot(
            new CoreMetrics(true, true, true, true, false, true, 2, 10, 1, 1, 3, 11),
            new ThroughputMetrics(256L, 51_200L, 6144L, 1024L, 5120L, 4, 2, 4, 512_000L, 8_500_000.0D, 10_000_000.0D),
            new CoolantMetrics(500_000, 1_000_000, 9, new FluidStack(Fluids.WATER, 1), new FluidStack(Fluids.LAVA, 250), 32_000),
            List.of(new WorkerCellInfo(3, 2, new ItemStack(Items.DIAMOND), 64L))
        );
        var encoded = HostSnapshot.CODEC.encodeStart(ops, snapshot).getOrThrow();
        HostSnapshot decoded = HostSnapshot.CODEC.parse(ops, encoded).getOrThrow();
        assertEquals(snapshot.core(), decoded.core());
        assertEquals(snapshot.throughput(), decoded.throughput());
        assertEquals(snapshot.coolant().amount(), decoded.coolant().amount());
        assertEquals(snapshot.coolant().maxOverclock(), decoded.coolant().maxOverclock());
        assertEquals(1, decoded.cells().size());
        assertEquals(64L, decoded.cells().getFirst().outputAmount());
        assertTrue(ItemStack.isSameItemSameComponents(snapshot.cells().getFirst().outputItem(), decoded.cells().getFirst().outputItem()));
    }

    @Test
    void patternBusPriorityAndTerminalVisibilityRoundTrip(MinecraftServer server) {
        EcoCraftingPatternBusBlockEntity bus = new EcoCraftingPatternBusBlockEntity(
            CraftingContent.CRAFTING_PATTERN_BUS_BE.get(),
            new BlockPos(0, 64, 0),
            CraftingContent.CRAFTING_PATTERN_BUS.getDefaultState()
        );
        bus.setLevel(server.overworld());

        assertEquals(0, bus.getPriority());
        assertEquals(0, bus.getPatternPriority());
        assertEquals(YesNo.YES, bus.getShowInAccessTerminal());
        assertTrue(bus.isVisibleInTerminal());

        bus.changePriority(100);
        bus.changePriority(-10);
        assertEquals(90, bus.getPriority());
        assertEquals(90, bus.getPatternPriority());

        bus.togglePatternAccessTerminal();
        assertEquals(YesNo.NO, bus.getShowInAccessTerminal());
        assertFalse(bus.isVisibleInTerminal());

        TagValueOutput out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, server.registryAccess());
        bus.saveWithFullMetadata(out);
        CompoundTag saved = out.buildResult();

        EcoCraftingPatternBusBlockEntity restored = new EcoCraftingPatternBusBlockEntity(
            CraftingContent.CRAFTING_PATTERN_BUS_BE.get(),
            new BlockPos(0, 64, 0),
            CraftingContent.CRAFTING_PATTERN_BUS.getDefaultState()
        );
        restored.setLevel(server.overworld());
        restored.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, server.registryAccess(), saved));

        assertEquals(90, restored.getPriority());
        assertEquals(90, restored.getPatternPriority());
        assertEquals(YesNo.NO, restored.getShowInAccessTerminal());
        assertFalse(restored.isVisibleInTerminal());
    }

    @Test
    void patternContainersExposeDeterministicUniqueSortOrder() {
        BlockPos posA = new BlockPos(40, 56, -12);
        BlockPos posB = new BlockPos(40, 56, -11);

        EcoCraftingPatternBusBlockEntity busA = new EcoCraftingPatternBusBlockEntity(
            CraftingContent.CRAFTING_PATTERN_BUS_BE.get(),
            posA,
            CraftingContent.CRAFTING_PATTERN_BUS.getDefaultState()
        );
        EcoCraftingPatternBusBlockEntity busB = new EcoCraftingPatternBusBlockEntity(
            CraftingContent.CRAFTING_PATTERN_BUS_BE.get(),
            posB,
            CraftingContent.CRAFTING_PATTERN_BUS.getDefaultState()
        );
        assertEquals(posA.asLong(), busA.getTerminalSortOrder());
        assertEquals(posB.asLong(), busB.getTerminalSortOrder());
        assertNotEquals(busA.getTerminalSortOrder(), busB.getTerminalSortOrder());

        LargeWorkstationInterfaceBlockEntity wsA = new LargeWorkstationInterfaceBlockEntity(
            WorkstationContent.LARGE_INTEGRATED_WORKING_STATION_INTERFACE_BE.get(),
            posA,
            WorkstationContent.LARGE_INTEGRATED_WORKING_STATION_INTERFACE.getDefaultState()
        );
        LargeWorkstationInterfaceBlockEntity wsB = new LargeWorkstationInterfaceBlockEntity(
            WorkstationContent.LARGE_INTEGRATED_WORKING_STATION_INTERFACE_BE.get(),
            posB,
            WorkstationContent.LARGE_INTEGRATED_WORKING_STATION_INTERFACE.getDefaultState()
        );
        assertEquals(posA.asLong(), wsA.getTerminalSortOrder());
        assertEquals(posB.asLong(), wsB.getTerminalSortOrder());
        assertNotEquals(wsA.getTerminalSortOrder(), wsB.getTerminalSortOrder());
    }
}
