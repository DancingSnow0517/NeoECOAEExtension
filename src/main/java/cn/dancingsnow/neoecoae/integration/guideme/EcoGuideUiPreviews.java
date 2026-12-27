package cn.dancingsnow.neoecoae.integration.guideme;

import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.GenericStack;
import cn.dancingsnow.neoecoae.block.entity.computation.EcoComputationSystemBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.crafting.EcoCraftingSystemBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.workstation.LargeIntegratedWorkingStationBlockEntity;
import cn.dancingsnow.neoecoae.content.computation.ComputationContent;
import cn.dancingsnow.neoecoae.content.core.CoreFluids;
import cn.dancingsnow.neoecoae.content.core.CoreItems;
import cn.dancingsnow.neoecoae.content.crafting.CraftingContent;
import cn.dancingsnow.neoecoae.content.workstation.WorkstationContent;
import cn.dancingsnow.neoecoae.ui.computation.ComputationHostPanel;
import cn.dancingsnow.neoecoae.ui.crafting.CraftingHostPanel;
import cn.dancingsnow.neoecoae.ui.kit.EcoModularUI;
import cn.dancingsnow.neoecoae.ui.workstation.LargeWorkstationPanel;
import cn.dancingsnow.neoecoae.ui.workstation.SmartCoolingPanel;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import dev.vfyjxf.taffy.style.TaffyPosition;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import org.jspecify.annotations.Nullable;

/**
 * Registry of live LDLib2 {@link ModularUI} previews exposed to GuideME via {@code <ModularUI id="..." preset="..." />}.
 */
public final class EcoGuideUiPreviews {
    private static final int SIDEBAR_LEFT = 21;
    private static final int SIDEBAR_RIGHT = 21;

    private static final Map<String, Function<String, PreviewSpec>> PROVIDERS = new LinkedHashMap<>();

    static {
        register("crafting_controller", EcoGuideUiPreviews::craftingController);
        register("computation_controller", EcoGuideUiPreviews::computationController);
        register("large_workstation", EcoGuideUiPreviews::largeWorkstation);
        register("smart_cooling", EcoGuideUiPreviews::smartCooling);
    }

    private EcoGuideUiPreviews() {
    }

    public static void register(String id, Function<String, PreviewSpec> provider) {
        PROVIDERS.put(id.toLowerCase(Locale.ROOT), provider);
    }

    public static @Nullable PreviewSpec resolve(String id, String preset) {
        Function<String, PreviewSpec> provider = PROVIDERS.get(id.toLowerCase(Locale.ROOT));
        if (provider == null) {
            return null;
        }
        return provider.apply(preset == null ? "default" : preset.toLowerCase(Locale.ROOT));
    }

    public record PreviewSpec(
        Supplier<ModularUI> factory,
        int canvasWidth,
        int canvasHeight,
        int panelOffsetX,
        int panelOffsetY
    ) {
    }

