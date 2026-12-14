package cn.dancingsnow.neoecoae.api.me;

import appeng.api.networking.IGrid;
import appeng.api.networking.crafting.ICraftingCPU;
import appeng.api.networking.crafting.ICraftingPlan;
import appeng.api.networking.crafting.ICraftingSubmitResult;
import appeng.api.networking.security.IActionSource;
import cn.dancingsnow.neoecoae.api.me.planning.ECOPlannerOptions;
import cn.dancingsnow.neoecoae.grid.crafting.planner.result.ECOPlanningResult;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/** Optional CPU integrations register during common setup. Callbacks run on the owning server thread. */
public final class ECOExternalCrafting {
    private static final CopyOnWriteArrayList<Adapter> ADAPTERS = new CopyOnWriteArrayList<>();

    private ECOExternalCrafting() {}

    public interface Adapter {
        default boolean ownsDispatch(Object cpuLogic) { return false; }
        default boolean accepts(ICraftingCPU cpu, ICraftingPlan plan) { return false; }
        default boolean isSubmitting(ICraftingPlan plan) { return false; }
        default boolean supportsBigOrders(ICraftingCPU cpu) { return false; }
        default boolean bigOrderAvailable(IGrid grid, ICraftingCPU cpu) { return false; }
        default BigOrderSubmission submit(BigOrderContext context) { throw new UnsupportedOperationException(); }

        default void jobCanceled(Level level, UUID jobId) {}
        default void jobRestored(Level level, UUID jobId) {}
    }

    public record BigOrderContext(IGrid grid, ICraftingCPU cpu, ICraftingPlan visible, ECOPlanningResult confirmed,
            ECOPlannerOptions options, boolean forced, IActionSource source) {}

    public record BigOrderSubmission(String diagnostic, ICraftingSubmitResult result) {}

    public static void register(Adapter adapter) { ADAPTERS.addIfAbsent(adapter); }

    public static boolean ownsDispatch(Object cpuLogic) {
        for (var adapter : ADAPTERS) if (adapter.ownsDispatch(cpuLogic)) return true;
        return false;
    }

    public static boolean accepts(ICraftingCPU cpu, ICraftingPlan plan) {
        for (var adapter : ADAPTERS) if (adapter.accepts(cpu, plan)) return true;
        return false;
    }

    public static boolean isSubmitting(ICraftingPlan plan) {
        for (var adapter : ADAPTERS) if (adapter.isSubmitting(plan)) return true;
        return false;
    }

    public static @Nullable Adapter bigOrderAdapter(@Nullable ICraftingCPU cpu) {
        if (cpu == null) return null;
        for (var adapter : ADAPTERS) if (adapter.supportsBigOrders(cpu)) return adapter;
        return null;
    }

    public static void jobCanceled(Level level, UUID jobId) {
        for (var adapter : ADAPTERS) adapter.jobCanceled(level, jobId);
    }

    public static void jobRestored(Level level, UUID jobId) {
        for (var adapter : ADAPTERS) adapter.jobRestored(level, jobId);
    }
}
