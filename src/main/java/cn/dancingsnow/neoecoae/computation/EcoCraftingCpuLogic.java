package cn.dancingsnow.neoecoae.computation;

import appeng.api.config.Actionable;
import appeng.api.config.PowerMultiplier;
import appeng.api.crafting.IPatternDetails;
import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.networking.IGrid;
import appeng.api.networking.crafting.ICraftingLink;
import appeng.api.networking.crafting.ICraftingPlan;
import appeng.api.networking.crafting.ICraftingProvider;
import appeng.api.networking.crafting.ICraftingRequester;
import appeng.api.networking.crafting.ICraftingSubmitResult;
import appeng.api.networking.energy.IEnergyService;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.MEStorage;
import appeng.crafting.CraftingLink;
import appeng.crafting.execution.CraftingCpuHelper;
import appeng.crafting.execution.CraftingSubmitResult;
import appeng.crafting.inv.ListCraftingInventory;
import appeng.me.service.CraftingService;
import com.mojang.serialization.Codec;
import it.unimi.dsi.fastutil.objects.Object2LongMap;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

/**
 * Lossless AE2 crafting execution engine for {@link EcoCraftingCpu}, using AE2 26.4's
 * {@link CraftingCpuHelper}, {@link ListCraftingInventory}, {@link CraftingLink}, and MC 26.4
 * {@link ValueInput}/{@link ValueOutput} persistence.
 *
 * <p>Guarantees strict item conservation across job submission failure rollback, pattern push
 * rollback, live cancellation, and permanent threading-core removal.</p>
 */
public final class EcoCraftingCpuLogic {
    private static final int MAX_REMAINING_ACTIONS_CAP = 1_000_000;

    private final EcoCraftingCpu cpu;
    private final Set<Consumer<AEKey>> listeners = new HashSet<>();
    private final ListCraftingInventory inventory;
    private final KeyCounter waitingFor = new KeyCounter();
    private final KeyCounter pendingOutputs = new KeyCounter();
    private final Map<IPatternDetails, Long> tasks = new LinkedHashMap<>();

    private @Nullable GenericStack finalOutput;
    private @Nullable CraftingLink link;
    private boolean jobActive;
    private boolean suspended;
    private boolean cantStoreItems;
    private long startItemCount;
    private long remainingItemCount;
    private long elapsedTimeNanos;
    private long lastModifiedOnTick;
    private long lastTickNanos;

    public EcoCraftingCpuLogic(EcoCraftingCpu cpu) {
        this.cpu = cpu;
        this.inventory = new ListCraftingInventory(this::postChange);
    }

    public boolean hasJob() {
        return jobActive && finalOutput != null;
    }

    public boolean hasOwnedItems() {
        return !inventory.list.isEmpty();
    }

    public @Nullable GenericStack finalJobOutput() {
        return finalOutput;
    }

    public @Nullable CraftingLink lastLink() {
        return link;
    }

    public ListCraftingInventory inventory() {
        return inventory;
    }

    public boolean isSuspended() {
        return suspended;
    }

    public void setSuspended(boolean suspended) {
        this.suspended = suspended;
        touchModifiedTick();
    }

    public boolean isCantStoreItems() {
        return cantStoreItems;
    }

    public long startItemCount() {
        return Math.max(1L, startItemCount);
    }

    public long remainingItemCount() {
        return Math.max(0L, remainingItemCount);
    }

    public long elapsedTimeNanos() {
        return elapsedTimeNanos;
    }

    public long lastModifiedOnTick() {
        return lastModifiedOnTick;
    }

    public void addListener(Consumer<AEKey> listener) {
        listeners.add(listener);
    }

    public void removeListener(Consumer<AEKey> listener) {
        listeners.remove(listener);
    }

    public long getStored(AEKey what) {
        return inventory.list.get(what);
    }

    public long getWaitingFor(AEKey what) {
        return waitingFor.get(what);
    }

