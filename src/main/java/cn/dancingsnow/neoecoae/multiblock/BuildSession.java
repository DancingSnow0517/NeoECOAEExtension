package cn.dancingsnow.neoecoae.multiblock;

import java.util.List;
import java.util.Objects;
import java.util.function.Predicate;

/**
 * Tick-paced auto-build execution session with clean pause/resume semantics and progress reporting.
 */
public final class BuildSession<T> {
    public enum TickResult {
        WAITING,
        PLACED,
        COMPLETED,
        BLOCKED
    }

    private final StructureOrientation orientation;
    private final List<BuildPlan.PlannedSlot<T>> queue;
    private final int delayTicks;
    private int index;
    private int cooldown;

    public BuildSession(BuildPlan<T> plan, int delayTicks) {
        Objects.requireNonNull(plan, "plan");
        if (!plan.canBuild()) {
            throw new IllegalArgumentException("Cannot start BuildSession from a plan with conflicts or unloaded chunks");
        }
        this.orientation = plan.orientation();
        this.queue = plan.placeQueue();
        this.delayTicks = Math.max(0, delayTicks);
        this.cooldown = this.delayTicks;
    }

    public StructureOrientation orientation() {
        return orientation;
    }

    public int totalCount() {
        return queue.size();
    }

    public int placedCount() {
        return index;
    }

    public boolean isFinished() {
        return index >= queue.size();
    }

    public BuildPlan.PlannedSlot<T> currentSlot() {
        return queue.get(index);
    }

    /**
     * Advances one server tick using {@code placer}. If {@code placer} returns {@code false} (for example,
     * required item temporarily unavailable), the cursor stays on the current slot so building can resume later.
     */
    public TickResult tick(Predicate<BuildPlan.PlannedSlot<T>> placer) {
        if (isFinished()) {
            return TickResult.COMPLETED;
        }
        if (cooldown > 0) {
            cooldown--;
            return TickResult.WAITING;
        }
        BuildPlan.PlannedSlot<T> slot = queue.get(index);
        if (!placer.test(slot)) {
            return TickResult.BLOCKED;
        }
        index++;
        cooldown = delayTicks;
        return isFinished() ? TickResult.COMPLETED : TickResult.PLACED;
    }
}
