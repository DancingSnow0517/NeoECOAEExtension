package cn.dancingsnow.neoecoae.gui.computation;

import appeng.api.networking.IGrid;
import appeng.api.networking.crafting.ICraftingCPU;
import appeng.api.networking.security.IActionHost;
import appeng.api.storage.ISubMenuHost;
import appeng.api.storage.ITerminalHost;
import appeng.menu.ISubMenu;
import appeng.menu.AEBaseMenu;
import appeng.menu.locator.MenuHostLocator;
import cn.dancingsnow.neoecoae.blocks.entity.computation.ECOComputationSystemBlockEntity;
import cn.dancingsnow.neoecoae.grid.crafting.execution.cpu.ECOCraftingCPU;
import cn.dancingsnow.neoecoae.integration.ae2lt.ECOAe2LtCpuStatus;
import cn.dancingsnow.neoecoae.integration.common.ECONativeCpuStatus;
import cn.dancingsnow.neoecoae.gui.common.ECOModularUI;
import cn.dancingsnow.neoecoae.integration.ae2.ECOGridMachineFinder;
import com.lowdragmc.lowdraglib2.gui.factory.LDMenuTypes;
import com.lowdragmc.lowdraglib2.gui.factory.PlayerUIMenuType;
import com.lowdragmc.lowdraglib2.gui.holder.ModularUIContainerMenu;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import org.jetbrains.annotations.Nullable;

/**
 * Replaces AE2's crafting status menu with the ECO status page while the terminal's network has a working
 * ECO computation host. Without one, AE2's own menu opens unchanged.
 */
public final class ECOCraftingStatusUI {
    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath("neoecoae", "crafting_status");
    private static final int VALIDATION_INTERVAL = 10;

    private ECOCraftingStatusUI() {}

    public static void register() {
        PlayerUIMenuType.register(ID, ECOCraftingStatusUI::holder);
    }

    /** Returns true when {@code menu} is an open ECO crafting status screen container. */
    public static boolean isCraftingStatusMenu(@Nullable AbstractContainerMenu menu) {
        return menu instanceof ModularUIContainerMenu modular && modular.uiHolder instanceof Holder;
    }

