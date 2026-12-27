package cn.dancingsnow.neoecoae.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import cn.dancingsnow.neoecoae.api.math.ExactAmount;
import cn.dancingsnow.neoecoae.block.entity.storage.EcoDriveBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.storage.EcoStorageSystemBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.storage.EcoStorageSystemBlockEntity.HostSnapshot;
import cn.dancingsnow.neoecoae.block.entity.storage.EcoStorageSystemBlockEntity.InfiniteChannelStats;
import cn.dancingsnow.neoecoae.content.storage.StorageContent;
import cn.dancingsnow.neoecoae.ui.kit.EcoPriorityWindow;
import cn.dancingsnow.neoecoae.util.EcoHostFormat;
import com.mojang.serialization.JsonOps;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.testframework.junit.EphemeralTestServerProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

@ExtendWith(EphemeralTestServerProvider.class)
final class StorageHostLogicTest {

    @Test
    void effectiveMountPriorityCombinesHostAndCellOffsetWithSaturation() {
        assertEquals(150, EcoStorageSystemBlockEntity.effectiveMountPriority(100, 50));
        assertEquals(70, EcoStorageSystemBlockEntity.effectiveMountPriority(100, -30));
        assertEquals(Integer.MAX_VALUE, EcoStorageSystemBlockEntity.effectiveMountPriority(Integer.MAX_VALUE - 5, 100));
        assertEquals(Integer.MIN_VALUE, EcoStorageSystemBlockEntity.effectiveMountPriority(Integer.MIN_VALUE + 5, -100));
    }

    @Test
    void driveCellPriorityOffsetPersistsOnInstalledCellStack(MinecraftServer server) {
        EcoDriveBlockEntity drive = new EcoDriveBlockEntity(
            StorageContent.ECO_DRIVE_BE.get(),
            BlockPos.ZERO,
            StorageContent.ECO_DRIVE.get().defaultBlockState()
        );
        ItemStack matrix = new ItemStack(StorageContent.ECO_ITEM_CELL_16M.get());
        drive.setCellStack(matrix);

        assertEquals(0, drive.cellPriorityOffset());
        assertTrue(drive.setCellPriorityOffset(42));
        assertEquals(42, drive.cellPriorityOffset());
        assertEquals(42, StorageContent.ECO_ITEM_CELL_16M.get().openCell(drive.cellStack(), null).priority());

        assertTrue(drive.setCellPriorityOffset(-15));
        assertEquals(-15, drive.cellPriorityOffset());
    }

    @Test
    void hostSnapshotCodecRoundTripsNormalAndInfiniteStatsCleanly(MinecraftServer server) {
        var ops = server.registryAccess().createSerializationContext(JsonOps.INSTANCE);

        HostSnapshot normal = new HostSnapshot(500_000.0D, 1_000_000.0D, 64.0D, false, ExactAmount.ZERO, List.of());
        var encodedNormal = HostSnapshot.CODEC.encodeStart(ops, normal).getOrThrow();
        assertEquals(normal, HostSnapshot.CODEC.parse(ops, encodedNormal).getOrThrow());

        ExactAmount hugeBytes = ExactAmount.parseDecimal("98765432109876543210");
        HostSnapshot infinite = new HostSnapshot(
            500_000.0D,
            1_000_000.0D,
            512.0D,
            true,
            hugeBytes,
            List.of(new InfiniteChannelStats(StorageContent.CELL_TYPE_ITEM.getId(), 42L, hugeBytes))
        );
        var encodedInfinite = HostSnapshot.CODEC.encodeStart(ops, infinite).getOrThrow();
        assertEquals(infinite, HostSnapshot.CODEC.parse(ops, encodedInfinite).getOrThrow());
    }

    @Test
    void priorityParserAndHostFormatHandleBoundaryInputs() {
        assertNull(EcoPriorityWindow.parseIntOrNull(""));
        assertNull(EcoPriorityWindow.parseIntOrNull("-"));
        assertNull(EcoPriorityWindow.parseIntOrNull("+"));
        assertNull(EcoPriorityWindow.parseIntOrNull("999999999999"));
        assertEquals(0, EcoPriorityWindow.parseIntOrNull("0"));
        assertEquals(-250, EcoPriorityWindow.parseIntOrNull("-250"));
        assertEquals(1024, EcoPriorityWindow.parseIntOrNull("+1024"));

        assertEquals("0", EcoHostFormat.compactAmount(0L));
        assertEquals("1.50K", EcoHostFormat.compactAmount(1_500L));
        assertEquals("16.8M", EcoHostFormat.compactAmount(16_777_216L));
        assertEquals("∞", EcoHostFormat.compactAmount(-1L));
        assertEquals("50.0%", EcoHostFormat.percent(0.5D));
        assertEquals("+25", EcoHostFormat.signedOffset(25));
        assertEquals("-10", EcoHostFormat.signedOffset(-10));
        assertEquals("0", EcoHostFormat.signedOffset(0));
    }
}
