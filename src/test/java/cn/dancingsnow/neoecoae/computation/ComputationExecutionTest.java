package cn.dancingsnow.neoecoae.computation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import appeng.api.config.Actionable;
import appeng.api.config.CpuSelectionMode;
import appeng.api.networking.IGrid;
import appeng.api.networking.crafting.ICraftingPlan;
import appeng.api.networking.crafting.ICraftingRequester;
import appeng.api.networking.crafting.ICraftingSubmitResult;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;
import appeng.crafting.CraftingPlan;
import appeng.crafting.execution.CraftingSubmitResult;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.neoforged.testframework.junit.EphemeralTestServerProvider;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

@ExtendWith(EphemeralTestServerProvider.class)
final class ComputationExecutionTest {

    @Test
    void placeholderAndActiveCpuStorageAccounting(MinecraftServer server) {
        FakeHost host = new FakeHost(server.overworld(), 10_000L, 32);
        AEItemKey iron = AEItemKey.of(Items.IRON_INGOT);
        ICraftingPlan plan = new CraftingPlan(
            new GenericStack(iron, 64L),
            4_000L,
            false,
            false,
            new KeyCounter(),
            new KeyCounter(),
            new KeyCounter(),
            Map.of()
        );

        EcoCraftingCpu placeholder = EcoCraftingCpu.placeholder(host);
        assertTrue(placeholder.isPlaceholder());
        assertFalse(placeholder.isBusy());
        assertNull(placeholder.getJobStatus());
        assertEquals(10_000L, placeholder.getAvailableStorage());
        assertEquals(32, placeholder.getCoProcessors());

        EcoCraftingCpu active = new EcoCraftingCpu(host, plan);
        assertFalse(active.isPlaceholder());
        assertEquals(10_000L, active.getAvailableStorage());

        host.register(plan);
        assertEquals(4_000L, active.getAvailableStorage());
        assertEquals(6_000L, placeholder.getAvailableStorage());

        ICraftingPlan secondPlan = new CraftingPlan(
            new GenericStack(iron, 32L),
            2_500L,
            false,
            false,
            new KeyCounter(),
            new KeyCounter(),
            new KeyCounter(),
            Map.of()
        );
        EcoCraftingCpu secondActive = new EcoCraftingCpu(host, secondPlan);
        host.register(secondPlan);
        assertEquals(4_000L, active.getAvailableStorage());
        assertEquals(2_500L, secondActive.getAvailableStorage());
        assertEquals(3_500L, placeholder.getAvailableStorage());
    }

    @Test
    void saveAndLoadRoundTripPreservesPlanInventoryAndSuspendedFlag(MinecraftServer server) {
        FakeHost host = new FakeHost(server.overworld(), 64_000L, 16);
        AEItemKey diamond = AEItemKey.of(Items.DIAMOND);
        AEItemKey stick = AEItemKey.of(Items.STICK);
        ICraftingPlan plan = new CraftingPlan(
            new GenericStack(diamond, 16L),
            8_192L,
            false,
            false,
            new KeyCounter(),
            new KeyCounter(),
            new KeyCounter(),
            Map.of()
        );

        EcoCraftingCpu original = new EcoCraftingCpu(host, plan);
        original.logic().inventory().insert(stick, 32L, Actionable.MODULATE);
        original.logic().setSuspended(true);

        assertTrue(original.isBusy());
        assertEquals(32L, original.logic().getStored(stick));

        TagValueOutput out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, server.registryAccess());
        original.save(out);
        CompoundTag saved = out.buildResult();

        EcoCraftingCpu restored = new EcoCraftingCpu(host, null);
        boolean ok = restored.load(TagValueInput.create(ProblemReporter.DISCARDING, server.registryAccess(), saved));
        assertTrue(ok);
        assertNotNull(restored.plan());
        assertEquals(8_192L, restored.reservedBytes());
        assertEquals(diamond, restored.plan().finalOutput().what());
        assertEquals(16L, restored.plan().finalOutput().amount());
        assertEquals(32L, restored.logic().getStored(stick));
        assertTrue(restored.logic().isSuspended());

        // Owned item collection stays lossless for permanent removal drops
        KeyCounter owned = new KeyCounter();
        restored.logic().collectOwnedItems(owned);
        assertEquals(32L, owned.get(stick));

        // Cancel on gridless host preserves owned items without silently discarding them
        restored.cancelJob();
        assertEquals(1, host.deactivatedCount);
        assertEquals(32L, restored.logic().getStored(stick));
    }

    @Test
    void ae2ComputationMixinsApplyCleanlyToTargetClasses(MinecraftServer server) throws ClassNotFoundException {
        assertNotNull(Class.forName("appeng.me.service.CraftingService"));
        assertNotNull(Class.forName("appeng.menu.me.crafting.CraftingCPUMenu"));
        assertNotNull(Class.forName("appeng.menu.me.crafting.CraftingStatusMenu"));
        assertNotNull(Class.forName("appeng.menu.me.crafting.CraftingStatusMenu$CraftingCpuListEntry"));
    }

    private static final class FakeHost implements EcoCraftingCpuHost {
        private final Level level;
        private final long totalStorage;
        private final int coProcessors;
        private final List<ICraftingPlan> registeredPlans = new ArrayList<>();
        private int deactivatedCount;

        private FakeHost(Level level, long totalStorage, int coProcessors) {
            this.level = level;
            this.totalStorage = totalStorage;
            this.coProcessors = coProcessors;
        }

        private void register(ICraftingPlan plan) {
            registeredPlans.add(plan);
        }

        @Override
        public int hostTierLevel() {
            return 3;
        }

        @Override
        public boolean isCpuHostActive() {
            return true;
        }

        @Override
        public long pooledAvailableStorage() {
            long used = 0L;
            for (ICraftingPlan plan : registeredPlans) {
                used = ComputationCapabilitySnapshot.saturatingAdd(used, Math.max(0L, plan.bytes()));
            }
            return totalStorage - Math.min(totalStorage, used);
        }

        @Override
        public int pooledCoProcessors() {
            return coProcessors;
        }

        @Override
        public CpuSelectionMode cpuSelectionMode() {
            return CpuSelectionMode.ANY;
        }

        @Override
        public Level hostLevel() {
            return level;
        }

        @Override
        public @Nullable IGrid hostGrid() {
            return null;
        }

        @Override
        public IActionSource hostActionSource() {
            return IActionSource.empty();
        }

        @Override
        public boolean isPlanRegistered(ICraftingPlan plan) {
            return registeredPlans.contains(plan);
        }

        @Override
        public void onCpuDeactivated(EcoCraftingCpu cpu) {
            deactivatedCount++;
        }

        @Override
        public void markCpuDirty(EcoCraftingCpu cpu) {
        }

        @Override
        public ICraftingSubmitResult submitJobToHost(
            IGrid grid,
            ICraftingPlan job,
            IActionSource src,
            @Nullable ICraftingRequester requester
        ) {
            return CraftingSubmitResult.CPU_OFFLINE;
        }
    }
}
