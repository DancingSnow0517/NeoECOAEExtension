package cn.dancingsnow.neoecoae.integration.ae2lt;

import appeng.api.crafting.IPatternDetails;
import appeng.api.networking.crafting.ICraftingPlan;
import appeng.api.networking.crafting.ICraftingProvider;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.cells.ISaveProvider;
import appeng.api.storage.cells.StorageCell;
import cn.dancingsnow.neoecoae.api.storage.ECOStorageCells;
import cn.dancingsnow.neoecoae.blocks.entity.ECOLargeIntegratedWorkingStationBlockEntity;
import cn.dancingsnow.neoecoae.grid.crafting.execution.external.ECOExternalCpuSupport;
import cn.dancingsnow.neoecoae.grid.crafting.execution.worker.lifecycle.ECOCraftingJobLifecycle;
import com.mojang.datafixers.util.Function4;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** Resolve the optional public registration API once. Older Lightning releases lack these entry points. */
public final class ECOAe2LtCallbacks {
    private ECOAe2LtCallbacks() {}

    public static final String API = "com.moakiee.ae2lt.integration.neoeco.NeoEcoIntegration";

    @SuppressWarnings("unchecked")
    static void register() {
        try {
            var api = Class.forName(API);
            var crafting = api.getMethod("registerCrafting", Predicate.class, BiConsumer.class,
                    Function4.class, Function4.class);
            var storage = api.getMethod("registerStorage", Predicate.class, BiFunction.class);
            var wireless = api.getMethod("registerWireless", Function.class);

            crafting.invoke(null, (Predicate<ICraftingPlan>) ECOExternalCpuSupport::supportsPlan,
                    (BiConsumer<Level, UUID>) ECOCraftingJobLifecycle::startNewJob,
                    (Function4<ICraftingProvider, IPatternDetails, KeyCounter[], UUID, Boolean>)
                            ECOAe2LtJobDispatch::pushForJob,
                    (Function4<Level, UUID, Boolean, BooleanSupplier, Void>) (level, id, success, attached) -> {
                        ECOCraftingJobLifecycle.finishOwner(level, id, success, attached);
                        return null;
                    });
            storage.invoke(null,
                    (Predicate<ItemStack>) ECOStorageCells::isCellHandled,
                    (BiFunction<ItemStack, ISaveProvider, StorageCell>) ECOStorageCells::getCellInventory);
            wireless.invoke(null, (Function<Object, Boolean>) owner ->
                    owner instanceof ECOLargeIntegratedWorkingStationBlockEntity station ? !station.isFormed() : null);
            try {
                ECOAe2LtNativeBatch.registerHatches((Function<ICraftingProvider, ?>)
                        api.getMethod("processingBatchProviders").invoke(null));
            } catch (NoSuchMethodException olderBuild) {
                // Older builds can still dispatch to hatches one copy at a time.
            }
        } catch (ClassNotFoundException legacy) {
            // The legacy IO and CPU mixins handle releases without this API.
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("Cannot register AE2LT callbacks", failure);
        }
    }
}