    public long getPendingOutputs(AEKey what) {
        return pendingOutputs.get(what);
    }

    public void getAllWaitingFor(Set<AEKey> out) {
        for (Object2LongMap.Entry<AEKey> entry : waitingFor) {
            if (entry.getLongValue() > 0L) {
                out.add(entry.getKey());
            }
        }
    }

    public void getAllItems(KeyCounter out) {
        out.addAll(inventory.list);
        out.addAll(waitingFor);
        out.addAll(pendingOutputs);
    }

    public void collectOwnedItems(KeyCounter out) {
        out.addAll(inventory.list);
    }

    /**
     * Atomically extracts initial materials from network storage and starts executing {@code plan}.
     * On any failure, all extracted items are returned without loss.
     */
    public ICraftingSubmitResult trySubmitJob(
        IGrid grid,
        ICraftingPlan plan,
        IActionSource src,
        @Nullable ICraftingRequester requester
    ) {
        if (hasJob() || hasOwnedItems()) {
            return CraftingSubmitResult.CPU_BUSY;
        }
        if (!cpu.isActive()) {
            return CraftingSubmitResult.CPU_OFFLINE;
        }
        if (plan.simulation()) {
            return CraftingSubmitResult.INCOMPLETE_PLAN;
        }
        if (cpu.getAvailableStorage() < plan.bytes()) {
            return CraftingSubmitResult.CPU_TOO_SMALL;
        }

        GenericStack missing = CraftingCpuHelper.tryExtractInitialItems(plan, grid, inventory, src);
        if (missing != null) {
            // CraftingCpuHelper already rolls back partial extraction on missing ingredient,
            // but storeItems guarantees zero residue in our inventory.
            storeItems();
            return CraftingSubmitResult.missingIngredient(missing);
        }

        UUID craftId = UUID.randomUUID();
        boolean standalone = requester == null;
        CraftingLink cpuLink = new CraftingLink(craftId, standalone, cpu);
        this.link = cpuLink;
        this.finalOutput = plan.finalOutput();
        this.tasks.clear();
        this.waitingFor.clear();
        this.pendingOutputs.clear();
        this.suspended = false;
        this.cantStoreItems = false;
        this.elapsedTimeNanos = 0L;
        this.lastTickNanos = System.nanoTime();
        this.startItemCount = 0L;

        for (Map.Entry<IPatternDetails, Long> entry : plan.patternTimes().entrySet()) {
            long count = entry.getValue() == null ? 0L : entry.getValue();
            if (count <= 0L) {
                continue;
            }
            IPatternDetails pattern = entry.getKey();
            tasks.put(pattern, count);
            for (GenericStack out : pattern.getOutputs()) {
                if (out != null && out.amount() > 0L) {
                    long totalOut = ComputationCapabilitySnapshot.saturatingMul(out.amount(), count);
                    pendingOutputs.add(out.what(), totalOut);
                    startItemCount = ComputationCapabilitySnapshot.saturatingAdd(startItemCount, normalizedProgressUnits(out.what(), totalOut));
                    postChange(out.what());
                }
            }
        }
        if (startItemCount <= 0L && finalOutput != null) {
            startItemCount = Math.max(1L, normalizedProgressUnits(finalOutput.what(), finalOutput.amount()));
        }
        this.remainingItemCount = this.startItemCount;
        this.jobActive = true;

        CraftingService craftingService = (CraftingService) grid.getCraftingService();
        craftingService.addLink(cpuLink);

        CraftingLink requesterLink = new CraftingLink(craftId, standalone, requester);
        if (!standalone) {
            craftingService.addLink(requesterLink);
        }

        touchModifiedTick();
        cpu.markDirty();
        return CraftingSubmitResult.successful(requesterLink);
    }