    private static ModularUI wrapWithMargins(UIElement panelRoot, int panelW, int panelH, int left, int right, int top, int bottom) {
        int canvasW = left + panelW + right;
        int canvasH = top + panelH + bottom;
        panelRoot.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(left).top(top));
        UIElement canvas = new UIElement()
            .layout(l -> l.width(canvasW).height(canvasH))
            .addChild(panelRoot);
        canvas.setOverflowVisible(true);
        return EcoModularUI.createPreview(canvas);
    }

    private static PreviewSpec craftingController(String preset) {
        int panelW = CraftingHostPanel.PANEL_WIDTH;
        int panelH = CraftingHostPanel.PANEL_HEIGHT;
        return new PreviewSpec(
            () -> {
                EcoCraftingSystemBlockEntity.HostSnapshot snapshot = buildCraftingSnapshot(preset);
                UIElement root = CraftingHostPanel.createPreviewRoot(
                    snapshot,
                    3,
                    new ItemStack(CraftingContent.CRAFTING_SYSTEM_L9.get())
                );
                return wrapWithMargins(root, panelW, panelH, SIDEBAR_LEFT, SIDEBAR_RIGHT, 0, 0);
            },
            SIDEBAR_LEFT + panelW + SIDEBAR_RIGHT,
            panelH,
            SIDEBAR_LEFT,
            0
        );
    }

    private static EcoCraftingSystemBlockEntity.HostSnapshot buildCraftingSnapshot(String preset) {
        boolean oc = true;
        boolean cool = true;
        int coolantAmount = 26_000;
        int coolantCap = 32_000;
        int coolantMaxOc = 9;
        FluidStack coolantFluid = new FluidStack(CoreFluids.CRYOTHEUM_SOLUTION.get(), coolantAmount);
        FluidStack outputFluid = new FluidStack(Fluids.WATER, 4_000);
        int outputCap = 32_000;
        long queued = 0L;
        long batchCap = 5_632L;
        long ftParallel = 7_744L;
        long overflow = 2_112L;
        long parallelLimit = 5_632L;
        int theoreticalOc = 9;
        int effectiveOc = 9;
        int ticks = 2;
        int activeFx = 0;

        switch (preset) {
            case "overclock" -> {
                oc = true;
                cool = false;
                effectiveOc = 1;
                ticks = 18;
                coolantAmount = 0;
                coolantMaxOc = 0;
                coolantFluid = FluidStack.EMPTY;
                outputFluid = FluidStack.EMPTY;
            }
            case "active_cooling" -> {
                oc = true;
                cool = true;
                effectiveOc = 9;
                ticks = 2;
            }
            case "coolant" -> {
                oc = true;
                cool = true;
                coolantAmount = 24_000;
                coolantFluid = new FluidStack(CoreFluids.CRYOTHEUM_SOLUTION.get(), coolantAmount);
                outputFluid = new FluidStack(Fluids.WATER, 8_000);
            }
            case "effective_overclock" -> {
                oc = true;
                cool = true;
                coolantAmount = 20_000;
                coolantMaxOc = 2;
                coolantFluid = new FluidStack(Fluids.WATER, coolantAmount);
                outputFluid = new FluidStack(Fluids.WATER, 6_000);
                theoreticalOc = 9;
                effectiveOc = 2;
                ticks = 16;
                queued = 1_280L;
                activeFx = 4;
            }
            case "output_full" -> {
                oc = true;
                cool = true;
                coolantAmount = 16_000;
                coolantMaxOc = 2;
                coolantFluid = new FluidStack(Fluids.WATER, coolantAmount);
                outputFluid = new FluidStack(Fluids.WATER, outputCap);
                effectiveOc = 1;
                ticks = 18;
            }
            case "parallel" -> {
                queued = 1_408L;
                activeFx = 5;
            }
            default -> {
                // "overview" / "default"
            }
        }

        List<EcoCraftingSystemBlockEntity.WorkerCellInfo> cells = new ArrayList<>(11);
        for (int i = 0; i < 11; i++) {
            int up = i < 3 ? 1 : (i < 6 ? 2 : 3);
            int lo = i < 3 ? 2 : (i < 6 ? 1 : 3);
            ItemStack activeStack = i < activeFx ? new ItemStack(CoreItems.SUPERCONDUCTING_PROCESSOR.get()) : ItemStack.EMPTY;
            long activeAmt = i < activeFx ? 64L : 0L;
            cells.add(new EcoCraftingSystemBlockEntity.WorkerCellInfo(up, lo, activeStack, activeAmt));
        }

        var core = new EcoCraftingSystemBlockEntity.CoreMetrics(
            true, true, false, oc, cool, false,
            1, 0, 0, 0, activeFx, 11
        );
        var throughput = new EcoCraftingSystemBlockEntity.ThroughputMetrics(
            queued, batchCap, ftParallel, overflow, parallelLimit,
            theoreticalOc, effectiveOc, ticks,
            24_000L, 1_700_000.0D, 2_000_000.0D
        );
        var coolant = new EcoCraftingSystemBlockEntity.CoolantMetrics(
            coolantAmount, coolantCap, coolantMaxOc, coolantFluid, outputFluid, outputCap
        );
        return new EcoCraftingSystemBlockEntity.HostSnapshot(core, throughput, coolant, List.copyOf(cells));
    }

    private static PreviewSpec computationController(String preset) {
        int panelW = ComputationHostPanel.PANEL_WIDTH;
        int panelH = ComputationHostPanel.PANEL_HEIGHT;
        return new PreviewSpec(
            () -> {
                List<EcoComputationSystemBlockEntity.ColumnInfo> cols = new ArrayList<>(10);
                for (int i = 0; i < 10; i++) {
                    cols.add(new EcoComputationSystemBlockEntity.ColumnInfo(3, 3, 3));
                }
                List<EcoComputationSystemBlockEntity.ActiveJobInfo> jobs = List.of(
                    new EcoComputationSystemBlockEntity.ActiveJobInfo(
                        0, new ItemStack(CoreItems.SUPERCONDUCTING_PROCESSOR.get()), 4096L,
                        4096L, 1280L, 64L * 1024L * 1024L, false, false
                    ),
                    new EcoComputationSystemBlockEntity.ActiveJobInfo(
                        1, new ItemStack(CoreItems.CRYSTAL_MATRIX.get()), 512L,
                        512L, 384L, 16L * 1024L * 1024L, false, false
                    )
                );
                var core = new EcoComputationSystemBlockEntity.CoreMetrics(
                    true, false, true, false,
                    false, true, true,
                    1, 1, 0, 0, 0, 10
                );
                long totalBytes = 20L * 1024L * 1024L * 1024L;
                long usedBytes = 80L * 1024L * 1024L;
                var cap = new EcoComputationSystemBlockEntity.CapacityMetrics(
                    totalBytes, usedBytes, totalBytes - usedBytes,
                    jobs.size(), 640, 11_520, 11_520
                );
                var snapshot = new EcoComputationSystemBlockEntity.HostSnapshot(
                    core, cap, List.of(), jobs, List.copyOf(cols)
                );
                UIElement root = ComputationHostPanel.createPreviewRoot(
                    snapshot,
                    3,
                    new ItemStack(ComputationContent.COMPUTATION_SYSTEM_L9.get()),
                    new ItemStack(ComputationContent.ECO_COMPUTATION_CELL_L9.get())
                );
                return wrapWithMargins(root, panelW, panelH, SIDEBAR_LEFT, SIDEBAR_RIGHT, 0, 0);
            },
            SIDEBAR_LEFT + panelW + SIDEBAR_RIGHT,
            panelH,
            SIDEBAR_LEFT,
            0
        );
    }

    private static PreviewSpec largeWorkstation(String preset) {
        int panelW = 253;
        int panelH = 213;
        return new PreviewSpec(
            () -> {
                double temp = 1050.0D;
                boolean oc = true;
                boolean cool = true;
                int coolantTier = 9;
                int preheatTier = 0;
                ItemStack module = ItemStack.EMPTY;
                FluidStack inFluid = new FluidStack(CoreFluids.CRYOTHEUM_SOLUTION.get(), 12_000);
                FluidStack outFluid = new FluidStack(Fluids.WATER, 2_400);
                List<LargeIntegratedWorkingStationBlockEntity.ActiveJob> jobs = List.of(
                    new LargeIntegratedWorkingStationBlockEntity.ActiveJob(
                        List.of(new GenericStack(AEItemKey.of(CoreItems.CRYSTAL_INGOT.get()), 4)),
                        64L, 200_000.0D, 0.65D, 4.0D
                    )
                );

                switch (preset) {
                    case "preheat" -> {
                        temp = 680.0D;
                        oc = true;
                        cool = false;
                        preheatTier = 4;
                        jobs = List.of();
                    }
                    case "upgrade_module" -> {
                        temp = 320.0D;
                        oc = false;
                        cool = false;
                        module = new ItemStack(WorkstationContent.BLANK_UPGRADE_MODULE.get());
                        jobs = List.of();
                    }
                    default -> {
                        // "temperature" / "default"
                    }
                }

                var telemetry = new LargeIntegratedWorkingStationBlockEntity.Telemetry(
                    temp,
                    false,
                    LargeIntegratedWorkingStationBlockEntity.MAX_AE_STORAGE * 0.78D,
                    64,
                    jobs.isEmpty() ? 0L : 48L,
                    cool ? 42.5D : 0.0D,
                    6.0D,
                    jobs
                );
                UIElement root = LargeWorkstationPanel.createPreviewRoot(
                    telemetry, oc, cool, coolantTier, preheatTier, module, inFluid, outFluid
                );
                return wrapWithMargins(root, panelW, panelH, SIDEBAR_LEFT, SIDEBAR_RIGHT, 0, 0);
            },
            SIDEBAR_LEFT + panelW + SIDEBAR_RIGHT,
            panelH,
            SIDEBAR_LEFT,
            0
        );
    }

    private static PreviewSpec smartCooling(String preset) {
        int panelW = 178;
        int panelH = 170;
        return new PreviewSpec(
            () -> {
                UIElement root = SmartCoolingPanel.createPreviewRoot(
                    820.0D,
                    780.0D,
                    new FluidStack(CoreFluids.CRYOTHEUM_SOLUTION.get(), 12_000),
                    40,
                    true
                );
                return wrapWithMargins(root, panelW, panelH, SIDEBAR_LEFT, 0, 0, 0);
            },
            SIDEBAR_LEFT + panelW,
            panelH,
            SIDEBAR_LEFT,
            0
        );
    }
}
