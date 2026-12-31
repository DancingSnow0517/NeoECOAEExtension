package cn.dancingsnow.neoecoae.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import appeng.api.config.CpuSelectionMode;
import cn.dancingsnow.neoecoae.block.entity.computation.EcoComputationSystemBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.computation.EcoComputationSystemBlockEntity.ActiveJobInfo;
import cn.dancingsnow.neoecoae.block.entity.computation.EcoComputationSystemBlockEntity.CapacityMetrics;
import cn.dancingsnow.neoecoae.block.entity.computation.EcoComputationSystemBlockEntity.ColumnInfo;
import cn.dancingsnow.neoecoae.block.entity.computation.EcoComputationSystemBlockEntity.CoreMetrics;
import cn.dancingsnow.neoecoae.block.entity.computation.EcoComputationSystemBlockEntity.HostSnapshot;
import cn.dancingsnow.neoecoae.content.NETiers;
import cn.dancingsnow.neoecoae.content.computation.ComputationContent;
import cn.dancingsnow.neoecoae.ui.computation.ComputationHostPanel;
import cn.dancingsnow.neoecoae.ui.computation.ComputationInterfacePanel;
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
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.testframework.junit.EphemeralTestServerProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

@ExtendWith(EphemeralTestServerProvider.class)
final class ComputationUiLayoutTest {

