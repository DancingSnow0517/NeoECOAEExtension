package cn.dancingsnow.neoecoae.content;

import cn.dancingsnow.neoecoae.api.registry.NERegistries;
import net.neoforged.bus.api.IEventBus;

/**
 * Coordinates game registry creation and subsystem Registrum content initialization.
 */
public final class NEContent {
    private NEContent() {
    }

    public static void register(IEventBus modBus) {
        modBus.addListener(NERegistries::onNewRegistry);
        NETiers.init();
    }
}
