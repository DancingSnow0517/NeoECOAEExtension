package cn.dancingsnow.neoecoae.crafting;

import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.api.networking.IGridServiceProvider;
import cn.dancingsnow.neoecoae.api.crafting.IEcoPatternStorage;
import cn.dancingsnow.neoecoae.api.crafting.IEcoPatternStorageService;
import cn.dancingsnow.neoecoae.block.entity.crafting.EcoCraftingPatternBusBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.crafting.EcoCraftingSystemBlockEntity;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * AE2 {@link IGridServiceProvider} backing {@link IEcoPatternStorageService}. Tracks all ME nodes
 * exposing {@link IEcoPatternStorage} and routes uploaded patterns deterministically into formed
 * ECO Crafting Systems (highest tier first, overflowing across pattern buses without duplicates).
 */
public final class EcoPatternStorageService implements IEcoPatternStorageService, IGridServiceProvider {
    private static final Comparator<IEcoPatternStorage> STORAGE_ORDER =
        Comparator.comparingInt(EcoPatternStorageService::priorityTier).reversed()
            .thenComparing(EcoPatternStorageService::controllerPos, Comparator.nullsLast(Comparator.naturalOrder()))
            .thenComparing(EcoPatternStorageService::storagePos, Comparator.nullsLast(Comparator.naturalOrder()));

    private final Set<IGridNode> storageNodes = new LinkedHashSet<>();

    public EcoPatternStorageService(@SuppressWarnings("unused") IGrid grid) {
    }

    @Override
    public void addNode(IGridNode gridNode, @Nullable CompoundTag savedData) {
        if (gridNode.getService(IEcoPatternStorage.class) != null) {
            storageNodes.add(gridNode);
        }
    }

    @Override
    public void removeNode(IGridNode gridNode) {
        storageNodes.remove(gridNode);
    }

    @Override
    public boolean insertPattern(ItemStack stack) {
        if (stack.isEmpty() || !PatternDetailsHelper.isEncodedPattern(stack)) {
            return false;
        }
        List<IEcoPatternStorage> candidates = activeStorages();
        if (candidates.isEmpty()) {
            return false;
        }
        ItemStack single = stack.copyWithCount(1);

        List<IEcoPatternStorage> eligible = new ArrayList<>(candidates.size());
        for (IEcoPatternStorage storage : candidates) {
            if (!storage.canAcceptPattern(single)) {
                continue;
            }
            if (storage.containsPattern(single)) {
                return false;
            }
            eligible.add(storage);
        }

        for (IEcoPatternStorage storage : eligible) {
            if (storage.insertPattern(single)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean hasAvailableStorage() {
        for (IGridNode node : storageNodes) {
            if (!node.isActive()) {
                continue;
            }
            IEcoPatternStorage storage = node.getService(IEcoPatternStorage.class);
            if (storage == null) {
                continue;
            }
            if (storage instanceof EcoCraftingPatternBusBlockEntity bus) {
                EcoCraftingSystemBlockEntity controller = bus.findController();
                if (controller != null && controller.isMultiblockFormed()) {
                    return true;
                }
            } else {
                return true;
            }
        }
        return false;
    }

    private List<IEcoPatternStorage> activeStorages() {
        List<IEcoPatternStorage> result = new ArrayList<>(storageNodes.size());
        for (IGridNode node : storageNodes) {
            if (!node.isActive()) {
                continue;
            }
            IEcoPatternStorage storage = node.getService(IEcoPatternStorage.class);
            if (storage != null) {
                result.add(storage);
            }
        }
        result.sort(STORAGE_ORDER);
        return result;
    }

    private static int priorityTier(IEcoPatternStorage storage) {
        if (storage instanceof EcoCraftingPatternBusBlockEntity bus) {
            EcoCraftingSystemBlockEntity controller = bus.findController();
            if (controller != null && controller.isMultiblockFormed()) {
                return controller.tier().level();
            }
        }
        return 0;
    }

    private static @Nullable BlockPos controllerPos(IEcoPatternStorage storage) {
        if (storage instanceof EcoCraftingPatternBusBlockEntity bus) {
            EcoCraftingSystemBlockEntity controller = bus.findController();
            if (controller != null) {
                return controller.getBlockPos();
            }
        }
        return null;
    }

    private static @Nullable BlockPos storagePos(IEcoPatternStorage storage) {
        if (storage instanceof EcoCraftingPatternBusBlockEntity bus) {
            return bus.getBlockPos();
        }
        return null;
    }
}
