package cn.dancingsnow.neoecoae.blocks.entity.crafting;

import appeng.api.networking.ticking.TickRateModulation;
import cn.dancingsnow.neoecoae.all.NERecipeTypes;
import cn.dancingsnow.neoecoae.api.me.cooling.ECOVirtualCraftingCoolantRegistry;
import cn.dancingsnow.neoecoae.recipe.CoolingRecipe;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.fluid.FluidUtil;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import org.jetbrains.annotations.Nullable;

/** Handles local coolant storage, recipe evaluation and coolant consumption for a crafting host. */
final class ECOCraftingCoolingController {
    private static final int MAX_COOLANT = ECOCraftingSystemBlockEntity.MAX_COOLANT;
    private static final int VIRTUAL_COOLANT_PER_LANE_TICK = 10_000;
    private static final int MAX_OVERCLOCK_TIMES = ECOCraftingSystemBlockEntity.MAX_OVERCLOCK_TIMES;

    private final ECOCraftingSystemBlockEntity host;

    ECOCraftingCoolingController(ECOCraftingSystemBlockEntity host) {
        this.host = host;
    }

    TickRateModulation tick() {
        // Stock the internal buffer even while idle, without FX cores, or with cooling disabled.
        if (host.getCoolant() >= MAX_COOLANT) {
            return TickRateModulation.IDLE;
        }
        CoolingRecipe recipe = getCoolingRecipe();
        if (recipe == null || !canRefillWith(recipe.maxOverclock())) {
            return TickRateModulation.IDLE;
        }

        int targetCoolant = MAX_COOLANT;
        if (targetCoolant <= host.getCoolant()) {
            return TickRateModulation.IDLE;
        }
        int refillAmount = refillCoolant(recipe, targetCoolant - host.getCoolant());
        if (refillAmount <= 0) {
            return TickRateModulation.IDLE;
        }
        return host.getCoolant() < targetCoolant ? TickRateModulation.URGENT : TickRateModulation.IDLE;
    }

    boolean tryConsumeLocalCoolant(int amount, int requiredOverclock) {
        if (amount <= 0) {
            return true;
        }
        if (!ensureCoolantAvailable(amount, requiredOverclock)) {
            return false;
        }
        int coolant = host.getCoolant();
        if (coolant < amount || requiredOverclock > 0 && host.getCoolantMaxOverclock() < requiredOverclock) {
            return false;
        }
        int remaining = coolant - amount;
        host.updateLocalCoolantState(
            remaining,
            remaining == 0 ? -1 : host.getCoolantMaxOverclock(),
            remaining == 0 ? FluidStack.EMPTY : host.getCurrentCoolantFluid()
        );
        return true;
    }

    int getLocalAvailableCoolant(int requested, int requiredOverclock) {
        if (requested <= 0 || !ensureCoolantAvailable(requested, requiredOverclock)) {
            return 0;
        }
        if (requiredOverclock > 0 && host.getCoolantMaxOverclock() < requiredOverclock) {
            return 0;
        }
        return Math.min(requested, host.getCoolant());
    }

    boolean tryConsumeVirtualLaneCoolant() {
        return !host.isActiveCooling() || host.tryConsumeCoolant(
            VIRTUAL_COOLANT_PER_LANE_TICK, MAX_OVERCLOCK_TIMES);
    }

    int getLocalCraftingCoolantCraftLimit(int coolantPerCraft, int requiredOverclock, int requestedCrafts) {
        if (!host.isLocallyActiveCooling() || requestedCrafts <= 0) {
            return Math.max(0, requestedCrafts);
        }
        if (host.usesTickBasedCoolant()) {
            return ensureCoolantAvailable(1, requiredOverclock) ? requestedCrafts : 0;
        }
        if (coolantPerCraft <= 0) {
            return Math.max(0, requestedCrafts);
        }
        int desiredCoolant = (int) Math.min(MAX_COOLANT, (long) coolantPerCraft * requestedCrafts);
        ensureCoolantAvailable(desiredCoolant, requiredOverclock);
        if (requiredOverclock > 0 && host.getCoolantMaxOverclock() < requiredOverclock) {
            return 0;
        }
        return Math.min(requestedCrafts, host.getCoolant() / coolantPerCraft);
    }

    int getCurrentCoolingMaxOverclock() {
        if (host.getCoolant() > 0 && host.getCoolantMaxOverclock() >= 0) {
            return host.getCoolantMaxOverclock();
        }
        CoolingRecipe recipe = getCoolingRecipe();
        return recipe == null ? -1 : recipe.maxOverclock();
    }

    /** Read-only: a different buffered coolant cannot be replaced until ordinary crafting empties it. */
    boolean hasVirtualCraftingCoolant() {
        FluidStack fluid = host.getCoolant() > 0 ? host.getCurrentCoolantFluid()
            : host.getCluster() == null || host.getCluster().getInputHatch() == null
                ? FluidStack.EMPTY : FluidUtil.getStack(host.getCluster().getInputHatch().getInternalFluidHandler(), 0);
        return ECOVirtualCraftingCoolantRegistry.isAllowed(fluid);
    }

