package cn.dancingsnow.neoecoae.gui.common;

import cn.dancingsnow.neoecoae.platform.ui.runtime.gui.ui.elements.Button;

import java.util.function.BooleanSupplier;

/** Standard AE2 side button with a server-owned, persisted storage-bus exclusion setting. */
public final class StorageBusExclusionButton {
    private StorageBusExclusionButton() {}

    public static Button create(BooleanSupplier excluding, Runnable toggle) {
        return HostSideButtonBar.createToggleButton(
                excluding, toggle,
                "gui.neoecoae.storage_interface.exclude_storage_bus", "exclude_storage_bus"
        );
    }
}