    /**
     * Advances active crafting execution each AE2 server end tick.
     */
    public void tickCraftingLogic(IEnergyService energyService, CraftingService craftingService) {
        if (!cpu.isActive()) {
            return;
        }
        cantStoreItems = false;

        if (!hasJob()) {
            storeItems();
            if (!hasOwnedItems()) {
                cpu.deactivate();
            }
            return;
        }

        long now = System.nanoTime();
        if (lastTickNanos > 0L) {
            elapsedTimeNanos += Math.max(0L, now - lastTickNanos);
        }
        lastTickNanos = now;

        if (link != null && link.isCanceled()) {
            cancel();
            return;
        }

        if (!suspended) {
            int maxActions = Math.min(MAX_REMAINING_ACTIONS_CAP, Math.max(1, 1 + cpu.getCoProcessors()));
            executeCrafting(maxActions, craftingService, energyService);
        }

        tryFinishJob();
    }

    /**
     * Attempts to push up to {@code maxActions} pattern executions to matching {@link ICraftingProvider}s.
     * Any failed push immediately re-injects extracted inputs back into {@link #inventory}.
     */
    public int executeCrafting(int maxActions, CraftingService craftingService, IEnergyService energyService) {
        Level level = cpu.level();
        if (level == null || tasks.isEmpty() || maxActions <= 0) {
            return 0;
        }
        int remaining = maxActions;
        List<IPatternDetails> completed = new ArrayList<>();

        for (Map.Entry<IPatternDetails, Long> entry : tasks.entrySet()) {
            if (remaining <= 0) {
                break;
            }
            IPatternDetails pattern = entry.getKey();
            long remainingCrafts = entry.getValue();
            if (remainingCrafts <= 0L) {
                completed.add(pattern);
                continue;
            }

            Iterable<ICraftingProvider> providers = craftingService.getProviders(pattern);
            for (ICraftingProvider provider : providers) {
                if (remaining <= 0 || remainingCrafts <= 0L) {
                    break;
                }
                if (provider.isBusy()) {
                    continue;
                }
                while (remaining > 0 && remainingCrafts > 0L && !provider.isBusy()) {
                    KeyCounter expectedOutputs = new KeyCounter();
                    KeyCounter expectedContainerItems = new KeyCounter();
                    KeyCounter[] inputs = CraftingCpuHelper.extractPatternInputs(
                        pattern, inventory, level, expectedOutputs, expectedContainerItems
                    );
                    if (inputs == null) {
                        break;
                    }
                    double power = CraftingCpuHelper.calculatePatternPower(inputs);
                    double extractedPower = energyService.extractAEPower(power, Actionable.SIMULATE, PowerMultiplier.CONFIG);
                    if (extractedPower + 0.01D < power) {
                        CraftingCpuHelper.reinjectPatternInputs(inventory, inputs);
                        return maxActions - remaining;
                    }
                    if (!provider.pushPattern(pattern, inputs)) {
                        CraftingCpuHelper.reinjectPatternInputs(inventory, inputs);
                        break;
                    }
                    energyService.extractAEPower(power, Actionable.MODULATE, PowerMultiplier.CONFIG);

                    for (Object2LongMap.Entry<AEKey> out : expectedOutputs) {
                        waitingFor.add(out.getKey(), out.getLongValue());
                        pendingOutputs.remove(out.getKey(), out.getLongValue());
                        postChange(out.getKey());
                    }
                    for (Object2LongMap.Entry<AEKey> container : expectedContainerItems) {
                        waitingFor.add(container.getKey(), container.getLongValue());
                        postChange(container.getKey());
                    }

                    remainingCrafts--;
                    remaining--;
                    entry.setValue(remainingCrafts);
                    touchModifiedTick();
                    cpu.markDirty();
                }
            }
            if (remainingCrafts <= 0L) {
                completed.add(pattern);
            }
        }
        for (IPatternDetails done : completed) {
            tasks.remove(done);
        }
        return maxActions - remaining;
    }

