package cn.dancingsnow.neoecoae.crafting.execution.batch;

import appeng.api.stacks.AEKey;
import appeng.crafting.inv.ListCraftingInventory;
import cn.dancingsnow.neoecoae.api.me.ECOFastPathFacade;
import cn.dancingsnow.neoecoae.api.me.bigorder.ECOExactInventory;
import cn.dancingsnow.neoecoae.api.me.provider.ECOBatchDispatchContext;
import cn.dancingsnow.neoecoae.api.me.provider.ECOFastPathDispatchProvider;
import cn.dancingsnow.neoecoae.crafting.amount.PlannerAmount;
import java.math.BigInteger;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;
import org.jetbrains.annotations.Nullable;

/** Exact-order transaction; provider admission fixes the quantity before any resource is debited. */
public final class ECOExactBatchPlanner {
    private ECOExactBatchPlanner() {}

    public static @Nullable PreparedBatch prepare(
            ECOFastPathDispatchProvider provider,
            ECOBatchDispatchContext context,
            ECOExactInventory inventory,
            BigInteger requested,
            Map<AEKey, Long> protectedSeeds
    ) {
        return prepare(provider, context, inventory, requested, protectedSeeds, ignored -> {});
    }

    /** Reports the material-limited request before asking the provider for admission. */
    public static @Nullable PreparedBatch prepare(
            ECOFastPathDispatchProvider provider,
            ECOBatchDispatchContext context,
            ECOExactInventory inventory,
            BigInteger requested,
            Map<AEKey, Long> protectedSeeds,
            Consumer<BigInteger> materialAllowance
    ) {
        Map<AEKey, PlannerAmount> exactSeeds = new LinkedHashMap<>();
        protectedSeeds.forEach((key, amount) -> exactSeeds.put(key, PlannerAmount.of(amount)));
        return prepare(provider, context, inventory, PlannerAmount.of(requested), exactSeeds,
                amount -> materialAllowance.accept(amount.toBigInteger()));
    }

    public static @Nullable PreparedBatch prepare(
            ECOFastPathDispatchProvider provider,
            ECOBatchDispatchContext context,
            ECOExactInventory inventory,
            PlannerAmount requested,
            Map<AEKey, PlannerAmount> protectedSeeds,
            Consumer<PlannerAmount> materialAllowance
    ) {
        if (!inventory.isEnabled() || requested.signum() <= 0) {
            return null;
        }

        var available = limitByInventory(context, inventory, requested, protectedSeeds);
        materialAllowance.accept(available);
        if (available.signum() <= 0) {
            return null;
        }

        var admission = provider.eco$prepareExactFastPath(context, available.toBigInteger());
        if (admission == null) {
            return null;
        }

        var admitted = PlannerAmount.of(admission.craftCount());
        if (admitted.compareTo(available) > 0) {
            throw new IllegalArgumentException("Provider exceeded exact allowance");
        }

        return new PreparedBatch(
                inventory,
                admission,
                ECOExactInventory.totalsQuantities(context.inputItems(), admitted),
                ECOExactInventory.totalsQuantities(context.outputs(), admitted),
                ECOExactInventory.totalsQuantities(context.containerItems(), admitted)
        );
    }

    static PlannerAmount limitByInventory(
            ECOBatchDispatchContext context,
            ListCraftingInventory inventory,
            PlannerAmount requested,
            Map<AEKey, PlannerAmount> protectedSeeds
    ) {
        for (var input : context.inputItems()) {
            var stock = ECOExactInventory.quantity(inventory, input.what());
            var seed = protectedSeeds.getOrDefault(input.what(), PlannerAmount.ZERO);
            var available = stock.subtract(seed).max(PlannerAmount.ZERO);
            requested = requested.min(available.divide(PlannerAmount.of(input.amount())));
        }
        return requested;
    }

    public static final class PreparedBatch {
        private final ECOExactInventory inventory;
        private final ECOFastPathDispatchProvider.ExactPreparation admission;
        private final PlannerAmount craftQuantity;
        private final Map<AEKey, PlannerAmount> inputs;
        private final Map<AEKey, PlannerAmount> outputs;
        private final Map<AEKey, PlannerAmount> remainders;
        private boolean submitted;

        private PreparedBatch(ECOExactInventory inventory, ECOFastPathDispatchProvider.ExactPreparation admission,
                Map<AEKey, PlannerAmount> inputs, Map<AEKey, PlannerAmount> outputs, Map<AEKey, PlannerAmount> remainders) {
            this.inventory = inventory;
            this.admission = admission;
            this.craftQuantity = PlannerAmount.of(admission.craftCount());
            this.inputs = inputs;
            this.outputs = outputs;
            this.remainders = remainders;
        }

        public BigInteger craftCount() { return admission.craftCount(); }
        public Map<AEKey, BigInteger> outputs() { return ECOExactInventory.toBigIntegers(outputs); }
        public Map<AEKey, BigInteger> remainders() { return ECOExactInventory.toBigIntegers(remainders); }
        public PlannerAmount craftQuantity() { return craftQuantity; }
        public Map<AEKey, PlannerAmount> outputQuantities() { return outputs; }
        public Map<AEKey, PlannerAmount> remainderQuantities() { return remainders; }

        public boolean submit(ECOFastPathFacade.Reservation energy) {
            if (submitted) throw new IllegalStateException("Exact batch already submitted");
            submitted = true;
            return ECOBatchExecutor.executePreparedQuantities(inventory, java.util.List.of(), inputs, energy,
                    admission.dispatch()::getAsBoolean);
        }
    }
}