    /** Opens the ECO page for a terminal's crafting status request; false lets AE2 open its own menu. */
    public static boolean tryOpen(ServerPlayer player, MenuHostLocator locator) {
        ITerminalHost host = locator.locate(player, ITerminalHost.class);
        if (host == null) return false;
        IGrid grid = grid(host);
        if (grid == null || !hasFunctionalHost(grid)) return false;
        Holder holder = new Holder(new Context(host, locator));
        return player.openMenu(new MenuProvider() {
            @Override
            public Component getDisplayName() {
                return Component.translatable(ID.toLanguageKey());
            }

            @Override
            public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player menuPlayer) {
                return new ModularUIContainerMenu(LDMenuTypes.PLAYER_UI.get(), containerId, playerInventory, holder);
            }

            @Override
            public void writeClientSideData(AbstractContainerMenu menu, RegistryFriendlyByteBuf buffer) {
                buffer.writeResourceLocation(ID);
            }

            @Override
            public boolean shouldTriggerClientSideContainerClosingOnOpen() {
                // Keep AE2's screen transition seamless so the cursor does not re-center.
                return !(player.containerMenu instanceof AEBaseMenu);
            }
        }).isPresent();
    }

    /** A formed, online computation host whose cluster is active can serve crafting jobs. */
    public static boolean hasFunctionalHost(IGrid grid) {
        return !functionalHosts(grid).isEmpty();
    }

    private static List<ECOComputationSystemBlockEntity> functionalHosts(IGrid grid) {
        List<ECOComputationSystemBlockEntity> hosts = new ArrayList<>();
        for (var host : ECOGridMachineFinder.getMachines(grid, ECOComputationSystemBlockEntity.class)) {
            var cluster = host.getCluster();
            if (host.isFormed() && host.getMainNode().isOnline() && cluster != null && cluster.isActive()) hosts.add(host);
        }
        return hosts;
    }

    /** Same toggle as AE2's suspend button; CPUs without a suspend state are left untouched. */
    private static void toggleSuspended(ICraftingCPU cpu) {
        if (cpu instanceof ECOCraftingCPU eco) {
            eco.getLogic().setJobSuspended(!eco.getLogic().isJobSuspended());
            return;
        }
        var logic = ECONativeCpuStatus.of(cpu);
        if (logic != null) {
            logic.setJobSuspended(!logic.isJobSuspended());
        } else {
            ECOAe2LtCpuStatus.toggleSuspended(cpu);
        }
    }

    @Nullable
    private static IGrid grid(ITerminalHost host) {
        if (!(host instanceof IActionHost actionHost)) return null;
        var node = actionHost.getActionableNode();
        return node == null ? null : node.getGrid();
    }

    @Nullable
    private static PlayerUIMenuType.PlayerUIHolder holder(Player player) {
        if (player.level().isClientSide()) {
            // The client mirrors the widget tree; all data and actions stay on the server.
            return new Holder(null);
        }
        return null;
    }

    private record Holder(@Nullable Context context) implements PlayerUIMenuType.PlayerUIHolder {
        @Override
        public ModularUI createUI(Player player) {
            var source = new ComputationCpuStatusPanel.Source(player,
                () -> player.level().getGameTime(),
                () -> context != null && context.valid(player),
                () -> context == null ? List.of() : context.cpus(),
                () -> context == null ? null : grid(context.host),
                ECOCraftingStatusUI::toggleSuspended,
                ICraftingCPU::cancelJob,
                () -> { if (context != null) context.back(player); });
            var panel = new ComputationCpuStatusPanel(source, new CpuSelectionState.Identities<>());
            return ECOModularUI.create(panel, player);
        }

        @Override
        public boolean isStillValid(Player player) {
            return context == null || context.valid(player);
        }
    }

    private static final class Context {
        private final MenuHostLocator locator;
        private ITerminalHost host;
        private long checkedTick = Long.MIN_VALUE;
        private boolean valid = true;

        private Context(ITerminalHost host, MenuHostLocator locator) {
            this.host = host;
            this.locator = locator;
        }

        /** Same lifetime rule as AE2's terminal sub-menus, plus the ECO host requirement for this page. */
        private boolean valid(Player player) {
            long tick = player.level().getGameTime();
            if (tick >= checkedTick && tick - checkedTick < VALIDATION_INTERVAL) return valid;
            checkedTick = tick;
            ITerminalHost located = player.isAlive() ? locator.locate(player, ITerminalHost.class) : null;
            if (located != null) host = located;
            IGrid grid = located == null ? null : grid(located);
            valid = grid != null && located.getLinkStatus().connected() && hasFunctionalHost(grid);
            return valid;
        }

        /** AE2's own CPU list for the network: native clusters, ECO threads and other addon CPUs alike. */
        private List<ICraftingCPU> cpus() {
            IGrid grid = grid(host);
            return grid == null ? List.of() : List.copyOf(grid.getCraftingService().getCpus());
        }

        /** Returns to the terminal like AE2's back tab; deferred so the current menu is not closed mid-event. */
        private void back(Player player) {
            if (!(player instanceof ServerPlayer serverPlayer) || serverPlayer.getServer() == null) return;
            ISubMenuHost target = host;
            ISubMenu subMenu = new ISubMenu() {
                @Override public MenuHostLocator getLocator() { return locator; }
                @Override public ISubMenuHost getHost() { return target; }
            };
            var server = serverPlayer.getServer();
            server.tell(new TickTask(server.getTickCount(), () -> {
                if (!serverPlayer.isRemoved()) target.returnToMainMenu(serverPlayer, subMenu);
            }));
        }
    }
}