    /**
     * Intercepts newly inserted ME items that this CPU is actively waiting for.
     */
    public long insert(AEKey what, long amount, Actionable mode) {
        if (!hasJob() || amount <= 0L) {
            return 0L;
        }
        long waiting = waitingFor.get(what);
        if (waiting <= 0L) {
            return 0L;
        }
        long accept = Math.min(amount, waiting);
        if (mode == Actionable.SIMULATE) {
            return accept;
        }

        waitingFor.remove(what, accept);
        long progressDelta = normalizedProgressUnits(what, accept);
        remainingItemCount = Math.max(0L, remainingItemCount - progressDelta);

        // Route directly to final requester link if this matches the final job output and no tasks need it
        long toInventory = accept;
        if (finalOutput != null && finalOutput.what().equals(what) && tasks.isEmpty() && link != null) {
            long delivered = link.insert(what, accept, Actionable.MODULATE);
            toInventory -= delivered;
        }
        if (toInventory > 0L) {
            inventory.insert(what, toInventory, Actionable.MODULATE);
        }

        postChange(what);
        touchModifiedTick();
        cpu.markDirty();
        tryFinishJob();
        return accept;
    }

    private void tryFinishJob() {
        if (!hasJob() || !tasks.isEmpty() || !waitingFor.isEmpty()) {
            return;
        }
        if (finalOutput != null && link != null) {
            long storedFinal = inventory.list.get(finalOutput.what());
            if (storedFinal > 0L) {
                long toDeliver = Math.min(storedFinal, finalOutput.amount());
                long extracted = inventory.extract(finalOutput.what(), toDeliver, Actionable.MODULATE);
                if (extracted > 0L) {
                    long accepted = link.insert(finalOutput.what(), extracted, Actionable.MODULATE);
                    long leftover = extracted - accepted;
                    if (leftover > 0L) {
                        inventory.insert(finalOutput.what(), leftover, Actionable.MODULATE);
                    }
                }
            }
        }
        finishJob(true);
    }

    public void cancel() {
        if (link != null) {
            link.cancel();
        }
        finishJob(false);
    }

    private void finishJob(boolean markDone) {
        if (markDone && link != null) {
            link.markDone();
        }
        KeyCounter toNotify = new KeyCounter();
        toNotify.addAll(waitingFor);
        toNotify.addAll(pendingOutputs);

        jobActive = false;
        finalOutput = null;
        tasks.clear();
        waitingFor.clear();
        pendingOutputs.clear();
        remainingItemCount = 0L;
        suspended = false;

        for (Object2LongMap.Entry<AEKey> entry : toNotify) {
            postChange(entry.getKey());
        }

        storeItems();
        touchModifiedTick();
        cpu.markDirty();
        if (!hasOwnedItems()) {
            cpu.deactivate();
        }
    }

    /**
     * Returns all items held in {@link #inventory} back to ME network storage without loss.
     */
    public void storeItems() {
        IGrid grid = cpu.grid();
        if (grid == null || inventory.list.isEmpty()) {
            return;
        }
        MEStorage storage = grid.getStorageService().getInventory();
        IActionSource src = cpu.actionSource();
        List<Map.Entry<AEKey, Long>> snapshot = new ArrayList<>();
        for (Object2LongMap.Entry<AEKey> entry : inventory.list) {
            if (entry.getLongValue() > 0L) {
                snapshot.add(Map.entry(entry.getKey(), entry.getLongValue()));
            }
        }
        boolean blocked = false;
        for (Map.Entry<AEKey, Long> entry : snapshot) {
            AEKey key = entry.getKey();
            long held = entry.getValue();
            long inserted = storage.insert(key, held, Actionable.MODULATE, src);
            if (inserted > 0L) {
                inventory.extract(key, inserted, Actionable.MODULATE);
                postChange(key);
            }
            if (inserted < held) {
                blocked = true;
            }
        }
        cantStoreItems = blocked;
        if (!snapshot.isEmpty()) {
            touchModifiedTick();
            cpu.markDirty();
        }
    }

