package cn.dancingsnow.neoecoae.multiblock.world;

import cn.dancingsnow.neoecoae.multiblock.OwnershipRegistry;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.event.level.LevelEvent;

/**
 * Per-{@link ServerLevel} multiblock ownership registry automatically cleared on level unload.
 */
public final class LevelMultiblockRegistry {
    private static final Map<ServerLevel, OwnershipRegistry> REGISTRIES = new WeakHashMap<>();

    private LevelMultiblockRegistry() {
    }

    public static synchronized OwnershipRegistry forLevel(ServerLevel level) {
        return REGISTRIES.computeIfAbsent(level, ignored -> new OwnershipRegistry());
    }

    public static synchronized void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel serverLevel) {
            OwnershipRegistry registry = REGISTRIES.remove(serverLevel);
            if (registry != null) {
                registry.clear();
            }
        }
    }
}
