package cn.dancingsnow.neoecoae.crafting;

import appeng.api.config.Actionable;
import appeng.api.config.PowerMultiplier;
import appeng.api.crafting.IPatternDetails;
import appeng.api.networking.energy.IEnergyService;
import appeng.api.networking.security.IActionSource;
import appeng.api.networking.ticking.TickRateModulation;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.MEStorage;
import appeng.blockentity.crafting.IMolecularAssemblerSupportedPattern;
import appeng.menu.AutoCraftingMenu;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.NonNullList;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

/**
 * Single physical execution lane inside an ECO FX Crafting Worker.
 *
 * <p>Holds one in-flight crafting batch at a time with lossless pending-output ledger retention:
 * partial ME storage inserts shrink the persisted ledger immediately so outputs are never
 * duplicated or lost across full-storage retries or chunk reloads.</p>
 */
public final class EcoCraftingThread {
    public static final int MAX_PROGRESS = CraftingCapabilitySnapshot.MAX_PROGRESS;

    public interface ExecutionContext {
        @Nullable Level level();

        @Nullable MEStorage networkStorage();

        @Nullable IEnergyService energyService();

        IActionSource actionSource();

        boolean isActiveCooling();

        boolean isFullVirtualCraftingMode();

        int effectiveOverclock();

        int executionOverclock();

        int powerMultiplier();

        boolean tryConsumeCoolant(int amount, int requiredOverclock);

        boolean tryStartVirtualLaneTick();

        void onThreadStateChanged();

        void onBatchStarted();

        void onBatchFinished();
    }

    public record Snapshot(
        boolean busy,
        int progress,
        int maxProgress,
        long craftCount,
        boolean virtualBatch,
        @Nullable GenericStack displayedOutput,
        boolean outputsReady
    ) {
    }

