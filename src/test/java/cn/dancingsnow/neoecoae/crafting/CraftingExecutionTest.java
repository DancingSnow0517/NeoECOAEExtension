package cn.dancingsnow.neoecoae.crafting;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import appeng.api.config.Actionable;
import appeng.api.config.PowerMultiplier;
import appeng.api.networking.energy.IEnergyService;
import appeng.api.networking.security.IActionSource;
import appeng.api.networking.ticking.TickRateModulation;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.api.storage.MEStorage;
import cn.dancingsnow.neoecoae.content.core.CoreFluids;
import cn.dancingsnow.neoecoae.recipe.CoolingRecipe;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.fluid.FluidStacksResourceHandler;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import net.neoforged.testframework.junit.EphemeralTestServerProvider;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

@ExtendWith(EphemeralTestServerProvider.class)
final class CraftingExecutionTest {

    @Test
    void coolingControllerRefillsAtomicallyAndRespectsOutputCap(MinecraftServer server) {
        FluidStacksResourceHandler inputTank = new FluidStacksResourceHandler(1, 16_000);
        FluidStacksResourceHandler outputTank = new FluidStacksResourceHandler(1, 500);
        try (Transaction tx = Transaction.openRoot()) {
            inputTank.insert(0, FluidResource.of(CoreFluids.CRYOTHEUM_SOLUTION.get()), 2_000, tx);
            tx.commit();
        }
        CoolingRecipe recipe = CoolingRecipe.builder()
            .input(CoreFluids.CRYOTHEUM_SOLUTION.get(), 100)
            .output(Fluids.WATER, 100)
            .coolant(12_000)
            .maxOverclock(9)
            .build();

        int[] amount = {0};
        int[] maxOc = {-1};
        FluidStack[] fluid = {FluidStack.EMPTY};

        EcoCraftingCoolingController controller = new EcoCraftingCoolingController(new EcoCraftingCoolingController.Host() {
            @Override public int coolantAmount() { return amount[0]; }
            @Override public int coolantMaxOverclock() { return maxOc[0]; }
            @Override public FluidStack currentCoolantFluid() { return fluid[0]; }
            @Override public boolean isLocallyActiveCooling() { return true; }
            @Override public boolean usesTickBasedCoolant() { return false; }
            @Override public void updateLocalCoolantState(int a, int oc, FluidStack f) {
                amount[0] = a; maxOc[0] = oc; fluid[0] = f;
            }
            @Override public FluidStacksResourceHandler inputTank() { return inputTank; }
            @Override public FluidStacksResourceHandler outputTank() { return outputTank; }
            @Override public CoolingRecipe findCoolingRecipe(FluidStack in, FluidStack out) { return recipe; }
        });

        assertTrue(controller.hasVirtualCraftingCoolant());
        controller.tickRefill();
        // Output tank capacity is 500 mB, so only 500 mB input may convert -> 5 * 12,000 = 60,000 coolant
        assertEquals(1_500, inputTank.getAmountAsInt(0));
        assertEquals(500, outputTank.getAmountAsInt(0));
        assertEquals(60_000, amount[0]);
        assertEquals(9, maxOc[0]);

        // Consumption deducts exact coolant and clears fluid when depleted
        assertTrue(controller.tryConsumeLocalCoolant(60_000, 9));
        assertEquals(0, amount[0]);
        assertEquals(-1, maxOc[0]);
        assertTrue(fluid[0].isEmpty());
    }

