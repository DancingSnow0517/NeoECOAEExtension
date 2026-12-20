package cn.dancingsnow.neoecoae.grid.storage.listing;

import appeng.api.storage.MEStorage;
import appeng.me.storage.DelegatingMEInventory;
import appeng.me.storage.MEInventoryHandler;
import appeng.me.storage.NetworkStorage;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.List;
import java.util.Set;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.ModConfigSpec;
import org.spongepowered.asm.mixin.transformer.meta.MixinMerged;

/** Only fold a bus when its native listing is the sum of the mounted views. */
public final class SubnetListingPolicy {
    private static final String BUS = "appeng.parts.storagebus.StorageBusPart$StorageBusInventory";
    private static final String APPLIED = "com.appliedenhancements.mixin.NetworkStorageMixin";
    private static final String REFUND = "com.moakiee.ae2lt.mixin.PatternMigrationRefundMixin";
    private static final String TWINSTAR_IO = "com.lumina.twinstar.mixin.NetworkStorageMixin";
    private static final String THUNDERBOLT_SUM = "com.moakiee.thunderbolt.mixin.ae2.storage.NetworkBigStorageMixin";
    private static final SubnetListingPolicy POLICY = detect();
    private final ModConfigSpec.BooleanValue infiniteDisplay;
    private final MethodHandle classify;

    private SubnetListingPolicy(ModConfigSpec.BooleanValue infiniteDisplay, MethodHandle classify) {
        this.infiniteDisplay = infiniteDisplay;
        this.classify = classify;
    }

    public static boolean isNativeBus(Object bus) {
        return POLICY != null && bus.getClass().getName().equals(BUS);
    }

    // NeoForge's 1.2.1 checks only the current infinite-display option, not Forge's AELIS scope.
    static boolean finiteProjection() {
        return POLICY != null && POLICY.infiniteDisplay != null && POLICY.infiniteDisplay.get();
    }

    static boolean allows(NetworkInventoryCache.Mounts source, List<MEStorage> mounts) {
        if (POLICY == null) return false;
        if (!finiteProjection()) return true;
        try {
            // Also maintains the add-on's live marker index, just like its native listing.
            for (MEStorage mount : mounts) {
                if ((boolean) POLICY.classify.invokeExact((NetworkStorage) source, mount)) return false;
            }
            return true;
        } catch (RuntimeException | Error failure) { throw failure; }
        catch (Throwable failure) { throw new IllegalStateException(failure); }
    }

    private static SubnetListingPolicy detect() {
        var mods = ModList.get();
        if (mods == null) return null;
        boolean applied = false;
        try {
            for (var target : List.of(NetworkStorage.class, MEInventoryHandler.class, DelegatingMEInventory.class,
                    Class.forName(BUS, false, NetworkStorage.class.getClassLoader()))) {
                boolean witnessed = false;
                for (var method : target.getDeclaredMethods()) {
                    var merged = method.getDeclaredAnnotation(MixinMerged.class);
                    if (merged == null) continue;
                    String owner = merged.mixin();
                    if (owner.startsWith("cn.dancingsnow.neoecoae.")) witnessed = true;
                    else if (target == NetworkStorage.class && owner.equals(APPLIED)) applied = true;
                    else if (target == DelegatingMEInventory.class && owner.equals("com.appliedenhancements.mixin.DelegatingMEInventoryAccessor")) continue;
                    else if (target == NetworkStorage.class && knownNetworkDecoration(mods, owner)) continue;
                    else return null;
                }
                if (!witnessed) return null;
            }
            if (!applied) return mods.isLoaded("appliedenhancements") ? null : new SubnetListingPolicy(null, null);
            if (!Set.of("1.1.4", "1.1.6", "1.1.8", "1.1.9", "1.2.1").contains(version(mods, "appliedenhancements"))) return null;
            var config = (ModConfigSpec.BooleanValue) Class.forName("com.appliedenhancements.Config")
                    .getField("ENABLE_INFINITE_STORAGE_LIMIT_BYPASS").get(null);
            var classifier = MethodHandles.privateLookupIn(NetworkStorage.class, MethodHandles.lookup()).findVirtual(
                    NetworkStorage.class, "appliedenhancements$refreshInfiniteStorage", MethodType.methodType(boolean.class, MEStorage.class));
            return new SubnetListingPolicy(config, classifier);
        } catch (ReflectiveOperationException | LinkageError | SecurityException | ClassCastException unavailable) { return null; }
    }

    private static boolean knownNetworkDecoration(ModList mods, String mixin) {
        return switch (mixin) {
            // Only observes physical insert/extract or refund/unmount; neither changes a listing.
            case TWINSTAR_IO -> version(mods, "twinstar").equals("21.0.1.3");
            case REFUND -> Set.of("2.1.4-beta3", "2.1.5").contains(version(mods, "ae2lt"));
            // 2.0.3 aggregates each mount with LongMath.saturatedAdd. Equivalent for nonnegative
            // contributions; appendFlatChecked forces native enumeration for negative projections.
            case THUNDERBOLT_SUM -> version(mods, "thunderbolt").equals("2.0.3");
            default -> false;
        };
    }

    private static String version(ModList mods, String id) {
        return mods.getModContainerById(id).map(m -> m.getModInfo().getVersion().toString()).orElse("");
    }
}