    private record SavedState(
        boolean busy,
        int progress,
        double progressRemainder,
        long craftCount,
        boolean virtualBatch,
        boolean outputsReady,
        List<GenericStack> pendingOutputs,
        List<GenericStack> pendingInputs,
        Optional<AEItemKey> patternDefinition
    ) {
        static final Codec<SavedState> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.BOOL.fieldOf("busy").forGetter(SavedState::busy),
            Codec.INT.fieldOf("progress").forGetter(SavedState::progress),
            Codec.DOUBLE.optionalFieldOf("progress_remainder", 0.0D).forGetter(SavedState::progressRemainder),
            Codec.LONG.optionalFieldOf("craft_count", 1L).forGetter(SavedState::craftCount),
            Codec.BOOL.optionalFieldOf("virtual_batch", false).forGetter(SavedState::virtualBatch),
            Codec.BOOL.optionalFieldOf("outputs_ready", false).forGetter(SavedState::outputsReady),
            GenericStack.FAULT_TOLERANT_LIST_CODEC.optionalFieldOf("pending_outputs", List.of())
                .forGetter(SavedState::pendingOutputs),
            GenericStack.FAULT_TOLERANT_LIST_CODEC.optionalFieldOf("pending_inputs", List.of())
                .forGetter(SavedState::pendingInputs),
            AEItemKey.CODEC.optionalFieldOf("pattern").forGetter(SavedState::patternDefinition)
        ).apply(instance, SavedState::new));
    }

    private boolean busy;
    private boolean reboot = true;
    private int progress;
    private double progressRemainder;
    private long craftCount = 1L;
    private boolean virtualBatch;
    private boolean outputsReady;
    private @Nullable AEItemKey patternDefinition;
    private final List<GenericStack> pendingOutputs = new ArrayList<>();
    private final List<GenericStack> pendingInputs = new ArrayList<>();
    private final TransientCraftingContainer craftingGrid =
        new TransientCraftingContainer(new AutoCraftingMenu(), 3, 3);

    public boolean isBusy() {
        return busy;
    }

    public boolean isFree() {
        return !busy;
    }

    public long craftCount() {
        return busy ? craftCount : 0L;
    }

    public @Nullable GenericStack displayedOutput() {
        if (!busy || pendingOutputs.isEmpty()) {
            return null;
        }
        return pendingOutputs.getFirst();
    }

    public Snapshot snapshot() {
        return new Snapshot(busy, progress, MAX_PROGRESS, craftCount(), virtualBatch, displayedOutput(), outputsReady);
    }

    public boolean matchesPattern(IPatternDetails pattern) {
        if (!busy) {
            return false;
        }
        if (patternDefinition != null) {
            return patternDefinition.equals(pattern.getDefinition());
        }
        GenericStack displayed = displayedOutput();
        GenericStack primary = pattern.getPrimaryOutput();
        return displayed != null && primary != null && displayed.what().equals(primary.what());
    }

    /**
     * Executes a standard AE2 molecular-assembler pattern push (single craft) using vanilla
     * {@code assemble()} and {@code getRemainingItems()}, charging upfront coolant when active
     * cooling is enabled.
     */
    public boolean pushPattern(
        IMolecularAssemblerSupportedPattern pattern,
        KeyCounter[] inputHolder,
        ExecutionContext ctx
    ) {
        if (busy) {
            return false;
        }
        Level level = ctx.level();
        if (level == null) {
            return false;
        }

        craftingGrid.clearContent();
        pattern.fillCraftingGrid(inputHolder, craftingGrid::setItem);
        var craftInput = craftingGrid.asCraftInput();
        ItemStack result = pattern.assemble(craftInput, level);
        if (result.isEmpty()) {
            craftingGrid.clearContent();
            return false;
        }

        List<GenericStack> outputs = new ArrayList<>();
        addItemStack(outputs, result);
        NonNullList<ItemStack> remaining = pattern.getRemainingItems(craftInput);
        for (ItemStack rem : remaining) {
            addItemStack(outputs, rem);
        }

        List<GenericStack> inputs = new ArrayList<>();
        for (int i = 0; i < craftingGrid.getContainerSize(); i++) {
            addItemStack(inputs, craftingGrid.getItem(i));
        }
        craftingGrid.clearContent();

        if (outputs.isEmpty()) {
            return false;
        }
        return startBatch(pattern.getDefinition(), outputs, inputs, 1L, ctx.isFullVirtualCraftingMode(), ctx);
    }

    /**
     * Admits a pre-validated batch of identical crafts (or virtual batch) into this lane.
     */
    public boolean startBatch(
        List<GenericStack> outputs,
        List<GenericStack> inputs,
        long batchCraftCount,
        boolean virtual,
        ExecutionContext ctx
    ) {
        return startBatch(null, outputs, inputs, batchCraftCount, virtual, ctx);
    }

    /**
     * Admits a pre-validated batch of identical crafts (or virtual batch) into this lane, tagging
     * the originating {@code patternDefinition} for exact per-pattern progress queries.
     */
    public boolean startBatch(
        @Nullable AEItemKey patternDef,
        List<GenericStack> outputs,
        List<GenericStack> inputs,
        long batchCraftCount,
        boolean virtual,
        ExecutionContext ctx
    ) {
        if (busy || outputs.isEmpty() || batchCraftCount <= 0L) {
            return false;
        }
        if (ctx.isActiveCooling() && !virtual) {
            long neededCoolant = (long) EcoCraftingCoolingController.NORMAL_COOLANT_PER_CRAFT * batchCraftCount;
            if (neededCoolant > Integer.MAX_VALUE
                || !ctx.tryConsumeCoolant((int) neededCoolant, ctx.effectiveOverclock())) {
                return false;
            }
        }
        pendingOutputs.clear();
        mergeStacks(outputs, pendingOutputs);
        pendingInputs.clear();
        mergeStacks(inputs, pendingInputs);
        patternDefinition = patternDef;
        craftCount = batchCraftCount;
        virtualBatch = virtual;
        progress = 0;
        progressRemainder = 0.0D;
        outputsReady = false;
        reboot = true;
        busy = true;
        ctx.onBatchStarted();
        ctx.onThreadStateChanged();
        return true;
    }

    public TickRateModulation tick(ExecutionContext ctx, int ticksSinceLastCall) {
        if (!busy) {
            progress = 0;
            progressRemainder = 0.0D;
            return TickRateModulation.SLEEP;
        }
        if (reboot) {
            ticksSinceLastCall = 1;
            reboot = false;
        }
        if (outputsReady) {
            return ejectOutputs(ctx);
        }

        if (virtualBatch && ctx.isFullVirtualCraftingMode()) {
            if (!ctx.tryStartVirtualLaneTick()) {
                return TickRateModulation.SLOWER;
            }
            progress = MAX_PROGRESS;
            outputsReady = true;
            ctx.onThreadStateChanged();
            return ejectOutputs(ctx);
        }

        int bonusPerTick = CraftingCapabilitySnapshot.progressPerTick(ctx.executionOverclock());
        int remainingProgress = MAX_PROGRESS - progress;
        int requested = (int) Math.min(remainingProgress, (long) Math.max(1, ticksSinceLastCall) * bonusPerTick);
        int progressed = consumeEnergyForProgress(ctx, requested);
        if (progressed <= 0) {
            return TickRateModulation.SLOWER;
        }
        progress += progressed;
        if (progress >= MAX_PROGRESS) {
            outputsReady = true;
            ctx.onThreadStateChanged();
            return ejectOutputs(ctx);
        }
        ctx.onThreadStateChanged();
        return TickRateModulation.URGENT;
    }

    /**
     * Retries pending output delivery even while the controller multiblock is unformed/disbanded.
     */
    public TickRateModulation tickOutputOnly(ExecutionContext ctx) {
        if (!busy || !outputsReady) {
            return TickRateModulation.SLEEP;
        }
        return ejectOutputs(ctx);
    }

    /**
     * Collects all currently held items (produced outputs if ready, otherwise raw inputs) for safe
     * world drops when a worker block is mined mid-craft.
     */
    public List<ItemStack> drainDropsOnBreak() {
        if (!busy) {
            return List.of();
        }
        List<GenericStack> source = outputsReady ? pendingOutputs : pendingInputs;
        List<ItemStack> drops = new ArrayList<>();
        for (GenericStack gs : source) {
            if (gs.what() instanceof AEItemKey itemKey && gs.amount() > 0L) {
                long remaining = gs.amount();
                int maxStack = Math.max(1, itemKey.getMaxStackSize());
                while (remaining > 0L) {
                    int chunk = (int) Math.min(maxStack, remaining);
                    drops.add(itemKey.toStack(chunk));
                    remaining -= chunk;
                }
            }
        }
        clearInternal();
        return drops;
    }

    private int consumeEnergyForProgress(ExecutionContext ctx, int requestedProgress) {
        if (requestedProgress <= 0) {
            return 0;
        }
        IEnergyService energy = ctx.energyService();
        if (energy == null) {
            return 0;
        }
        double powerPerProgress = Math.max(1.0D, (double) Math.max(1, ctx.powerMultiplier()) * Math.max(1L, craftCount));
        double safeRem = Double.isFinite(progressRemainder) && progressRemainder >= 0.0D && progressRemainder < 1.0D
            ? progressRemainder
            : 0.0D;
        double requestedPower = Math.max(0.0D, requestedProgress - safeRem) * powerPerProgress;
        if (!Double.isFinite(requestedPower) || requestedPower <= 0.0D) {
            return 0;
        }
        double extracted = energy.extractAEPower(requestedPower, Actionable.MODULATE, PowerMultiplier.CONFIG);
        if (!Double.isFinite(extracted) || extracted <= 0.0D) {
            return 0;
        }
        double funded = Math.min(requestedProgress, safeRem + extracted / powerPerProgress);
        int completed = (int) Math.min(requestedProgress, Math.floor(funded + 1.0E-9D));
        progressRemainder = completed >= requestedProgress
            ? 0.0D
            : Math.max(0.0D, Math.min(Math.nextDown(1.0D), funded - completed));
        return completed;
    }

    private TickRateModulation ejectOutputs(ExecutionContext ctx) {
        MEStorage storage = ctx.networkStorage();
        if (storage == null) {
            return TickRateModulation.SLOWER;
        }
        boolean mutated = false;
        for (int i = 0; i < pendingOutputs.size(); ) {
            GenericStack entry = pendingOutputs.get(i);
            if (entry.amount() <= 0L) {
                pendingOutputs.remove(i);
                mutated = true;
                continue;
            }
            long inserted = storage.insert(entry.what(), entry.amount(), Actionable.MODULATE, ctx.actionSource());
            if (inserted < 0L || inserted > entry.amount()) {
                throw new IllegalStateException("Invalid MEStorage insert result: " + inserted + " / " + entry.amount());
            }
            if (inserted > 0L) {
                mutated = true;
                long left = entry.amount() - inserted;
                if (left <= 0L) {
                    pendingOutputs.remove(i);
                    continue;
                } else {
                    pendingOutputs.set(i, new GenericStack(entry.what(), left));
                }
            }
            i++;
        }

        if (pendingOutputs.isEmpty()) {
            clearInternal();
            ctx.onBatchFinished();
            ctx.onThreadStateChanged();
            return TickRateModulation.SLEEP;
        }
        if (mutated) {
            ctx.onThreadStateChanged();
        }
        return TickRateModulation.SLOWER;
    }

    private void clearInternal() {
        busy = false;
        progress = 0;
        progressRemainder = 0.0D;
        craftCount = 1L;
        virtualBatch = false;
        outputsReady = false;
        patternDefinition = null;
        pendingOutputs.clear();
        pendingInputs.clear();
    }

    public void save(ValueOutput out) {
        if (!busy) {
            return;
        }
        out.store(
            "crafting_thread",
            SavedState.CODEC,
            new SavedState(
                busy,
                progress,
                progressRemainder,
                craftCount,
                virtualBatch,
                outputsReady,
                List.copyOf(pendingOutputs),
                List.copyOf(pendingInputs),
                Optional.ofNullable(patternDefinition)
            )
        );
    }

    public void load(ValueInput in) {
        clearInternal();
        in.read("crafting_thread", SavedState.CODEC).ifPresent(state -> {
            if (!state.busy()) {
                return;
            }
            busy = true;
            reboot = true;
            progress = Math.clamp(state.progress(), 0, MAX_PROGRESS);
            progressRemainder = Double.isFinite(state.progressRemainder())
                ? Math.clamp(state.progressRemainder(), 0.0D, Math.nextDown(1.0D))
                : 0.0D;
            craftCount = Math.max(1L, state.craftCount());
            virtualBatch = state.virtualBatch();
            outputsReady = state.outputsReady();
            patternDefinition = state.patternDefinition().orElse(null);
            mergeStacks(state.pendingOutputs(), pendingOutputs);
            mergeStacks(state.pendingInputs(), pendingInputs);
            if (pendingOutputs.isEmpty()) {
                clearInternal();
            }
        });
    }

    private static void addItemStack(List<GenericStack> list, ItemStack stack) {
        if (stack.isEmpty()) {
            return;
        }
        GenericStack gs = GenericStack.fromItemStack(stack);
        if (gs != null && gs.amount() > 0L) {
            mergeSingle(list, gs.what(), gs.amount());
        }
    }

    private static void mergeStacks(List<GenericStack> source, List<GenericStack> target) {
        for (GenericStack gs : source) {
            if (gs != null && gs.amount() > 0L) {
                mergeSingle(target, gs.what(), gs.amount());
            }
        }
    }

    private static void mergeSingle(List<GenericStack> target, AEKey key, long amount) {
        for (int i = 0; i < target.size(); i++) {
            GenericStack existing = target.get(i);
            if (existing.what().equals(key)) {
                target.set(i, new GenericStack(key, CraftingCapabilitySnapshot.saturatingAdd(existing.amount(), amount)));
                return;
            }
        }
        target.add(new GenericStack(key, amount));
    }
}
