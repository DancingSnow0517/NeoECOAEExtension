package cn.dancingsnow.neoecoae.crafting;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.networking.IGridNode;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.GenericStack;
import appeng.menu.me.items.PatternEncodingTermMenu;
import cn.dancingsnow.neoecoae.api.crafting.EcoPatternEncodingTermMenuAccess;
import cn.dancingsnow.neoecoae.api.crafting.IEcoPatternStorage;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.testframework.junit.EphemeralTestServerProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

@ExtendWith(EphemeralTestServerProvider.class)
final class EcoPatternStorageServiceTest {

    @Test
    void insertsOverflowsDeduplicatesAndSkipsInactiveStorages(MinecraftServer server) {
        EcoPatternStorageService service = new EcoPatternStorageService(null);
        assertFalse(service.hasAvailableStorage());

        FakeStorage storageA = new FakeStorage(1, true);
        FakeStorage storageB = new FakeStorage(2, true);
        FakeStorage offlineStorage = new FakeStorage(2, true);
        FakeStorage rejectingStorage = new FakeStorage(2, false);

        IGridNode nodeA = fakeNode(storageA, true);
        IGridNode nodeB = fakeNode(storageB, true);
        IGridNode nodeOffline = fakeNode(offlineStorage, false);
        IGridNode nodeRejecting = fakeNode(rejectingStorage, true);

        service.addNode(nodeOffline, null);
        assertFalse(service.hasAvailableStorage());

        service.addNode(nodeA, null);
        service.addNode(nodeB, null);
        service.addNode(nodeRejecting, null);
        assertTrue(service.hasAvailableStorage());

        ItemStack pattern1 = PatternDetailsHelper.encodeProcessingPattern(
            List.of(new GenericStack(AEItemKey.of(Items.IRON_INGOT), 1)),
            List.of(new GenericStack(AEItemKey.of(Items.IRON_NUGGET), 9))
        );
        ItemStack pattern2 = PatternDetailsHelper.encodeProcessingPattern(
            List.of(new GenericStack(AEItemKey.of(Items.GOLD_INGOT), 1)),
            List.of(new GenericStack(AEItemKey.of(Items.GOLD_NUGGET), 9))
        );

        // Non-pattern and empty stacks are rejected cleanly
        assertFalse(service.insertPattern(ItemStack.EMPTY));
        assertFalse(service.insertPattern(new ItemStack(Items.DIAMOND)));

        // Pattern 1 lands in storage A
        assertTrue(service.insertPattern(pattern1));
        assertEquals(1, storageA.stored.size());
        assertEquals(0, storageB.stored.size());

        // Duplicate pattern 1 is rejected across the entire grid even though storage B has space
        assertFalse(service.insertPattern(pattern1.copy()));
        assertEquals(1, storageA.stored.size());
        assertEquals(0, storageB.stored.size());

        // Pattern 2 overflows from full storage A into storage B
        assertTrue(service.insertPattern(pattern2));
        assertEquals(1, storageA.stored.size());
        assertEquals(1, storageB.stored.size());
        assertEquals(0, offlineStorage.stored.size());
        assertEquals(0, rejectingStorage.stored.size());

        // Removing nodes updates availability cleanly
        service.removeNode(nodeA);
        service.removeNode(nodeB);
        service.removeNode(nodeRejecting);
        assertFalse(service.hasAvailableStorage());
    }

    @Test
    void patternEncodingTermMenuMixinAppliesCleanly(MinecraftServer server) {
        assertTrue(
            EcoPatternEncodingTermMenuAccess.class.isAssignableFrom(PatternEncodingTermMenu.class),
            "PatternEncodingTermMenu should implement EcoPatternEncodingTermMenuAccess via mixin"
        );
    }

    private static IGridNode fakeNode(IEcoPatternStorage storage, boolean active) {
        return (IGridNode) Proxy.newProxyInstance(
            IGridNode.class.getClassLoader(),
            new Class<?>[] {IGridNode.class},
            (proxy, method, args) -> switch (method.getName()) {
                case "isActive" -> active;
                case "getService" -> {
                    Class<?> serviceClass = (Class<?>) args[0];
                    if (serviceClass == IEcoPatternStorage.class) {
                        yield storage;
                    }
                    yield null;
                }
                case "hashCode" -> System.identityHashCode(proxy);
                case "equals" -> proxy == args[0];
                case "toString" -> "FakeGridNode(" + active + ")";
                default -> throw new UnsupportedOperationException(method.getName());
            }
        );
    }

    private static final class FakeStorage implements IEcoPatternStorage {
        private final int capacity;
        private final boolean accepts;
        private final List<ItemStack> stored = new ArrayList<>();

        private FakeStorage(int capacity, boolean accepts) {
            this.capacity = capacity;
            this.accepts = accepts;
        }

        @Override
        public boolean canAcceptPattern(ItemStack stack) {
            return accepts && PatternDetailsHelper.isEncodedPattern(stack);
        }

        @Override
        public boolean containsPattern(ItemStack stack) {
            for (ItemStack existing : stored) {
                if (ItemStack.isSameItemSameComponents(existing, stack)) {
                    return true;
                }
            }
            return false;
        }

        @Override
        public boolean insertPattern(ItemStack stack) {
            if (!canAcceptPattern(stack) || containsPattern(stack) || stored.size() >= capacity) {
                return false;
            }
            stored.add(stack.copyWithCount(1));
            return true;
        }
    }
}
