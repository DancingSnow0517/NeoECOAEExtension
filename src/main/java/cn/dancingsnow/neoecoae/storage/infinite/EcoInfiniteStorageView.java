package cn.dancingsnow.neoecoae.storage.infinite;

import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.MEStorage;
import java.util.function.BooleanSupplier;
import net.minecraft.network.chat.Component;

/**
 * Guarded {@link MEStorage} view over an {@link EcoInfiniteStorageData} domain.
 *
 * <p>Every read/write checks {@code accessGuard} so that the moment an L9 host loses formation,
 * components, or empty L9 matrices, stale ME references stop accepting or dispensing items immediately.
 */
public final class EcoInfiniteStorageView implements MEStorage {
    private final EcoInfiniteStorageData data;
    private final Component description;
    private final BooleanSupplier accessGuard;

    public EcoInfiniteStorageView(
        EcoInfiniteStorageData data,
        Component description,
        BooleanSupplier accessGuard
    ) {
        this.data = data;
        this.description = description;
        this.accessGuard = accessGuard;
    }

    @Override
    public long insert(AEKey what, long amount, Actionable mode, IActionSource source) {
        return accessGuard.getAsBoolean() ? data.insert(what, amount, mode) : 0L;
    }

    @Override
    public long extract(AEKey what, long amount, Actionable mode, IActionSource source) {
        return accessGuard.getAsBoolean() ? data.extract(what, amount, mode) : 0L;
    }

    @Override
    public void getAvailableStacks(KeyCounter out) {
        if (accessGuard.getAsBoolean()) {
            data.getAvailableStacks(out);
        }
    }

    @Override
    public Component getDescription() {
        return description;
    }
}
