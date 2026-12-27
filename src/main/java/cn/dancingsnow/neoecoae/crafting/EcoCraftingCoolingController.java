package cn.dancingsnow.neoecoae.crafting;

import cn.dancingsnow.neoecoae.content.core.CoreFluids;
import cn.dancingsnow.neoecoae.recipe.CoolingRecipe;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.fluid.FluidStacksResourceHandler;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import org.jspecify.annotations.Nullable;

/**
 * Manages internal coolant buffering, atomic hatch conversion via {@link CoolingRecipe}, and
 * coolant consumption for an ECO Crafting Subsystem host.
 */
public final class EcoCraftingCoolingController {
    public static final int MAX_COOLANT = 1_000_000;
    public static final int VIRTUAL_COOLANT_PER_LANE_TICK = 10_000;
    public static final int NORMAL_COOLANT_PER_CRAFT = 5;

    public interface Host {
        int coolantAmount();

        int coolantMaxOverclock();

        FluidStack currentCoolantFluid();

        boolean isLocallyActiveCooling();

        boolean usesTickBasedCoolant();

        void updateLocalCoolantState(int amount, int maxOverclock, FluidStack fluid);

        @Nullable FluidStacksResourceHandler inputTank();

        @Nullable FluidStacksResourceHandler outputTank();

        @Nullable CoolingRecipe findCoolingRecipe(FluidStack input, FluidStack output);
    }

    private final Host host;

    public EcoCraftingCoolingController(Host host) {
        this.host = host;
    }

    /**
     * Refills the controller's internal coolant buffer from the input hatch while idle or active.
     *
     * @return {@code true} if additional refill work remains on the next tick
     */
    public boolean tickRefill() {
        if (host.coolantAmount() >= MAX_COOLANT) {
            return false;
        }
        CoolingRecipe recipe = resolveRecipe();
        if (recipe == null || !canRefillWith(recipe.maxOverclock())) {
            return false;
        }
        int gained = refillCoolant(recipe, MAX_COOLANT - host.coolantAmount());
        return gained > 0 && host.coolantAmount() < MAX_COOLANT;
    }

    public boolean tryConsumeLocalCoolant(int amount, int requiredOverclock) {
        if (amount <= 0) {
            return true;
        }
        if (!ensureCoolantAvailable(amount, requiredOverclock)) {
            return false;
        }
        int current = host.coolantAmount();
        if (current < amount || (requiredOverclock > 0 && host.coolantMaxOverclock() < requiredOverclock)) {
            return false;
        }
        int remaining = current - amount;
        host.updateLocalCoolantState(
            remaining,
            remaining == 0 ? -1 : host.coolantMaxOverclock(),
            remaining == 0 ? FluidStack.EMPTY : host.currentCoolantFluid()
        );
        return true;
    }

    public int getLocalAvailableCoolant(int requested, int requiredOverclock) {
        if (requested <= 0 || !ensureCoolantAvailable(requested, requiredOverclock)) {
            return 0;
        }
        if (requiredOverclock > 0 && host.coolantMaxOverclock() < requiredOverclock) {
            return 0;
        }
        return Math.min(requested, host.coolantAmount());
    }

    public int getLocalCraftingCoolantCraftLimit(int coolantPerCraft, int requiredOverclock, int requestedCrafts) {
        if (!host.isLocallyActiveCooling() || requestedCrafts <= 0) {
            return Math.max(0, requestedCrafts);
        }
        if (host.usesTickBasedCoolant()) {
            return ensureCoolantAvailable(1, requiredOverclock) ? requestedCrafts : 0;
        }
        if (coolantPerCraft <= 0) {
            return Math.max(0, requestedCrafts);
        }
        int desired = (int) Math.min(MAX_COOLANT, (long) coolantPerCraft * requestedCrafts);
        ensureCoolantAvailable(desired, requiredOverclock);
        if (requiredOverclock > 0 && host.coolantMaxOverclock() < requiredOverclock) {
            return 0;
        }
        return Math.min(requestedCrafts, host.coolantAmount() / coolantPerCraft);
    }

    public int getCurrentCoolingMaxOverclock() {
        if (host.coolantAmount() > 0 && host.coolantMaxOverclock() >= 0) {
            return host.coolantMaxOverclock();
        }
        CoolingRecipe recipe = resolveRecipe();
        return recipe == null ? -1 : recipe.maxOverclock();
    }

    public boolean hasVirtualCraftingCoolant() {
        FluidStack fluid = host.coolantAmount() > 0
            ? host.currentCoolantFluid()
            : currentInputFluid();
        return isVirtualCraftingCoolant(fluid);
    }

    public static boolean isVirtualCraftingCoolant(FluidStack fluid) {
        if (fluid.isEmpty()) {
            return false;
        }
        return fluid.is(CoreFluids.CRYOTHEUM_SOLUTION.get());
    }

    private FluidStack currentInputFluid() {
        FluidStacksResourceHandler tank = host.inputTank();
        if (tank == null || tank.size() <= 0) {
            return FluidStack.EMPTY;
        }
        int amount = tank.getAmountAsInt(0);
        FluidResource resource = tank.getResource(0);
        return amount > 0 && !resource.isEmpty() ? resource.toStack(amount) : FluidStack.EMPTY;
    }

