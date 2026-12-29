package cn.dancingsnow.neoecoae.gui.common;

import cn.dancingsnow.neoecoae.platform.ui.runtime.gui.ui.elements.Button;

import java.util.function.BooleanSupplier;

/** Standard AE2 side button with a server-owned, persisted creative-input setting. */
public final class CreativeStorageInputButton {
    private CreativeStorageInputButton() {}

    public static Button create(BooleanSupplier ignoring, Runnable toggle) {
        return HostSideButtonBar.createToggleButton(
                ignoring, toggle,
                "gui.neoecoae.storage_interface.ignore_creative", "ignore_creative"
        );
    }
}
