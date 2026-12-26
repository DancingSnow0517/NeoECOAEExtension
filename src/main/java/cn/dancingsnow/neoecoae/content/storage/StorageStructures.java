package cn.dancingsnow.neoecoae.content.storage;

import cn.dancingsnow.neoecoae.api.multiblock.MultiblockKind;
import cn.dancingsnow.neoecoae.api.tier.EcoTierSpec;
import cn.dancingsnow.neoecoae.block.storage.EcoDriveBlock;
import cn.dancingsnow.neoecoae.block.storage.EcoEnergyCellBlock;
import cn.dancingsnow.neoecoae.block.storage.EcoStorageSystemBlock;
import cn.dancingsnow.neoecoae.block.storage.EcoStorageVentBlock;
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
 * Authoritative variable-length, mirrorable {@link StructureSpec} definitions for ECO Storage Subsystems (L4/L6/L9).
 *
 * <p>Local coordinates (controller at {@code (0, 0, 0)} facing {@link Direction#NORTH},
 * {@code +X = EAST} static/interface side, {@code -X = WEST} expansion side, {@code +Y = UP}, {@code +Z = SOUTH/BACK}):
 * <ul>
 *   <li>Fixed 3x3x2 head ({@code x ∈ {-1, 0, +1}, y ∈ {-1, 0, +1}, z ∈ {0, 1}}): controller at {@code (0,0,0)},
 *       {@code StorageInterface} at {@code (+1, 0, 1)}, all other 16 head positions are {@code StorageCasing}.</li>
 *   <li>Repeatable storage slices ({@code x = -2 - i} for {@code i ∈ [0, repeats)}):
 *       3 stacked {@code EcoDrive}s at {@code z = 0}, {@code StorageVent} at {@code (-2-i, 0, 1)},
 *       and 2 tiered {@code EcoEnergyCell}s ({@code cellTier <= hostTier}) at {@code (-2-i, ±1, 1)}.</li>
 *   <li>Shifted 2x3 tail end-cap wall ({@code x = -2 - repeats}): 6 {@code StorageCasing} blocks.</li>
 * </ul>
 */
public final class StorageStructures {
    public static final int FIXED_COLUMNS = 4;
    public static final int MIN_REPEATS = 1;

    private static final Map<Integer, StructureSpec<BlockState>> CACHE = new ConcurrentHashMap<>();

    private StorageStructures() {
    }

    public static int maxTotalLength() {
        return Math.max(FIXED_COLUMNS + MIN_REPEATS, NEServerConfig.storageSystemMaxLength());
    }

    public static int maxRepeats() {
        return Math.max(MIN_REPEATS, maxTotalLength() - FIXED_COLUMNS);
    }

    public static StructureSpec<BlockState> storageSystem(EcoTierSpec hostTier) {
        int maxRep = maxRepeats();
        int key = hostTier.level() * 10_000 + maxRep;
        return CACHE.computeIfAbsent(key, ignored -> buildSpec(hostTier, maxRep));
    }

    private static StructureSpec<BlockState> buildSpec(EcoTierSpec hostTier, int maxRep) {
        EcoStorageSystemBlock hostBlock = hostBlockForTier(hostTier);
        EcoEnergyCellBlock canonicalEnergyCell = energyCellBlockForTier(hostTier);

        var controllerRule = BlockSlotRule.exactState(
            hostBlock.defaultBlockState().setValue(EcoStorageSystemBlock.FACING, Direction.NORTH)
        );
        var casingRule = BlockSlotRule.exactBlock(StorageContent.STORAGE_CASING.get());
        var interfaceRule = BlockSlotRule.exactBlock(StorageContent.STORAGE_INTERFACE.get());
        var driveRule = BlockSlotRule.exactState(
            StorageContent.ECO_DRIVE.get().defaultBlockState().setValue(EcoDriveBlock.FACING, Direction.NORTH)
        );
        var ventRule = BlockSlotRule.exactState(
            StorageContent.STORAGE_VENT.get().defaultBlockState().setValue(EcoStorageVentBlock.FACING, Direction.SOUTH)
        );
        var energyCellRule = BlockSlotRule.of(
            canonicalEnergyCell.defaultBlockState().setValue(EcoEnergyCellBlock.FACING, Direction.SOUTH),
            state -> state.getBlock() instanceof EcoEnergyCellBlock cellBlock
                && hostTier.supportsComponentTier(cellBlock.tier()),
            state -> state.getBlock() instanceof EcoEnergyCellBlock cellBlock
                && cellBlock.tier().level() < hostTier.level(),
            canonicalEnergyCell
        );

        var builder = StructureSpec.<BlockState>builder(
                "storage_system_l" + tierDisplayNumber(hostTier),
                MultiblockKind.STORAGE
            )
            .repeats(MIN_REPEATS, maxRep)
            .mirrorable(true)
            .controller(controllerRule);

        // Fixed 3x3x2 head: x in {-1, 0, +1}, y in {-1, 0, +1}, z in {0, 1}
        for (int x = -1; x <= 1; x++) {
            for (int y = -1; y <= 1; y++) {
                for (int z = 0; z <= 1; z++) {
                    if (x == 0 && y == 0 && z == 0) {
                        continue; // controller
                    }
                    if (x == 1 && y == 0 && z == 1) {
                        builder.slot(x, y, z, SlotRole.INTERFACE, interfaceRule);
                    } else {
                        builder.slot(x, y, z, SlotRole.CASING, casingRule);
                    }
                }
            }
        }

        // Repeatable slice starting at x = -2 stepping WEST (-X):
        // Front (z = 0): 3 EcoDrives; Back (z = 1): EnergyCell (top & bottom) + StorageVent (middle)
        for (int y = -1; y <= 1; y++) {
            builder.repeatable(-2, y, 0, Direction.WEST, SlotRole.DRIVE, driveRule);
        }
        builder.repeatable(-2, 1, 1, Direction.WEST, SlotRole.ENERGY_CELL, energyCellRule);
        builder.repeatable(-2, 0, 1, Direction.WEST, SlotRole.VENT, ventRule);
        builder.repeatable(-2, -1, 1, Direction.WEST, SlotRole.ENERGY_CELL, energyCellRule);

        // Shifted tail end-cap 2x3 casing wall at x = -2 - repeats
        for (int y = -1; y <= 1; y++) {
            for (int z = 0; z <= 1; z++) {
                builder.shifted(-2, y, z, Direction.WEST, 0, SlotRole.CASING, casingRule);
            }
        }

        return builder.build();
    }

    private static EcoStorageSystemBlock hostBlockForTier(EcoTierSpec tier) {
        if (tier.level() >= NETiers.L9.get().level()) {
            return StorageContent.STORAGE_SYSTEM_L9.get();
        }
        if (tier.level() >= NETiers.L6.get().level()) {
            return StorageContent.STORAGE_SYSTEM_L6.get();
        }
        return StorageContent.STORAGE_SYSTEM_L4.get();
    }

    private static EcoEnergyCellBlock energyCellBlockForTier(EcoTierSpec tier) {
        if (tier.level() >= NETiers.L9.get().level()) {
            return StorageContent.ENERGY_CELL_L9.get();
        }
        if (tier.level() >= NETiers.L6.get().level()) {
            return StorageContent.ENERGY_CELL_L6.get();
        }
        return StorageContent.ENERGY_CELL_L4.get();
    }

    private static int tierDisplayNumber(EcoTierSpec tier) {
        return switch (tier.level()) {
            case 1 -> 4;
            case 2 -> 6;
            default -> 9;
        };
    }
}