    private FluidStack currentOutputFluid() {
        FluidStacksResourceHandler tank = host.outputTank();
        if (tank == null || tank.size() <= 0) {
            return FluidStack.EMPTY;
        }
        int amount = tank.getAmountAsInt(0);
        FluidResource resource = tank.getResource(0);
        return amount > 0 && !resource.isEmpty() ? resource.toStack(amount) : FluidStack.EMPTY;
    }

    private @Nullable CoolingRecipe resolveRecipe() {
        FluidStack input = currentInputFluid();
        if (input.isEmpty()) {
            return null;
        }
        if (host.outputTank() == null) {
            return null;
        }
        return host.findCoolingRecipe(input, currentOutputFluid());
    }

    private boolean canRefillWith(int maxOverclock) {
        if (host.coolantAmount() <= 0) {
            return true;
        }
        if (host.coolantMaxOverclock() != maxOverclock) {
            return false;
        }
        FluidStack input = currentInputFluid();
        return !input.isEmpty() && FluidStack.isSameFluidSameComponents(host.currentCoolantFluid(), input);
    }

    private boolean ensureCoolantAvailable(int requiredCoolant, int requiredOverclock) {
        if (requiredCoolant > 0 && host.usesTickBasedCoolant() && !hasVirtualCraftingCoolant()) {
            return false;
        }
        if (!host.isLocallyActiveCooling() || requiredCoolant <= 0) {
            return true;
        }
        if (host.coolantAmount() >= requiredCoolant
            && (requiredOverclock <= 0 || host.coolantMaxOverclock() >= requiredOverclock)) {
            return true;
        }
        CoolingRecipe recipe = resolveRecipe();
        if (recipe == null || !canRefillWith(recipe.maxOverclock())
            || (requiredOverclock > 0 && recipe.maxOverclock() < requiredOverclock)) {
            return false;
        }
        int target = Math.min(MAX_COOLANT, Math.max(requiredCoolant, host.coolantAmount()));
        refillCoolant(recipe, target - host.coolantAmount());
        return host.coolantAmount() >= requiredCoolant
            && (requiredOverclock <= 0 || host.coolantMaxOverclock() >= requiredOverclock);
    }

    private int refillCoolant(CoolingRecipe recipe, int deficit) {
        FluidStacksResourceHandler inputTank = host.inputTank();
        FluidStacksResourceHandler outputTank = host.outputTank();
        if (inputTank == null || outputTank == null || deficit <= 0) {
            return 0;
        }
        int inputAmount = recipe.inputAmount();
        int coolantPerBatch = recipe.coolant();
        if (inputAmount <= 0 || coolantPerBatch <= 0) {
            return 0;
        }

        FluidResource inResource = inputTank.getResource(0);
        int storedInput = inputTank.getAmountAsInt(0);
        if (inResource.isEmpty() || storedInput <= 0) {
            return 0;
        }

        long requiredInput = ((long) deficit * inputAmount + coolantPerBatch - 1L) / coolantPerBatch;
        long drainAmount = Math.min(requiredInput, storedInput);
        drainAmount = Math.min(drainAmount, maxDrainByOutput(recipe, outputTank));
        if (drainAmount <= 0) {
            return 0;
        }

        int drained;
        try (Transaction tx = Transaction.openRoot()) {
            drained = inputTank.extract(0, inResource, (int) Math.min(Integer.MAX_VALUE, drainAmount), tx);
            if (drained <= 0) {
                return 0;
            }
            FluidStack outputStack = recipe.createOutput();
            if (!outputStack.isEmpty() && recipe.outputAmount() > 0) {
                int outAmount = (int) ((long) drained * recipe.outputAmount() / inputAmount);
                if (outAmount > 0) {
                    int inserted = outputTank.insert(0, FluidResource.of(outputStack), outAmount, tx);
                    if (inserted < outAmount) {
                        return 0;
                    }
                }
            }
            tx.commit();
        }

        int coolantGain = (int) ((long) drained * coolantPerBatch / inputAmount);
        if (coolantGain <= 0) {
            return 0;
        }
        host.updateLocalCoolantState(
            Math.min(MAX_COOLANT, host.coolantAmount() + coolantGain),
            recipe.maxOverclock(),
            inResource.toStack(1)
        );
        return coolantGain;
    }

    private static long maxDrainByOutput(CoolingRecipe recipe, FluidStacksResourceHandler outputTank) {
        FluidStack output = recipe.createOutput();
        if (output.isEmpty() || recipe.outputAmount() <= 0) {
            return Long.MAX_VALUE;
        }
        FluidResource existing = outputTank.getResource(0);
        int existingAmount = outputTank.getAmountAsInt(0);
        if (existingAmount > 0 && !existing.isEmpty() && !existing.matches(output)) {
            return 0L;
        }
        int capacity = outputTank.getCapacityAsInt(0, FluidResource.of(output));
        long space = Math.max(0L, (long) capacity - existingAmount);
        return space * recipe.inputAmount() / recipe.outputAmount();
    }
}