    @Test
    void craftingThreadConservesItemsAcrossPartialStorageAndReload(MinecraftServer server) {
        EcoCraftingThread thread = new EcoCraftingThread();
        AEItemKey iron = AEItemKey.of(Items.IRON_INGOT);
        AEItemKey stick = AEItemKey.of(Items.STICK);

        long[] storedIron = {0L};
        long[] maxInsertPerCall = {3L};
        double[] energyPool = {10_000.0D};
        int[] startedCount = {0};
        int[] finishedCount = {0};

        MEStorage cappedStorage = new MEStorage() {
            @Override
            public long insert(AEKey what, long amount, Actionable mode, IActionSource source) {
                if (!what.equals(iron)) {
                    return 0L;
                }
                long accepted = Math.min(amount, maxInsertPerCall[0]);
                if (mode == Actionable.MODULATE) {
                    storedIron[0] += accepted;
                }
                return accepted;
            }

            @Override
            public Component getDescription() {
                return Component.literal("test");
            }
        };

        IEnergyService energyService = (IEnergyService) java.lang.reflect.Proxy.newProxyInstance(
            IEnergyService.class.getClassLoader(),
            new Class<?>[] {IEnergyService.class},
            (proxy, method, args) -> {
                if ("extractAEPower".equals(method.getName())) {
                    double req = (Double) args[0];
                    Actionable mode = (Actionable) args[1];
                    double take = Math.min(req, energyPool[0]);
                    if (mode == Actionable.MODULATE) {
                        energyPool[0] -= take;
                    }
                    return take;
                }
                if ("injectPower".equals(method.getName())) {
                    return 0.0D;
                }
                throw new UnsupportedOperationException(method.getName());
            }
        );

        EcoCraftingThread.ExecutionContext ctx = new EcoCraftingThread.ExecutionContext() {
            @Override public @Nullable Level level() { return null; }
            @Override public MEStorage networkStorage() { return cappedStorage; }
            @Override public IEnergyService energyService() { return energyService; }
            @Override public IActionSource actionSource() { return IActionSource.empty(); }
            @Override public boolean isActiveCooling() { return false; }
            @Override public boolean isFullVirtualCraftingMode() { return false; }
            @Override public int effectiveOverclock() { return 9; }
            @Override public int executionOverclock() { return 9; }
            @Override public int powerMultiplier() { return 1; }
            @Override public boolean tryConsumeCoolant(int amount, int requiredOverclock) { return true; }
            @Override public boolean tryStartVirtualLaneTick() { return true; }
            @Override public void onThreadStateChanged() {}
            @Override public void onBatchStarted() { startedCount[0]++; }
            @Override public void onBatchFinished() { finishedCount[0]++; }
        };

        assertTrue(thread.startBatch(
            List.of(new GenericStack(iron, 10L)),
            List.of(new GenericStack(stick, 20L)),
            10L,
            false,
            ctx
        ));
        assertEquals(1, startedCount[0]);
        assertTrue(thread.isBusy());

        // First tick completes progress (OC=9 -> 100/tick) and inserts 3 of 10 into capped storage
        assertEquals(TickRateModulation.SLOWER, thread.tick(ctx, 1));
        assertEquals(3L, storedIron[0]);
        assertTrue(thread.isBusy());
        assertEquals(7L, thread.displayedOutput().amount());

        // Save mid-ejection and reload into a fresh thread to verify zero duplication/loss across restart
        TagValueOutput out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, server.registryAccess());
        thread.save(out);
        EcoCraftingThread reloaded = new EcoCraftingThread();
        reloaded.load(TagValueInput.create(ProblemReporter.DISCARDING, server.registryAccess(), out.buildResult()));
        assertTrue(reloaded.isBusy());
        assertEquals(7L, reloaded.displayedOutput().amount());

        // Finish draining remaining 7 items (3 + 3 + 1)
        assertEquals(TickRateModulation.SLOWER, reloaded.tick(ctx, 1));
        assertEquals(6L, storedIron[0]);
        assertEquals(TickRateModulation.SLOWER, reloaded.tick(ctx, 1));
        assertEquals(9L, storedIron[0]);
        assertEquals(TickRateModulation.SLEEP, reloaded.tick(ctx, 1));
        assertEquals(10L, storedIron[0]);
        assertFalse(reloaded.isBusy());
        assertEquals(1, finishedCount[0]);

        // Verify drainDropsOnBreak returns raw inputs when broken before completion
        EcoCraftingThread brokenMidCraft = new EcoCraftingThread();
        assertTrue(brokenMidCraft.startBatch(
            List.of(new GenericStack(iron, 4L)),
            List.of(new GenericStack(stick, 8L)),
            4L,
            false,
            ctx
        ));
        List<ItemStack> drops = brokenMidCraft.drainDropsOnBreak();
        assertEquals(1, drops.size());
        assertTrue(drops.getFirst().is(Items.STICK));
        assertEquals(8, drops.getFirst().getCount());
        assertFalse(brokenMidCraft.isBusy());
    }
}
