package cn.dancingsnow.neoecoae.content.computation;

import cn.dancingsnow.neoecoae.api.multiblock.MultiblockKind;
import cn.dancingsnow.neoecoae.api.tier.EcoFeature;
import cn.dancingsnow.neoecoae.api.tier.EcoTierSpec;
import cn.dancingsnow.neoecoae.block.computation.EcoComputationCoolingControllerBlock;
import cn.dancingsnow.neoecoae.block.computation.EcoComputationDriveBlock;
import cn.dancingsnow.neoecoae.block.computation.EcoComputationNetworkSwitchBlock;
import cn.dancingsnow.neoecoae.block.computation.EcoComputationParallelCoreBlock;
import cn.dancingsnow.neoecoae.block.computation.EcoComputationSystemBlock;
import cn.dancingsnow.neoecoae.block.computation.EcoComputationThreadingCoreBlock;
import cn.dancingsnow.neoecoae.block.computation.EcoComputationTransmitterBlock;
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
 * Authoritative variable-length, mirrorable {@link StructureSpec} definitions for ECO Computation
 * Subsystems (L4 / L6 / L9).
 *
 * <p>Local coordinates (controller at {@code (0, 0, 0)} facing {@link Direction#NORTH},
 * {@code +X = EAST} interface/switch side, {@code -X = WEST} expansion side, {@code +Y = UP},
 * {@code +Z = SOUTH/BACK}):
 * <ul>
 *   <li>Fixed 3x3x2 head ({@code x ∈ {-1, 0, +1}, y ∈ {-1, 0, +1}, z ∈ {0, 1}}): controller at
 *       {@code (0, 0, 0)}, optional {@code NetworkSwitch} (or {@code ComputationCasing}) at
 *       {@code (+1, 0, 0)}, {@code ComputationInterface} at {@code (+1, 0, 1)}, remaining 15
 *       positions are {@code ComputationCasing}.</li>
 *   <li>Repeatable computation columns ({@code x = -2 - i} for {@code i ∈ [0, repeats)}):
 *       front ({@code z = 0}) has upper &amp; lower {@code ComputationDrive} and middle
 *       {@code ComputationTransmitter}; back ({@code z = 1}) has upper &amp; lower tiered
 *       {@code ParallelCore} and middle tiered {@code ThreadingCore}.</li>
 *   <li>Shifted 2x3 tail end-cap wall ({@code x = -2 - repeats}): tiered {@code CoolingController}
 *       facing outward ({@link Direction#WEST}) at {@code (tail, 0, 0)}, remaining 5 positions are
 *       {@code ComputationCasing}.</li>
 * </ul>
 */
public final class ComputationStructures {
    public static final int FIXED_COLUMNS = 4;
    public static final int MIN_REPEATS = 1;
    public static final int MAX_REPEATS = 11;

    private static final Map<Integer, StructureSpec<BlockState>> CACHE = new ConcurrentHashMap<>();

    private ComputationStructures() {
    }

    public static int maxTotalLength() {
        return Math.max(FIXED_COLUMNS + MIN_REPEATS, NEServerConfig.computationSystemMaxLength());
    }

    public static int maxRepeats() {
        return Math.max(MIN_REPEATS, maxTotalLength() - FIXED_COLUMNS);
    }

    public static StructureSpec<BlockState> computationSystem(EcoTierSpec hostTier) {
        int maxRep = maxRepeats();
        int key = hostTier.level() * 10_000 + maxRep;
        return CACHE.computeIfAbsent(key, ignored -> buildSpec(hostTier, maxRep));
    }

    public static StructureSpec<BlockState> computationSystemL9WithNormalSwitch() {
        return computationSystem(NETiers.L9.get()).withRoleRule(
            "computation_system_l9_network_switch",
            SlotRole.NETWORK_SWITCH,
            BlockSlotRule.exactBlock(ComputationContent.COMPUTATION_NETWORK_SWITCH.get())
        );
    }

    public static StructureSpec<BlockState> computationSystemL9WithHighEnergySwitch() {
        return computationSystem(NETiers.L9.get()).withRoleRule(
            "computation_system_l9_high_energy_switch",
            SlotRole.NETWORK_SWITCH,
            BlockSlotRule.exactBlock(ComputationContent.COMPUTATION_HIGH_ENERGY_NETWORK_SWITCH.get())
        );
    }

    private static StructureSpec<BlockState> buildSpec(EcoTierSpec hostTier, int maxRep) {
        EcoComputationSystemBlock hostBlock = hostBlockForTier(hostTier);
        EcoComputationThreadingCoreBlock canonicalThread = threadingCoreBlockForTier(hostTier);
        EcoComputationParallelCoreBlock canonicalParallel = parallelCoreBlockForTier(hostTier);
        EcoComputationCoolingControllerBlock canonicalCooler = coolingControllerBlockForTier(hostTier);
        boolean allowSwitch = hostTier.supportsFeature(EcoFeature.NETWORK_SWITCH);

        var controllerRule = BlockSlotRule.exactState(
            hostBlock.defaultBlockState().setValue(EcoComputationSystemBlock.FACING, Direction.NORTH)
        );
        var casingRule = BlockSlotRule.exactBlock(ComputationContent.COMPUTATION_CASING.get());
        var switchOrCasingRule = allowSwitch
            ? BlockSlotRule.of(
                ComputationContent.COMPUTATION_CASING.get().defaultBlockState(),
                state -> state.is(ComputationContent.COMPUTATION_CASING.get())
                    || state.getBlock() instanceof EcoComputationNetworkSwitchBlock,
                state -> false,
                ComputationContent.COMPUTATION_CASING.get()
            )
                .accepting(ComputationContent.COMPUTATION_NETWORK_SWITCH.get())
                .accepting(ComputationContent.COMPUTATION_HIGH_ENERGY_NETWORK_SWITCH.get())
            : casingRule;
        var interfaceRule = BlockSlotRule.exactBlock(ComputationContent.COMPUTATION_INTERFACE.get());
        var driveRule = BlockSlotRule.exactState(
            ComputationContent.COMPUTATION_DRIVE.get().defaultBlockState()
                .setValue(EcoComputationDriveBlock.FACING, Direction.NORTH)
        );
        var transmitterRule = BlockSlotRule.exactState(
            ComputationContent.COMPUTATION_TRANSMITTER.get().defaultBlockState()
                .setValue(EcoComputationTransmitterBlock.FACING, Direction.NORTH)
        );
        var threadingCoreRule = BlockSlotRule.of(
            canonicalThread.defaultBlockState().setValue(EcoComputationThreadingCoreBlock.FACING, Direction.SOUTH),
            state -> state.getBlock() instanceof EcoComputationThreadingCoreBlock coreBlock
                && hostTier.supportsComponentTier(coreBlock.tier()),
            state -> state.getBlock() instanceof EcoComputationThreadingCoreBlock coreBlock
                && coreBlock.tier().level() < hostTier.level(),
            canonicalThread
        );
        var parallelCoreRule = BlockSlotRule.of(
            canonicalParallel.defaultBlockState().setValue(EcoComputationParallelCoreBlock.FACING, Direction.SOUTH),
            state -> state.getBlock() instanceof EcoComputationParallelCoreBlock coreBlock
                && hostTier.supportsComponentTier(coreBlock.tier()),
            state -> state.getBlock() instanceof EcoComputationParallelCoreBlock coreBlock
                && coreBlock.tier().level() < hostTier.level(),
            canonicalParallel
        );
        var coolerRule = BlockSlotRule.of(
            canonicalCooler.defaultBlockState().setValue(EcoComputationCoolingControllerBlock.FACING, Direction.WEST),
            state -> state.getBlock() instanceof EcoComputationCoolingControllerBlock coolerBlock
                && hostTier.supportsComponentTier(coolerBlock.tier()),
            state -> state.getBlock() instanceof EcoComputationCoolingControllerBlock coolerBlock
                && coolerBlock.tier().level() < hostTier.level(),
            canonicalCooler
        );

        var builder = StructureSpec.<BlockState>builder(
                "computation_system_l" + tierDisplayNumber(hostTier),
                MultiblockKind.COMPUTATION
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
                    } else if (x == 1 && y == 0 && z == 1) {
                        builder.slot(x, y, z, SlotRole.INTERFACE, interfaceRule);
                    } else {
                        builder.slot(x, y, z, SlotRole.CASING, casingRule);
                    }
                }
            }
        }

        // Repeatable column stepping WEST (-X) from x = -2
        builder.repeatable(-2, 1, 0, Direction.WEST, SlotRole.DRIVE, driveRule);
        builder.repeatable(-2, 0, 0, Direction.WEST, SlotRole.TRANSMITTER, transmitterRule);
        builder.repeatable(-2, -1, 0, Direction.WEST, SlotRole.DRIVE, driveRule);
        builder.repeatable(-2, 1, 1, Direction.WEST, SlotRole.PARALLEL_CORE, parallelCoreRule);
        builder.repeatable(-2, 0, 1, Direction.WEST, SlotRole.THREADING_CORE, threadingCoreRule);
        builder.repeatable(-2, -1, 1, Direction.WEST, SlotRole.PARALLEL_CORE, parallelCoreRule);

        // Shifted 2x3 tail end-cap wall at x = -2 - repeats
        builder.shifted(-2, 0, 0, Direction.WEST, 0, SlotRole.COOLING_MODULE, coolerRule);
        builder.shifted(-2, 1, 0, Direction.WEST, 0, SlotRole.CASING, casingRule);
        builder.shifted(-2, -1, 0, Direction.WEST, 0, SlotRole.CASING, casingRule);
        builder.shifted(-2, 1, 1, Direction.WEST, 0, SlotRole.CASING, casingRule);
        builder.shifted(-2, 0, 1, Direction.WEST, 0, SlotRole.CASING, casingRule);
        builder.shifted(-2, -1, 1, Direction.WEST, 0, SlotRole.CASING, casingRule);

        return builder.build();
    }

    private static EcoComputationSystemBlock hostBlockForTier(EcoTierSpec tier) {
        return switch (tier.level()) {
            case 1 -> ComputationContent.COMPUTATION_SYSTEM_L4.get();
            case 2 -> ComputationContent.COMPUTATION_SYSTEM_L6.get();
            default -> ComputationContent.COMPUTATION_SYSTEM_L9.get();
        };
    }

    private static EcoComputationThreadingCoreBlock threadingCoreBlockForTier(EcoTierSpec tier) {
        return switch (tier.level()) {
            case 1 -> ComputationContent.COMPUTATION_THREADING_CORE_L4.get();
            case 2 -> ComputationContent.COMPUTATION_THREADING_CORE_L6.get();
            default -> ComputationContent.COMPUTATION_THREADING_CORE_L9.get();
        };
    }

    private static EcoComputationParallelCoreBlock parallelCoreBlockForTier(EcoTierSpec tier) {
        return switch (tier.level()) {
            case 1 -> ComputationContent.COMPUTATION_PARALLEL_CORE_L4.get();
            case 2 -> ComputationContent.COMPUTATION_PARALLEL_CORE_L6.get();
            default -> ComputationContent.COMPUTATION_PARALLEL_CORE_L9.get();
        };
    }

    private static EcoComputationCoolingControllerBlock coolingControllerBlockForTier(EcoTierSpec tier) {
        return switch (tier.level()) {
            case 1 -> ComputationContent.COMPUTATION_COOLING_CONTROLLER_L4.get();
            case 2 -> ComputationContent.COMPUTATION_COOLING_CONTROLLER_L6.get();
            default -> ComputationContent.COMPUTATION_COOLING_CONTROLLER_L9.get();
        };
    }

    private static int tierDisplayNumber(EcoTierSpec tier) {
        return switch (tier.level()) {
            case 1 -> 4;
            case 2 -> 6;
            default -> 9;
        };
    }
}