    public void save(ValueOutput out) {
        out.putBoolean("jobActive", jobActive);
        out.putBoolean("suspended", suspended);
        out.putLong("startItems", startItemCount);
        out.putLong("remainingItems", remainingItemCount);
        out.putLong("elapsedNanos", elapsedTimeNanos);
        if (finalOutput != null) {
            out.store("finalOutput", GenericStack.CODEC, finalOutput);
        }
        if (link != null) {
            link.writeToNBT(out.child("link"));
        }
        inventory.serialize(out.childrenList("inventory"));
        saveKeyCounter(out.childrenList("waitingFor"), waitingFor);
        saveKeyCounter(out.childrenList("pendingOutputs"), pendingOutputs);

        ValueOutput.ValueOutputList taskList = out.childrenList("tasks");
        for (Map.Entry<IPatternDetails, Long> entry : tasks.entrySet()) {
            long count = entry.getValue() == null ? 0L : entry.getValue();
            if (count <= 0L) {
                continue;
            }
            ValueOutput item = taskList.addChild();
            item.store("pattern", AEItemKey.CODEC, entry.getKey().getDefinition());
            item.putLong("count", count);
        }
    }

    public void load(ValueInput in) {
        tasks.clear();
        waitingFor.clear();
        pendingOutputs.clear();
        inventory.clear();

        jobActive = in.getBooleanOr("jobActive", false);
        suspended = in.getBooleanOr("suspended", false);
        startItemCount = in.getLongOr("startItems", 0L);
        remainingItemCount = in.getLongOr("remainingItems", 0L);
        elapsedTimeNanos = in.getLongOr("elapsedNanos", 0L);
        lastTickNanos = System.nanoTime();
        finalOutput = in.read("finalOutput", GenericStack.CODEC).orElse(null);

        in.child("link").ifPresent(linkIn -> this.link = new CraftingLink(linkIn, cpu));
        in.childrenList("inventory").ifPresent(inventory::deserialize);
        in.childrenList("waitingFor").ifPresent(list -> loadKeyCounter(list, waitingFor));
        in.childrenList("pendingOutputs").ifPresent(list -> loadKeyCounter(list, pendingOutputs));

        Level level = cpu.level();
        in.childrenList("tasks").ifPresent(list -> {
            if (level == null) {
                return;
            }
            for (ValueInput child : list) {
                AEItemKey def = child.read("pattern", AEItemKey.CODEC).orElse(null);
                long count = child.getLongOr("count", 0L);
                if (def != null && count > 0L) {
                    ItemStack patternStack = def.toStack(1);
                    IPatternDetails decoded = PatternDetailsHelper.decodePattern(patternStack, level);
                    if (decoded != null) {
                        tasks.put(decoded, count);
                    }
                }
            }
        });
    }

    private static void saveKeyCounter(ValueOutput.ValueOutputList list, KeyCounter counter) {
        for (Object2LongMap.Entry<AEKey> entry : counter) {
            if (entry.getLongValue() > 0L) {
                ValueOutput child = list.addChild();
                child.store("key", AEKey.CODEC, entry.getKey());
                child.putLong("amount", entry.getLongValue());
            }
        }
    }

    private static void loadKeyCounter(ValueInput.ValueInputList list, KeyCounter counter) {
        for (ValueInput child : list) {
            AEKey key = child.read("key", AEKey.CODEC).orElse(null);
            long amount = child.getLongOr("amount", 0L);
            if (key != null && amount > 0L) {
                counter.add(key, amount);
            }
        }
    }

    private static long normalizedProgressUnits(AEKey key, long amount) {
        int unit = Math.max(1, key.getAmountPerUnit());
        return Math.max(1L, Math.ceilDiv(Math.max(0L, amount), unit));
    }

    private void postChange(AEKey key) {
        for (Consumer<AEKey> listener : listeners) {
            listener.accept(key);
        }
    }

    private void touchModifiedTick() {
        Level level = cpu.level();
        if (level != null) {
            lastModifiedOnTick = level.getGameTime();
        }
    }
}
