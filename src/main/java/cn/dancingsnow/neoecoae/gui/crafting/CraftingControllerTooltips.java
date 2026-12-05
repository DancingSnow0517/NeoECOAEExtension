package cn.dancingsnow.neoecoae.gui.crafting;

import cn.dancingsnow.neoecoae.platform.JdkCompat;

import cn.dancingsnow.neoecoae.grid.crafting.display.format.DisplayNumbers;
import appeng.core.localization.Tooltips;
import cn.dancingsnow.neoecoae.gui.common.HostText;
import java.math.BigInteger;
import java.util.List;
import cn.dancingsnow.neoecoae.platform.ui.runtime.gui.ui.utils.ModularUITooltipComponent;
import net.minecraft.network.chat.Component;

/** Tooltip text and shared display calculations over the synchronized view. */
final class CraftingControllerTooltips {
    private final CraftingControllerViewState view;

    CraftingControllerTooltips(CraftingControllerViewState view) {
        this.view = view;
    }
    String percent(int permille) {
        return (Math.round(JdkCompat.clamp(permille, 0, CraftingControllerPanelState.FULL) / 10.0f)) + "%";
    }

    String formatCapacity(long value) {
        return value == Long.MAX_VALUE ? "∞" : DisplayNumbers.compact(Math.max(0L, value));
    }

    long parallelLimit() {
        return view.batchCapacity;
    }

    String overflowPercent() {
        return (view.ftParallelCapacity <= 0L ? 0L
            : JdkCompat.clamp(Math.round(view.overflowCapacity * 100.0D / view.ftParallelCapacity), 0L, 100L)) + "%";
    }

    ModularUITooltipComponent queueTooltip() {
        BigInteger count = view.queuedCraftCount;
        boolean idle = count.signum() == 0;
        int permille = JdkCompat.clamp(view.state.queuePermille(), 0, CraftingControllerPanelState.FULL);
        boolean unbounded = view.batchCapacity == Long.MAX_VALUE;
        boolean full = !unbounded && view.batchCapacity > 0L
            && count.compareTo(BigInteger.valueOf(view.batchCapacity)) >= 0;
        String state = full ? "full" : idle ? "idle" : "active";
        int stateColor = full ? CraftingTooltipCard.WARN : idle ? CraftingTooltipCard.MUTED : CraftingTooltipCard.CYAN;
        return CraftingTooltipCard.builder(CraftingTooltipCard.Icon.STACK,
                Component.translatable("gui.neoecoae.crafting.ui.queue_heading"))
            .headerRight(CraftingTooltipCard.upper(Component.translatable("gui.neoecoae.crafting.ui.queue_card." + state)),
                stateColor)
            .value(DisplayNumbers.grouped(count),
                unbounded ? "∞" : CraftingTooltipCard.group(Math.max(0L, view.batchCapacity)))
            .segment(permille / (double) CraftingControllerPanelState.FULL, CraftingTooltipCard.CYAN, false)
            .row(Component.translatable("gui.neoecoae.crafting.ui.queue_card.used").withStyle(style -> style.withColor(CraftingTooltipCard.MUTED)),
                Component.literal(percent(permille)), full ? CraftingTooltipCard.WARN : CraftingTooltipCard.PRIMARY)
            .build();
    }

    ModularUITooltipComponent parallelTooltip() {
        var card = CraftingTooltipCard.builder(CraftingTooltipCard.Icon.CHIP,
            Component.translatable("gui.neoecoae.crafting.ui.parallel_heading"));
        Component runtime = CraftingTooltipCard.label("gui.neoecoae.crafting.ui.parallel_card.runtime",
            DisplayNumbers.compact(view.executionTicks) + " t", CraftingTooltipCard.PRIMARY);
        if (view.virtualMode) {
            return card.value("∞", null)
                .status(Component.translatable("gui.neoecoae.crafting.ui.virtual_crafting"), CraftingTooltipCard.ACCENT)
                .segment(1.0D, CraftingTooltipCard.ACCENT, false)
                .row(runtime, Component.empty(), CraftingTooltipCard.PRIMARY)
                .build();
        }
        long total = Math.max(0L, view.ftParallelCapacity);
        long limit = Math.max(0L, parallelLimit());
        long overflow = Math.max(0L, view.overflowCapacity);
        boolean over = overflow > 0L;
        if (limit > 0L) {
            String multiple = total % limit == 0L ? CraftingTooltipCard.group(total / limit)
                : DisplayNumbers.decimal((double) total / limit, 1);
            card.headerRight(Component.translatable("gui.neoecoae.crafting.ui.parallel_card.multiple", multiple),
                CraftingTooltipCard.WARN);
        }
        card.value(CraftingTooltipCard.group(total), CraftingTooltipCard.group(limit))
            .status(Component.translatable(over ? "gui.neoecoae.crafting.ui.parallel_card.overflow"
                : "gui.neoecoae.crafting.ui.parallel_card.within"), over ? CraftingTooltipCard.WARN : CraftingTooltipCard.OK);
        if (over && total > 0L) {
            card.segment((total - overflow) / (double) total, CraftingTooltipCard.ACCENT, true)
                .segment(1.0D, CraftingTooltipCard.WARN, false);
        } else {
            card.segment(limit <= 0L ? (total > 0L ? 1.0D : 0.0D) : total / (double) limit,
                CraftingTooltipCard.ACCENT, false);
        }
        String ratio = total <= 0L ? "0.0%"
            : DisplayNumbers.decimal(JdkCompat.clamp(overflow * 100.0D / total, 0.0D, 100.0D), 1) + "%";
        return card
            .row(CraftingTooltipCard.label("gui.neoecoae.crafting.ui.parallel_card.excess",
                    "+" + CraftingTooltipCard.group(overflow), over ? CraftingTooltipCard.WARN : CraftingTooltipCard.PRIMARY),
                Component.literal(ratio), over ? CraftingTooltipCard.WARN : CraftingTooltipCard.PRIMARY)
            .dividedRow(runtime, CraftingTooltipCard.label("gui.neoecoae.crafting.ui.parallel_card.overclock",
                    view.effectiveOverclockTimes + " / " + view.theoreticalOverclockTimes, CraftingTooltipCard.PRIMARY),
                CraftingTooltipCard.PRIMARY)
            .build();
    }

