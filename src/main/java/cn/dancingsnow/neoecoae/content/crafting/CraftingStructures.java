package cn.dancingsnow.neoecoae.content.crafting;

import cn.dancingsnow.neoecoae.api.multiblock.MultiblockKind;
import cn.dancingsnow.neoecoae.api.tier.EcoFeature;
import cn.dancingsnow.neoecoae.api.tier.EcoTierSpec;
import cn.dancingsnow.neoecoae.block.crafting.EcoCraftingNetworkSwitchBlock;
import cn.dancingsnow.neoecoae.block.crafting.EcoCraftingParallelCoreBlock;
import cn.dancingsnow.neoecoae.block.crafting.EcoCraftingPatternBusBlock;
import cn.dancingsnow.neoecoae.block.crafting.EcoCraftingSystemBlock;
import cn.dancingsnow.neoecoae.block.crafting.EcoCraftingVentBlock;
import cn.dancingsnow.neoecoae.block.crafting.EcoCraftingWorkerBlock;
import cn.dancingsnow.neoecoae.config.NEServerConfig;
import cn.dancingsnow.neoecoae.content.NETiers;
import cn.dancingsnow.neoecoae.multiblock.SlotRole;
import cn.dancingsnow.neoecoae.multiblock.StructureSpec;
import cn.dancingsnow.neoecoae.multiblock.world.BlockSlotRule;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Authoritative variable-length, mirrorable {@link StructureSpec} definitions for ECO Crafting
 * Subsystems (L4 / L6 / L9).
 *
 * <p>Local coordinates (controller at {@code (0, 0, 0)} facing {@link Direction#NORTH},
 * {@code +X = EAST} interface/switch side, {@code -X = WEST} expansion side, {@code +Y = UP},
 * {@code +Z = SOUTH/BACK}):
 * <ul>
 *   <li>Fixed 3x3x2 head ({@code x ∈ {-1, 0, +1}, y ∈ {-1, 0, +1}, z ∈ {0, 1}}): controller at
 *       {@code (0, 0, 0)}, optional {@code NetworkSwitch} (or {@code CraftingCasing}) at
 *       {@code (+1, 0, 0)}, {@code InputHatch} at {@code (+1, +1, 1)}, {@code CraftingInterface} at
 *       {@code (+1, 0, 1)}, {@code OutputHatch} at {@code (+1, -1, 1)}, all remaining 13 head
 *       positions are {@code CraftingCasing}.</li>
 *   <li>Repeatable crafting slices ({@code x = -2 - i} for {@code i ∈ [0, repeats)}):
 *       front ({@code z = 0}) has upper &amp; lower tiered {@code ParallelCore} ({@code tier <= hostTier})
 *       and middle {@code CraftingWorker} (or {@code FxMonitorCore}); back ({@code z = 1}) has upper
 *       &amp; lower {@code PatternBus} and middle {@code CraftingVent}.</li>
 *   <li>Shifted 2x3 tail end-cap wall ({@code x = -2 - repeats}): 6 visible {@code CraftingCasing} blocks.</li>
 * </ul>
 */
public final class CraftingStructures {
    public static final int FIXED_COLUMNS = 4;
    public static final int MIN_REPEATS = 1;

    private static final Map<Integer, StructureSpec<BlockState>> CACHE = new ConcurrentHashMap<>();

    private CraftingStructures() {
    }

    public static int maxTotalLength() {
        return Math.max(FIXED_COLUMNS + MIN_REPEATS, NEServerConfig.craftingSystemMaxLength());
    }

    public static int maxRepeats() {
        return Math.max(MIN_REPEATS, maxTotalLength() - FIXED_COLUMNS);
    }

    public static StructureSpec<BlockState> craftingSystem(EcoTierSpec hostTier) {
        int maxRep = maxRepeats();
        int key = hostTier.level() * 10_000 + maxRep;
        return CACHE.computeIfAbsent(key, ignored -> buildSpec(hostTier, maxRep));
    }

    public static StructureSpec<BlockState> craftingSystemL9WithNormalSwitch() {
        return craftingSystem(NETiers.L9.get()).withRoleRule(
            "crafting_system_l9_network_switch",
            SlotRole.NETWORK_SWITCH,
            BlockSlotRule.exactBlock(CraftingContent.CRAFTING_NETWORK_SWITCH.get())
        );
    }

    public static StructureSpec<BlockState> craftingSystemL9WithHighEnergySwitch() {
        return craftingSystem(NETiers.L9.get()).withRoleRule(
            "crafting_system_l9_high_energy_switch",
            SlotRole.NETWORK_SWITCH,
            BlockSlotRule.exactBlock(CraftingContent.CRAFTING_HIGH_ENERGY_NETWORK_SWITCH.get())
        );
    }

    private static StructureSpec<BlockState> buildSpec(EcoTierSpec hostTier, int maxRep) {
        EcoCraftingSystemBlock hostBlock = hostBlockForTier(hostTier);
        EcoCraftingParallelCoreBlock canonicalCore = parallelCoreBlockForTier(hostTier);
        boolean allowSwitch = hostTier.supportsFeature(EcoFeature.NETWORK_SWITCH);

        var controllerRule = BlockSlotRule.exactState(
            hostBlock.defaultBlockState().setValue(EcoCraftingSystemBlock.FACING, Direction.NORTH)
        );
        var casingRule = BlockSlotRule.exactBlock(CraftingContent.CRAFTING_CASING.get());
        var switchOrCasingRule = allowSwitch
            ? BlockSlotRule.of(
                CraftingContent.CRAFTING_CASING.get().defaultBlockState(),
                state -> state.is(CraftingContent.CRAFTING_CASING.get())
                    || state.getBlock() instanceof EcoCraftingNetworkSwitchBlock,
                state -> false,
                CraftingContent.CRAFTING_CASING.get()
            )
                .accepting(CraftingContent.CRAFTING_NETWORK_SWITCH.get())
                .accepting(CraftingContent.CRAFTING_HIGH_ENERGY_NETWORK_SWITCH.get())
            : casingRule;
        var interfaceRule = BlockSlotRule.exactBlock(CraftingContent.CRAFTING_INTERFACE.get());
        var inputHatchRule = BlockSlotRule.exactBlock(CraftingContent.INPUT_HATCH.get());
        var outputHatchRule = BlockSlotRule.exactBlock(CraftingContent.OUTPUT_HATCH.get());
        var workerRule = BlockSlotRule.of(
            CraftingContent.CRAFTING_WORKER.get().defaultBlockState().setValue(EcoCraftingWorkerBlock.FACING, Direction.NORTH),
            state -> state.getBlock() instanceof EcoCraftingWorkerBlock,
            state -> false,
            CraftingContent.CRAFTING_WORKER.get()
        ).accepting(
            CraftingContent.FX_MONITOR_CORE.get().defaultBlockState().setValue(EcoCraftingWorkerBlock.FACING, Direction.NORTH)
        );
        var parallelCoreRule = BlockSlotRule.of(
            canonicalCore.defaultBlockState().setValue(EcoCraftingParallelCoreBlock.FACING, Direction.NORTH),
            state -> state.getBlock() instanceof EcoCraftingParallelCoreBlock coreBlock
                && hostTier.supportsComponentTier(coreBlock.tier()),
            state -> state.getBlock() instanceof EcoCraftingParallelCoreBlock coreBlock
                && coreBlock.tier().level() < hostTier.level(),
            canonicalCore
        );
        var patternBusRule = BlockSlotRule.exactState(
            CraftingContent.CRAFTING_PATTERN_BUS.get().defaultBlockState()
                .setValue(EcoCraftingPatternBusBlock.FACING, Direction.SOUTH)
        );
        var ventRule = BlockSlotRule.exactState(
            CraftingContent.CRAFTING_VENT.get().defaultBlockState()
                .setValue(EcoCraftingVentBlock.FACING, Direction.SOUTH)
        );

        var builder = StructureSpec.<BlockState>builder(
                "crafting_system_l" + tierDisplayNumber(hostTier),
                MultiblockKind.CRAFTING
            )
            .repeats(MIN_REPEATS, maxRep)
            .mirrorable(true)
            .controller(controllerRule);

        // Fixed 3x3x2 head
        for (int x = -1; x <= 1; x++) {
            for (int y = -1; y <= 1; y++) {
                for (int z = 0; z <= 1; z++) {
                    if (x == 0 && y == 0 && z == 0) {
                        continue;
                    }
                    if (x == 1 && y == 0 && z == 0) {
                        builder.slot(x, y, z, SlotRole.NETWORK_SWITCH, switchOrCasingRule);
                    } else if (x == 1 && y == 1 && z == 1) {
                        builder.slot(x, y, z, SlotRole.INPUT_HATCH, inputHatchRule);
                    } else if (x == 1 && y == 0 && z == 1) {
                        builder.slot(x, y, z, SlotRole.INTERFACE, interfaceRule);
                    } else if (x == 1 && y == -1 && z == 1) {
                        builder.slot(x, y, z, SlotRole.OUTPUT_HATCH, outputHatchRule);
                    } else {
                        builder.slot(x, y, z, SlotRole.CASING, casingRule);
                    }
                }
            }
        }

        // Repeatable column stepping WEST (-X) from x = -2
        builder.repeatable(-2, 1, 0, Direction.WEST, SlotRole.PARALLEL_CORE, parallelCoreRule);
        builder.repeatable(-2, 0, 0, Direction.WEST, SlotRole.WORKER, workerRule);
        builder.repeatable(-2, -1, 0, Direction.WEST, SlotRole.PARALLEL_CORE, parallelCoreRule);
        builder.repeatable(-2, 1, 1, Direction.WEST, SlotRole.PATTERN_BUS, patternBusRule);
        builder.repeatable(-2, 0, 1, Direction.WEST, SlotRole.VENT, ventRule);
        builder.repeatable(-2, -1, 1, Direction.WEST, SlotRole.PATTERN_BUS, patternBusRule);

        // Shifted 2x3 tail end-cap casing wall at x = -2 - repeats
        for (int y = -1; y <= 1; y++) {
            for (int z = 0; z <= 1; z++) {
                builder.shifted(-2, y, z, Direction.WEST, 0, SlotRole.CASING, casingRule);
            }
        }

        return builder.build();
    }

    private static EcoCraftingSystemBlock hostBlockForTier(EcoTierSpec tier) {
        if (tier.level() >= NETiers.L9.get().level()) {
            return CraftingContent.CRAFTING_SYSTEM_L9.get();
        }
        if (tier.level() >= NETiers.L6.get().level()) {
            return CraftingContent.CRAFTING_SYSTEM_L6.get();
        }
        return CraftingContent.CRAFTING_SYSTEM_L4.get();
    }

    private static EcoCraftingParallelCoreBlock parallelCoreBlockForTier(EcoTierSpec tier) {
        if (tier.level() >= NETiers.L9.get().level()) {
            return CraftingContent.CRAFTING_PARALLEL_CORE_L9.get();
        }
        if (tier.level() >= NETiers.L6.get().level()) {
            return CraftingContent.CRAFTING_PARALLEL_CORE_L6.get();
        }
        return CraftingContent.CRAFTING_PARALLEL_CORE_L4.get();
    }

    private static int tierDisplayNumber(EcoTierSpec tier) {
        return switch (tier.level()) {
            case 1 -> 4;
            case 2 -> 6;
            default -> 9;
        };
    }
}
