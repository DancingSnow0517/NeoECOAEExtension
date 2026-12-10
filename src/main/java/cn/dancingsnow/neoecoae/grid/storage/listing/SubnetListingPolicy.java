package cn.dancingsnow.neoecoae.grid.storage.listing;

import appeng.api.storage.MEStorage;
import appeng.me.storage.NetworkStorage;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.List;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.fml.ModList;
import org.spongepowered.asm.mixin.transformer.meta.MixinMerged;

/** A subnet may be folded only if its public listing is the sum of the mounted views. */
public final class SubnetListingPolicy {
    private static final String BUS = "appeng.parts.storagebus.StorageBusPart$StorageBusInventory";
    private static final String APPLIED = "com.appliedenhancements.mixin.NetworkStorageMixin";
    private static final SubnetListingPolicy POLICY = detect();
    private final ForgeConfigSpec.BooleanValue infiniteBypass;
    private final MethodHandle refreshInfinite;
    private final MethodHandle planningEnabled;

    private SubnetListingPolicy(ForgeConfigSpec.BooleanValue infiniteBypass, MethodHandle refreshInfinite,
            MethodHandle planningEnabled) {
        this.infiniteBypass = infiniteBypass;
        this.refreshInfinite = refreshInfinite;
        this.planningEnabled = planningEnabled;
    }

    public static boolean isNativeBus(Object bus) { return POLICY != null && bus.getClass().getName().equals(BUS); }

    // Applied Enhancements reserves Long.MAX_VALUE for infinite sources and caps finite stock
    // at Long.MAX_VALUE - 1. At that boundary the native wrapped listing is authoritative.
    static boolean finiteProjection() {
        if (POLICY == null || POLICY.infiniteBypass == null) return false;
        // 1.2.1 uses the current calculation's admitted mode, not necessarily the global config.
        // Cache the method handle, never its result. 1.1.5 only checks the infinite-cell option.
        try {
            return (POLICY.planningEnabled == null || (boolean) POLICY.planningEnabled.invokeExact())
                    && POLICY.infiniteBypass.get();
        } catch (RuntimeException | Error failure) { throw failure; }
        catch (Throwable failure) { throw new IllegalStateException(failure); }
    }

    static boolean allows(NetworkInventoryCache.Mounts network, List<MEStorage> mounts) {
        if (POLICY == null) return false;
        if (!finiteProjection()) return true;
        // The profiled add-on also maintains a live index during enumeration. Use its own
        // classifier (including markers changed in-place), not item IDs or our own copy.
        try {
            for (MEStorage mount : mounts) {
                if ((boolean) POLICY.refreshInfinite.invokeExact((NetworkStorage) network, mount)) return false;
            }
        } catch (RuntimeException | Error failure) { throw failure; }
        catch (Throwable failure) { throw new IllegalStateException(failure); }
        return true;
    }

    private static SubnetListingPolicy detect() {
        boolean applied = false;
        try {
            // ClassInfo.getAppliedMixins() can be empty in a real Forge server even when the
            // projection is woven. Inspect the actual merged methods once, not the installed mod list.
            for (var target : List.of(NetworkStorage.class, appeng.me.storage.MEInventoryHandler.class,
                    appeng.me.storage.DelegatingMEInventory.class,
                    Class.forName(BUS, false, NetworkStorage.class.getClassLoader()))) {
                boolean witnessed = false;
                for (var method : target.getDeclaredMethods()) {
                    var merged = method.getDeclaredAnnotation(MixinMerged.class);
                    if (merged == null) continue;
                    String owner = merged.mixin();
                    if (owner.startsWith("cn.dancingsnow.neoecoae.")) witnessed = true;
                    else if (owner.equals(APPLIED)) applied = true;
                    else if (!owner.equals("com.appliedenhancements.mixin.DelegatingMEInventoryAccessor")) return null;
                }
                if (!witnessed) return null;
            }
        } catch (ClassNotFoundException | LinkageError | SecurityException unavailable) { return null; }
        if (!applied) return ModList.get().isLoaded("appliedenhancements") ? null : new SubnetListingPolicy(null, null, null);
        String version = ModList.get().getModContainerById("appliedenhancements")
                .map(mod -> mod.getModInfo().getVersion().toString()).orElse("");
        try {
            MethodHandle planningEnabled;
            switch (version) {
                case "1.1.5-forge" -> planningEnabled = null;
                case "1.2.1-forge" -> planningEnabled = MethodHandles.publicLookup().findStatic(
                        Class.forName("com.appliedenhancements.config.PlannerIntegration"), "planningEnabled",
                        MethodType.methodType(boolean.class));
                default -> { return null; }
            }
            var config = (ForgeConfigSpec.BooleanValue) Class.forName("com.appliedenhancements.Config")
                    .getField("ENABLE_INFINITE_STORAGE_LIMIT_BYPASS").get(null);
            var lookup = MethodHandles.privateLookupIn(NetworkStorage.class, MethodHandles.lookup());
            var classifier = lookup.findVirtual(NetworkStorage.class, "appliedenhancements$refreshInfiniteStorage",
                    MethodType.methodType(boolean.class, MEStorage.class));
            return new SubnetListingPolicy(config, classifier, planningEnabled);
        } catch (ReflectiveOperationException | LinkageError | SecurityException unavailable) { return null; }
    }
}
