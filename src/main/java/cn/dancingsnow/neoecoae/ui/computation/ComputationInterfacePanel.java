package cn.dancingsnow.neoecoae.ui.computation;

import cn.dancingsnow.neoecoae.block.entity.computation.EcoComputationInterfaceBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.computation.EcoComputationSystemBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.computation.EcoComputationSystemBlockEntity.HostSnapshot;
import cn.dancingsnow.neoecoae.ui.kit.EcoLayout;
import cn.dancingsnow.neoecoae.ui.kit.EcoModularUI;
import cn.dancingsnow.neoecoae.ui.kit.EcoPlayerInventory;
import cn.dancingsnow.neoecoae.util.EcoHostFormat;
import com.lowdragmc.lowdraglib2.gui.sync.bindings.SyncStrategy;
import com.lowdragmc.lowdraglib2.gui.sync.bindings.impl.DataBindingBuilder;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.BindableValue;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.inventory.InventorySlots;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;

/**
 * Clean 178px modular status panel for {@link EcoComputationInterfaceBlockEntity}.
 */
public final class ComputationInterfacePanel {
    public static final int PANEL_WIDTH = 178;

    private ComputationInterfacePanel() {
    }

    public static ModularUI create(EcoComputationInterfaceBlockEntity iface, Player player) {
        return EcoModularUI.create(buildRoot(iface, player), player);
    }

    static UIElement buildRoot(EcoComputationInterfaceBlockEntity iface, Player player) {
        HostSnapshot initial = snapshotFor(iface);
        AtomicReference<HostSnapshot> snapshotRef = new AtomicReference<>(initial);

        UIElement root = EcoLayout.column()
            .addClass("panel_bg")
            .addClass("eco-panel-root")
            .layout(l -> l.width(PANEL_WIDTH));
        root.setOverflowVisible(true);

        TextElement title = new TextElement();
        title.setText("gui.neoecoae.computation.interface.title", true);
        title.addClass("eco-title");
        title.layout(l -> l.width(162).height(10));
        root.addChild(title);

        TextElement line1 = new TextElement();
        line1.addClass("eco-label-sm");
        line1.layout(l -> l.width(154).height(9));

        TextElement line2 = new TextElement();
        line2.addClass("eco-label-sm");
        line2.layout(l -> l.width(154).height(9));

        TextElement line3 = new TextElement();
        line3.addClass("eco-label-sm");
        line3.layout(l -> l.width(154).height(9));

        TextElement line4 = new TextElement();
        line4.addClass("eco-label-xs");
        line4.layout(l -> l.width(154).height(9));

        UIElement summaryCard = EcoLayout.column(line1, line2, line3, line4)
            .addClass("eco-crafting-stat-card")
            .layout(l -> l.width(162).height(46).gapRow(2));
        root.addChild(summaryCard);

        InventorySlots playerInv = EcoPlayerInventory.createPlayerInventory(player.getInventory(), null);
        playerInv.hotbar.layout(l -> l.marginTop(4));
        root.addChild(playerInv);

        Runnable apply = () -> {
            HostSnapshot s = snapshotRef.get();
            var core = s.core();
            var cap = s.capacity();
            line1.setText(Component.translatable(
                core.formed()
                    ? (core.online() ? "gui.neoecoae.storage_interface.connected" : "gui.neoecoae.storage_interface.disconnected")
                    : "gui.neoecoae.crafting.ui.unformed_short"
            ));
            String totMem = core.endgameActive() ? "∞" : EcoHostFormat.compactAmount(cap.totalBytes());
            line2.setText(Component.translatable(
                "gui.neoecoae.computation.ui.storage"
            ).append(": " + EcoHostFormat.compactAmount(cap.usedBytes()) + " / " + totMem));
            String maxThr = core.endgameActive() ? "∞" : EcoHostFormat.compactAmount(cap.maxThreads());
            line3.setText(Component.translatable(
                "gui.neoecoae.computation.ui.threads"
            ).append(": " + cap.activeThreads() + " / " + maxThr));
            String cop = core.endgameActive() ? "∞" : EcoHostFormat.compactAmount(cap.coProcessors());
            line4.setText(Component.translatable(
                "gui.neoecoae.computation.ui.parallel"
            ).append(": " + cop + " • Net #" + core.networkFrequency()));
        };

        BindableValue<HostSnapshot> bind = new BindableValue<>(initial);
        bind.setDisplay(false);
        bind.bind(DataBindingBuilder.create(() -> snapshotFor(iface), v -> {})
            .syncType(HostSnapshot.class)
            .s2cStrategy(SyncStrategy.CHANGED_PERIODIC)
            .build());
        bind.registerValueListener(next -> {
            if (next != null) {
                snapshotRef.set(next);
                apply.run();
            }
        });
        root.addChild(bind);

        apply.run();
        return root;
    }

    private static HostSnapshot snapshotFor(EcoComputationInterfaceBlockEntity iface) {
        EcoComputationSystemBlockEntity host = iface.findController();
        return host == null ? HostSnapshot.EMPTY : host.snapshotHost();
    }
}