    @Test
    void computationHost253x231AndInterface178AlignWithLiveEcoLss() throws IOException {
        String lss;
        try (var in = Objects.requireNonNull(
            ComputationUiLayoutTest.class.getResourceAsStream("/assets/neoecoae/lss/eco.lss"),
            "eco.lss missing from classpath"
        )) {
            lss = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        Stylesheet sheet = Stylesheet.parse(lss);

        // Host dashboard 253 x 231 geometry matching original 1.21.1 proportions
        UIElement root = new UIElement().addClass("panel_bg").addClass("eco-crafting-host-root");
        root.getLayout().flexDirection(FlexDirection.COLUMN)
            .width(ComputationHostPanel.PANEL_WIDTH)
            .height(ComputationHostPanel.PANEL_HEIGHT);

        UIElement header = new UIElement();
        header.getLayout().flexDirection(FlexDirection.ROW)
            .width(ComputationHostPanel.INNER_WIDTH)
            .height(18);

        UIElement rackRow = new UIElement();
        rackRow.getLayout().flexDirection(FlexDirection.ROW)
            .width(ComputationHostPanel.INNER_WIDTH)
            .height(ComputationHostPanel.RACK_HEIGHT)
            .marginTop(3);
        UIElement hostOuter = new UIElement().addClass("eco-computation-well-outer");
        hostOuter.getLayout().width(22).height(40);
        UIElement conduits = new UIElement().addClass("eco-computation-conduits");
        conduits.getLayout().width(18).height(38);
        UIElement driveOuter = new UIElement().addClass("eco-computation-well-outer");
        driveOuter.getLayout().width(202).height(ComputationHostPanel.RACK_HEIGHT);
        rackRow.addChild(hostOuter).addChild(conduits).addChild(driveOuter);

        UIElement headings = new UIElement();
        headings.getLayout().flexDirection(FlexDirection.ROW)
            .width(ComputationHostPanel.INNER_WIDTH)
            .height(9)
            .marginTop(3);

        UIElement middle = new UIElement();
        middle.getLayout().flexDirection(FlexDirection.ROW)
            .width(ComputationHostPanel.INNER_WIDTH)
            .height(ComputationHostPanel.MIDDLE_HEIGHT)
            .marginTop(1);
        UIElement controls = new UIElement().addClass("eco-computation-controls-bg");
        controls.getLayout().width(ComputationHostPanel.CONTROLS_WIDTH).height(ComputationHostPanel.MIDDLE_HEIGHT);
        UIElement cpuCard = new UIElement().addClass("eco-computation-stat-card");
        cpuCard.getLayout().width(ComputationHostPanel.STAT_CARD_WIDTH).height(ComputationHostPanel.MIDDLE_HEIGHT).marginLeft(4);
        UIElement thrCard = new UIElement().addClass("eco-computation-stat-card");
        thrCard.getLayout().width(ComputationHostPanel.STAT_CARD_WIDTH).height(ComputationHostPanel.MIDDLE_HEIGHT).marginLeft(3);
        UIElement parCard = new UIElement().addClass("eco-computation-stat-card");
        parCard.getLayout().width(ComputationHostPanel.STAT_CARD_WIDTH).height(ComputationHostPanel.MIDDLE_HEIGHT).marginLeft(3);
        middle.addChild(controls).addChild(cpuCard).addChild(thrCard).addChild(parCard);

        UIElement bottom = new UIElement();
        bottom.getLayout().flexDirection(FlexDirection.ROW)
            .width(ComputationHostPanel.INNER_WIDTH)
            .height(76)
            .marginTop(5);
        UIElement playerInv = new UIElement();
        playerInv.getLayout().width(162).height(76);
        UIElement status = new UIElement().addClass("eco-status-panel");
        status.getLayout().width(76).height(76).marginLeft(4);
        bottom.addChild(playerInv).addChild(status);

        root.addChild(header).addChild(rackRow).addChild(headings).addChild(middle).addChild(bottom);

        ModularUI mui = ModularUI.of(UI.of(root, sheet));
        mui.init(854, 480);

        assertEquals(253.0F, root.getSizeWidth(), 0.01F);
        assertEquals(231.0F, root.getSizeHeight(), 0.01F);
        assertEquals(rackRow.getPositionX() + 242.0F, driveOuter.getPositionX() + driveOuter.getSizeWidth(), 0.01F);
        // 70 + 4 + 54 + 3 + 54 + 3 + 54 = 242px exact flush fit
        assertEquals(middle.getPositionX() + 242.0F, parCard.getPositionX() + parCard.getSizeWidth(), 0.01F);
        assertEquals(bottom.getPositionX() + 242.0F, status.getPositionX() + status.getSizeWidth(), 0.01F);
        assertEquals(root.getPositionY() + 221.0F, bottom.getPositionY() + bottom.getSizeHeight(), 0.01F);

        // Interface 178px panel geometry
        UIElement ifaceRoot = new UIElement().addClass("panel_bg").addClass("eco-panel-root");
        ifaceRoot.getLayout().flexDirection(FlexDirection.COLUMN).width(ComputationInterfacePanel.PANEL_WIDTH);
        UIElement summary = new UIElement().addClass("eco-crafting-stat-card");
        summary.getLayout().width(162).height(46);
        UIElement ifaceInv = new UIElement();
        ifaceInv.getLayout().width(162).height(76).marginTop(4);
        ifaceRoot.addChild(summary).addChild(ifaceInv);
        ModularUI ifaceMui = ModularUI.of(UI.of(ifaceRoot, sheet));
        ifaceMui.init(854, 480);
        assertEquals(178.0F, ifaceRoot.getSizeWidth(), 0.01F);
        assertTrue(ifaceRoot.getSizeHeight() > 130.0F);
    }

    @Test
    void computationHostSnapshotCodecRoundTripsCleanly(MinecraftServer server) {
        var ops = server.registryAccess().createSerializationContext(JsonOps.INSTANCE);
        HostSnapshot snapshot = new HostSnapshot(
            new CoreMetrics(true, false, true, false, false, true, true, 3, 8, 0, 2, 1, 11),
            new CapacityMetrics(134_217_728L, 4_194_304L, 130_023_424L, 2, 64, 512, 384),
            List.of("host_count"),
            List.of(new ActiveJobInfo(0, new ItemStack(Items.NETHERITE_INGOT), 128L, 256L, 64L, 65_536L, false, false)),
            List.of(new ColumnInfo(3, 3, 2))
        );
        var encoded = HostSnapshot.CODEC.encodeStart(ops, snapshot).getOrThrow();
        HostSnapshot decoded = HostSnapshot.CODEC.parse(ops, encoded).getOrThrow();
        assertEquals(snapshot.core(), decoded.core());
        assertEquals(snapshot.capacity(), decoded.capacity());
        assertEquals(snapshot.endgameBlockers(), decoded.endgameBlockers());
        assertEquals(snapshot.columns(), decoded.columns());
        assertEquals(1, decoded.jobs().size());
        assertEquals(128L, decoded.jobs().getFirst().outputAmount());
        assertEquals(65_536L, decoded.jobs().getFirst().reservedBytes());
        assertTrue(ItemStack.isSameItemSameComponents(
            snapshot.jobs().getFirst().outputItem(),
            decoded.jobs().getFirst().outputItem()
        ));
    }

    @Test
    void unformedHostSnapshotReflectsLiveSettings(MinecraftServer server) {
        EcoComputationSystemBlockEntity host = new EcoComputationSystemBlockEntity(
            ComputationContent.COMPUTATION_SYSTEM_L4_BE.get(),
            new BlockPos(0, 64, 0),
            ComputationContent.COMPUTATION_SYSTEM_L4.getDefaultState(),
            NETiers.L4
        );
        host.setLevel(server.overworld());

        assertFalse(host.isMultiblockFormed());
        assertEquals(CpuSelectionMode.ANY.ordinal(), host.snapshotHost().core().selectionModeOrdinal());

        host.cycleCpuSelectionMode();
        host.setNetworkFrequency(3);
        host.toggleSubstitutions();
        host.toggleCyclePlanning();
        host.toggleFastPlanner();

        CoreMetrics core = host.snapshotHost().core();
        assertFalse(core.formed());
        assertEquals(CpuSelectionMode.PLAYER_ONLY.ordinal(), core.selectionModeOrdinal());
        assertEquals(3, core.networkFrequency());
        assertTrue(core.allowSubstitutions());
        assertFalse(core.cyclePlanning());
        assertFalse(core.fastPlanner());

        host.cycleCpuSelectionMode();
        assertEquals(CpuSelectionMode.MACHINE_ONLY.ordinal(), host.snapshotHost().core().selectionModeOrdinal());
    }
}
