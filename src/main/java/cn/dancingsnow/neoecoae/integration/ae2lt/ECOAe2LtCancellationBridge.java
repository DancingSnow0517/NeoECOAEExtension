package cn.dancingsnow.neoecoae.integration.ae2lt;

import cn.dancingsnow.neoecoae.grid.crafting.execution.worker.lifecycle.ECOCraftingJobLifecycle;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.world.level.Level;

/**
 * Reflective terminal-job bridge for AE2-Lightning-Tech's time-wheel CPU.
 *
 * <p>The time-wheel logic owns a private job type and does not expose a stable
 * cancellation callback. Keeping those details here lets the optional mixin
 * remain inert when AE2LT is absent or changes its private implementation.</p>
 */
public final class ECOAe2LtCancellationBridge {
    private static final String JOB_FIELD = "job";
    private static final String CPU_FIELD = "cpu";
    private static final String LINK_FIELD = "link";

    private static final ClassValue<Optional<Access>> ACCESS = new ClassValue<>() {
        @Override
        protected Optional<Access> computeValue(Class<?> type) {
            try {
                return Optional.of(new Access(type));
            } catch (ReflectiveOperationException | RuntimeException unavailable) {
                return Optional.empty();
            }
        }
    };

    private ECOAe2LtCancellationBridge() {
    }

    /** The released time-wheel engine stores its job identity on the active crafting link. */
    public static UUID craftingId(Object logic) {
        if (logic == null) return null;
        var access = ACCESS.get(logic.getClass()).orElse(null);
        if (access == null) return null;
        try {
            return craftingId(logic, access);
        } catch (ReflectiveOperationException | ClassCastException unavailable) {
            return null;
        }
    }

    public static void start(Object logic, UUID jobId) {
        var access = ACCESS.get(logic.getClass()).orElse(null);
        if (access == null) return;
        try {
            ECOCraftingJobLifecycle.startNewJob(level(logic, access), jobId);
        } catch (ReflectiveOperationException | ClassCastException ignored) {
        }
    }

    /** Publishes the terminal decision before the time-wheel logic clears its private job. */
    public static void cancel(Object logic) {
        finish(logic, false);
    }

    /** Lets workstation byproducts return to storage after the time-wheel CPU completes its job. */
    public static void complete(Object logic) {
        finish(logic, true);
    }

    private static void finish(Object logic, boolean completed) {
        if (logic == null) {
            return;
        }

        var access = ACCESS.get(logic.getClass()).orElse(null);
        if (access == null) {
            return;
        }

        try {
            UUID jobId = craftingId(logic, access);
            if (jobId == null) {
                return;
            }
            ECOCraftingJobLifecycle.finishOwner(level(logic, access), jobId, completed,
                    () -> stillOwns(logic, access, jobId));
        } catch (ReflectiveOperationException | ClassCastException ignored) {
            // Private AE2LT details are optional and version-sensitive. A failed bridge must not cancel the CPU.
        }
    }

    private static UUID craftingId(Object logic, Access access) throws ReflectiveOperationException {
        Object job = access.job.get(logic);
        Object link = job == null ? null : access.link.get(job);
        return link == null ? null : (UUID) access.craftingId.invoke(link);
    }

    private static Level level(Object logic, Access access) throws ReflectiveOperationException {
        Object cpu = access.cpu.get(logic);
        return cpu == null ? null : (Level) access.level.invoke(cpu);
    }

    private static boolean stillOwns(Object logic, Access access, UUID jobId) {
        try {
            return jobId.equals(craftingId(logic, access));
        } catch (ReflectiveOperationException | ClassCastException unavailable) {
            return true;
        }
    }

    private static final class Access {
        private final Field job;
        private final Field cpu;
        private final Field link;
        private final Method craftingId;
        private final Method level;

        private Access(Class<?> logicType) throws ReflectiveOperationException {
            this.job = field(logicType, JOB_FIELD);
            this.cpu = field(logicType, CPU_FIELD);
            this.link = field(job.getType(), LINK_FIELD);
            this.craftingId = method(link.getType(), "getCraftingID");
            this.level = method(cpu.getType(), "getLevel");
        }
    }

    private static Field field(Class<?> type, String name) throws NoSuchFieldException {
        for (Class<?> current = type; current != null; current = current.getSuperclass()) {
            try {
                Field field = current.getDeclaredField(name);
                field.setAccessible(true);
                return field;
            } catch (NoSuchFieldException ignored) {
                // Continue through the implementation hierarchy.
            }
        }
        throw new NoSuchFieldException(type.getName() + "." + name);
    }

    private static Method method(Class<?> type, String name) throws NoSuchMethodException {
        for (Class<?> current = type; current != null; current = current.getSuperclass()) {
            try {
                Method method = current.getDeclaredMethod(name);
                method.setAccessible(true);
                return method;
            } catch (NoSuchMethodException ignored) {
                // Continue through the implementation hierarchy.
            }
        }
        throw new NoSuchMethodException(type.getName() + "." + name);
    }
}
