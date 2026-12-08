package cn.dancingsnow.neoecoae.crafting.execution.worker;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

class ECOCraftingJobDecisionsTest {
    @Test
    void readsBothLegacyLayoutsWithoutRewritingThemAndResumesThePagedTail(@TempDir Path world) throws Exception {
        var global = world.resolve("data");
        var oldFlat = global.resolve("neoecoae_crafting_job_lifecycle.dat");
        var namespaced = world.resolve("dimensions/minecraft/overworld/data/neoecoae/crafting_job_lifecycle.dat");
        UUID flatJob = UUID.randomUUID(), old26Job = UUID.randomUUID(), newJob = UUID.randomUUID();
        writeLegacy(oldFlat, flatJob);
        writeLegacy(namespaced, old26Job);
        var oldBytes = Files.readAllBytes(namespaced);
        var journal = new ECOCraftingJobDecisions(global, namespaced);
        assertTrue(journal.contains(flatJob));
        assertTrue(journal.contains(old26Job));
        assertFalse(journal.finish(old26Job, true));
        assertTrue(journal.finish(newJob, false));
        journal.checkpoint();
        journal.close();
        var reopened = new ECOCraftingJobDecisions(global, namespaced);
        assertTrue(reopened.contains(newJob));
        assertArrayEquals(oldBytes, Files.readAllBytes(namespaced));
    }

    private static void writeLegacy(Path file, UUID jobId) throws Exception {
        Files.createDirectories(file.getParent());
        var job = new CompoundTag();
        job.store("id", UUIDUtil.CODEC, jobId);
        job.putBoolean("completed", false);
        var jobs = new ListTag();
        jobs.add(job);
        var data = new CompoundTag();
        data.put("jobs", jobs);
        var root = new CompoundTag();
        root.put("data", data);
        NbtIo.writeCompressed(root, file);
    }
}
