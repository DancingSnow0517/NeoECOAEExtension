package cn.dancingsnow.neoecoae.integration.ae2lt;

import appeng.api.storage.MEStorage;
import cn.dancingsnow.neoecoae.api.me.ECOFastPathFacade;
import cn.dancingsnow.neoecoae.api.storage.ECOStorageCells;
import cn.dancingsnow.neoecoae.blocks.entity.ECOLargeIntegratedWorkingStationBlockEntity;
import cn.dancingsnow.neoecoae.grid.crafting.execution.external.ECOExternalCpuSupport;
import cn.dancingsnow.neoecoae.grid.crafting.execution.worker.lifecycle.ECOCraftingJobLifecycle;
import cn.dancingsnow.neoecoae.grid.storage.listing.StorageListingVersion;
import com.moakiee.ae2lt.integration.neoeco.NeoEcoIntegration;
import com.moakiee.thunderbolt.core.storage.cell.IndexedStorageCellInventory;
import java.util.function.ToLongFunction;

public final class ECOAe2LtCallbacks {
    private static ToLongFunction<MEStorage> revisions = storage -> StorageListingVersion.UNKNOWN;
    private static boolean registered;

    private ECOAe2LtCallbacks() {}

    public static long listingRevision(MEStorage storage) {
        return revisions.applyAsLong(storage);
    }

    public static boolean registered() {
        return registered;
    }

    static void register() {
        NeoEcoIntegration.registerCrafting(
                ECOExternalCpuSupport::supportsPlan,
                ECOCraftingJobLifecycle::startNewJob,
                (provider, pattern, inputs, id) -> ECOFastPathFacade.supportsJobAwarePush(provider)
                        ? ECOFastPathFacade.pushPatternForJob(provider, pattern, inputs, id)
                        : null,
                (level, id, success, attached) -> {
                    ECOCraftingJobLifecycle.finishOwner(level, id, success, attached);
                    return null;
                }
        );
        var lightningRevisions = NeoEcoIntegration.registerStorage(
                ECOStorageCells::isCellHandled, ECOStorageCells::getCellInventory
        );
        // AE2LT's indexed cells use Thunderbolt's backing storage, outside the lightning cell callback.
        revisions = storage -> storage instanceof IndexedStorageCellInventory indexed
                ? indexed.storage().getModCount()
                : lightningRevisions.applyAsLong(storage);
        NeoEcoIntegration.registerWireless(owner ->
                owner instanceof ECOLargeIntegratedWorkingStationBlockEntity station ? !station.isFormed() : null
        );
        registered = true;
    }
}