    @Nullable
    CoolingRecipe getCoolingRecipe() {
        if (host.getCluster() == null
            || host.getCluster().getInputHatch() == null
            || host.getCluster().getOutputHatch() == null
            || host.getLevel() == null) {
            return null;
        }
        var input = FluidUtil.getStack(host.getCluster().getInputHatch().getInternalFluidHandler(), 0);
        if (input.isEmpty()) {
            return null;
        }
        var output = FluidUtil.getStack(host.getCluster().getOutputHatch().getInternalFluidHandler(), 0);
        var holder = appeng.crafting.RecipeAccess.getRecipeFor(
            host.getLevel(),
            NERecipeTypes.COOLING.get(),
            new CoolingRecipe.Input(input, output)
        );
        return holder == null ? null : holder.value();
    }

    private boolean canRefillWith(int maxOverclock) {
        return host.getCoolant() <= 0
            || host.getCoolantMaxOverclock() == maxOverclock
                && host.getCluster() != null
                && host.getCluster().getInputHatch() != null
                && host.getCluster().getInputHatch().getInternalFluidHandler().getResource(0)
                    .matches(host.getCurrentCoolantFluid());
    }

    private boolean ensureCoolantAvailable(int requiredCoolant, int requiredOverclock) {
        // Tier alone is insufficient; integrations must explicitly allow custom virtual coolants.
        if (requiredCoolant > 0 && host.usesTickBasedCoolant() && !hasVirtualCraftingCoolant()) {
            return false;
        }
        if (!host.isLocallyActiveCooling() || requiredCoolant <= 0) {
            return true;
        }
        if (host.getCoolant() >= requiredCoolant
            && (requiredOverclock <= 0 || host.getCoolantMaxOverclock() >= requiredOverclock)) {
            return true;
        }
        CoolingRecipe recipe = getCoolingRecipe();
        if (recipe == null || !canRefillWith(recipe.maxOverclock())
            || requiredOverclock > 0 && recipe.maxOverclock() < requiredOverclock) {
            return false;
        }
        int targetCoolant = Math.min(MAX_COOLANT, Math.max(requiredCoolant, host.getCoolant()));
        refillCoolant(recipe, targetCoolant - host.getCoolant());
        return host.getCoolant() >= requiredCoolant
            && (requiredOverclock <= 0 || host.getCoolantMaxOverclock() >= requiredOverclock);
    }

    private int refillCoolant(CoolingRecipe recipe, int deficit) {
        if (host.getCluster() == null
            || host.getCluster().getInputHatch() == null
            || host.getCluster().getOutputHatch() == null) {
            return 0;
        }
        var inputHatch = host.getCluster().getInputHatch().getInternalFluidHandler();
        var outputHatch = host.getCluster().getOutputHatch().getInternalFluidHandler();
        int inputAmount = recipe.inputAmount();
        if (deficit <= 0 || inputAmount <= 0 || recipe.coolant() <= 0) {
            return 0;
        }

        long requiredInput = ((long) deficit * inputAmount + recipe.coolant() - 1L) / recipe.coolant();
        FluidStack output = recipe.output();
        long drainAmount = Math.min(requiredInput, inputHatch.getAmountAsInt(0));
        drainAmount = Math.min(drainAmount, getMaxDrainByOutput(inputAmount, output, outputHatch));
        if (drainAmount <= 0) return 0;
        int coolantGain = (int) Math.min(MAX_COOLANT - host.getCoolant(), drainAmount * recipe.coolant() / inputAmount);
        if (coolantGain <= 0) return 0;

        var coolant = inputHatch.getResource(0);
        int outputAmount = Math.toIntExact(drainAmount * output.getAmount() / inputAmount);
        try (var transaction = Transaction.openRoot()) {
            if (inputHatch.extract(coolant, (int) drainAmount, transaction) != drainAmount) return 0;
            if (outputAmount > 0 && outputHatch.insert(FluidResource.of(output), outputAmount, transaction) != outputAmount) return 0;
            transaction.commit();
        }
        host.updateLocalCoolantState(
            host.getCoolant() + coolantGain,
            recipe.maxOverclock(),
            coolant.toStack(1)
        );
        return coolantGain;
    }

    private long getMaxDrainByOutput(int inputAmount, FluidStack output, ResourceHandler<FluidResource> outputHatch) {
        if (output.isEmpty()) {
            return Long.MAX_VALUE;
        }
        var stored = outputHatch.getResource(0);
        if (!stored.isEmpty() && !stored.matches(output)) {
            return 0;
        }
        long outputSpace = outputHatch.getCapacityAsInt(0, FluidResource.of(output)) - outputHatch.getAmountAsLong(0);
        return Math.max(0, outputSpace) * inputAmount / output.getAmount();
    }
}