    List<Component> energyTooltip() {
        Component title = Component.translatable("gui.neoecoae.crafting.ui.energy_usage");
        if (view.creativeEnergy) {
            return List.of(title, Component.translatable("gui.neoecoae.crafting.ui.creative_energy")
                .withStyle(style -> style.withColor(HostText.CREATIVE_ENERGY)));
        }
        return List.of(title,
            Component.literal(DisplayNumbers.compact(view.energyUsage) + " AE/t"),
            Tooltips.ofPercent(view.state.energyPermille() / (double) CraftingControllerPanelState.FULL));
    }

    List<Component> coolantTooltip() {
        return List.of(Component.translatable("gui.neoecoae.host.crafting.coolant"),
            coolantVisible() ? view.coolantFluid.getDisplayName() : Component.translatable("ldlib.fluid.empty"),
            HostText.usedOfTotal(HostText.usedPart(HostText.expandedNumber(view.coolantAmount), view.coolantAmount,
                view.coolantCapacity), " / ", HostText.totalPart(HostText.expandedNumber(view.coolantCapacity) + " mB")),
            Component.translatable("gui.neoecoae.crafting.ui.coolant_overclock", Math.max(0, view.coolantMaxOverclock)));
    }

    List<Component> outputTooltip() {
        return List.of(Component.translatable("gui.neoecoae.crafting.ui.cooling_output"),
            view.outputFluid.isEmpty() ? Component.translatable("ldlib.fluid.empty") : view.outputFluid.getDisplayName(),
            HostText.usedOfTotal(HostText.usedPart(HostText.expandedNumber(view.outputFluid.getAmount()),
                view.outputFluid.getAmount(), view.outputCapacity), " / ",
                HostText.totalPart(HostText.expandedNumber(view.outputCapacity) + " mB")));
    }

    ModularUITooltipComponent fxTooltip() {
        int total = Math.max(0, view.workerCores);
        int active = Math.max(0, view.activeWorkerCores);
        String batch = view.batchCapacity == Long.MAX_VALUE ? "∞"
            : CraftingTooltipCard.group(Math.max(0L, view.batchCapacity));
        return CraftingListCard.builder()
            .header(null, Component.translatable("gui.neoecoae.crafting.ui.fx_card.title"),
                Component.translatable("gui.neoecoae.crafting.ui.fx_card.overview"), CraftingTooltipCard.MUTED)
            .divider()
            .largeRow(CraftingListCard.Glyph.STACK, Component.translatable("gui.neoecoae.crafting.ui.fx_card.fx_active"),
                CraftingTooltipCard.group(active), "/ " + CraftingTooltipCard.group(total), CraftingTooltipCard.PRIMARY)
            .bar(total <= 0 ? 0.0D : active / (double) total, CraftingTooltipCard.ACCENT)
            .largeRow(CraftingListCard.Glyph.BOLT, Component.translatable("gui.neoecoae.crafting.ui.fx_card.ft_parallel"),
                CraftingTooltipCard.group(Math.max(0L, view.ftParallelCapacity)), null, CraftingTooltipCard.ACCENT)
            .divider()
            .row(null, CraftingTooltipCard.MUTED, Component.translatable("gui.neoecoae.crafting.ui.fx_card.batch_capacity")
                .withStyle(style -> style.withColor(CraftingTooltipCard.MUTED)), Component.literal(batch),
                CraftingTooltipCard.PRIMARY)
            .build();
    }

    List<Component> coolantRowTooltip() {
        return coolantTooltip();
    }

    List<Component> switchTooltip() {
        return List.of(Component.translatable("gui.neoecoae.crafting.ui.switch_detail",
                view.normalSwitchCount, view.highEnergySwitchCount),
            Component.translatable("gui.neoecoae.crafting.ui.network_multiplier", view.networkMultiplier));
    }

    boolean coolantVisible() {
        return CraftingControllerPanelState.coolantVisible(view.activeCooling, view.coolantFluid, view.coolantAmount);
    }
}
