package cn.dancingsnow.neoecoae.integration.ae2lt;

import appeng.api.crafting.IPatternDetails;
import appeng.api.implementations.blockentities.ICraftingMachine;
import appeng.api.networking.crafting.ICraftingPlan;
import appeng.api.networking.crafting.ICraftingProvider;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.MEStorage;
import appeng.api.storage.cells.ISaveProvider;
import appeng.api.storage.cells.StorageCell;
import cn.dancingsnow.neoecoae.api.me.provider.ECOJobAwareCraftingProvider;
import cn.dancingsnow.neoecoae.api.storage.ECOStorageCells;
import cn.dancingsnow.neoecoae.blocks.entity.ECOLargeIntegratedWorkingStationBlockEntity;
import cn.dancingsnow.neoecoae.grid.crafting.execution.external.ECOExternalCpuSupport;
import cn.dancingsnow.neoecoae.grid.crafting.execution.worker.lifecycle.ECOCraftingJobLifecycle;
import cn.dancingsnow.neoecoae.grid.storage.listing.StorageListingVersion;
import cn.dancingsnow.neoecoae.integration.ae2_gvt.GravityFactoryDispatch;
import cn.dancingsnow.neoecoae.integration.common.ECOProcessingBatch;
import com.mojang.datafixers.util.Function4;
import com.mojang.datafixers.util.Function5;
import com.mojang.logging.LogUtils;
import com.moakiee.thunderbolt.api.crafting.batch.IBatchCraftingProvider;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.BiPredicate;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.ToLongFunction;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.fml.ModList;
import org.jetbrains.annotations.Nullable;

/** Resolve the optional public registration API once. Older Lightning releases lack these entry points. */
public final class ECOAe2LtCallbacks {
    private ECOAe2LtCallbacks() {}

    private static ToLongFunction<MEStorage> revisions = storage -> StorageListingVersion.UNKNOWN;
    private static boolean registered;
    private static Function<ICraftingProvider, ECOProcessingBatch> processingProviders = provider -> null;

    public static @Nullable ECOProcessingBatch processingProvider(ICraftingProvider provider) {
        return processingProviders.apply(provider);
    }

    public static boolean registered() {
        return registered;
    }

    public static long listingRevision(MEStorage storage) {
        return revisions.applyAsLong(storage);
    }

    @SuppressWarnings("unchecked")
    static void register() {
        var mods = ModList.get();
        if (mods.isLoaded("thunderbolt") && mods.getModContainerById("ae2lt")
                .map(mod -> mod.getModInfo().getVersion().toString().equals("2.1.5")).orElse(false)) {
            // The 2.1.5 time-wheel hooks are installed by ECOMixinLoadConfig.
            registered = true;
            return;
        }
        try {
            var api = Class.forName("com.moakiee.ae2lt.integration.neoeco.NeoEcoIntegration");
            var crafting = api.getMethod("registerCrafting", Predicate.class, BiConsumer.class,
                    Function4.class, Function4.class);
            var storage = api.getMethod("registerStorage", Predicate.class, BiFunction.class);
            var wireless = api.getMethod("registerWireless", Function.class);
            var machine = api.getMethod("registerBatchMachine", BiPredicate.class, Function5.class);

            crafting.invoke(null, (Predicate<ICraftingPlan>) ECOExternalCpuSupport::supportsPlan,
                    (BiConsumer<Level, UUID>) ECOCraftingJobLifecycle::startNewJob,
                    (Function4<ICraftingProvider, IPatternDetails, KeyCounter[], UUID, Boolean>)
                            (provider, pattern, inputs, id) -> provider instanceof ECOJobAwareCraftingProvider aware
                                    ? aware.pushPattern(pattern, inputs, id) : null,
                    (Function4<Level, UUID, Boolean, BooleanSupplier, Void>) (level, id, success, attached) -> {
                        ECOCraftingJobLifecycle.finishOwner(level, id, success, attached);
                        return null;
                    });
            revisions = (ToLongFunction<MEStorage>) storage.invoke(null,
                    (Predicate<ItemStack>) ECOStorageCells::isCellHandled,
                    (BiFunction<ItemStack, ISaveProvider, StorageCell>) ECOStorageCells::getCellInventory);
            wireless.invoke(null, (Function<Object, Boolean>) owner ->
                    owner instanceof ECOLargeIntegratedWorkingStationBlockEntity station ? !station.isFormed() : null);
            machine.invoke(null,
                    (BiPredicate<ICraftingMachine, IPatternDetails>) GravityFactoryDispatch::supports,
                    (Function5<ICraftingMachine, IPatternDetails, KeyCounter[], Integer, Direction, Boolean>)
                            GravityFactoryDispatch::push);
            // Earlier 2.1.6 builds already support the other callbacks.
            try {
                processingProviders = HatchBatch.adapt(api.getMethod("processingBatchProviders").invoke(null));
            } catch (NoSuchMethodException olderBuild) {
                // Keep ordinary one-copy dispatch for these builds.
            }
            registered = true;
        } catch (ClassNotFoundException | NoSuchMethodException unavailable) {
            LogUtils.getLogger().warn("AE2LT lacks the ECO callback API. Update AE2LT to enable ECO integration.");
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("Cannot register AE2LT callbacks", failure);
        }
    }

    // Keep Thunderbolt types out of the always-loaded dispatch path.
    private record HatchBatch(IBatchCraftingProvider hatch) implements ECOProcessingBatch {
        @SuppressWarnings("unchecked")
        static Function<ICraftingProvider, ECOProcessingBatch> adapt(Object resolver) {
            var lookup = (Function<ICraftingProvider, IBatchCraftingProvider>) resolver;
            return provider -> {
                var hatch = lookup.apply(provider);
                return hatch == null ? null : new HatchBatch(hatch);
            };
        }

        @Override
        public long inspect(IPatternDetails pattern, KeyCounter[] inputs, long requested) {
            return Math.min(requested, hatch.getBatchCapacity(pattern));
        }

        @Override
        public long submit(IPatternDetails pattern, KeyCounter[] inputs, long copies) {
            return hatch.pushBatch(pattern, inputs, copies);
        }
    }
}
