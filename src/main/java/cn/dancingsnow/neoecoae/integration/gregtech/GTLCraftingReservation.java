package cn.dancingsnow.neoecoae.integration.gregtech;

import appeng.api.networking.IGrid;
import appeng.api.networking.crafting.ICraftingPlan;
import appeng.menu.me.crafting.CraftConfirmMenu;
import cn.dancingsnow.neoecoae.integration.common.processing.ProcessingReflection;
import org.gtlcore.gtlcore.integration.ae2.crafting.ManualCraftingInventoryLock.AvailabilityContext;
import org.gtlcore.gtlcore.integration.ae2.crafting.ManualCraftingInventoryLock.Reservation;
import org.jetbrains.annotations.Nullable;
import org.slf4j.LoggerFactory;

/** GTL owns the reservation lifetime. Only borrow the current preview's identity for synchronous work. */
public final class GTLCraftingReservation {
    private GTLCraftingReservation() {}

    public static void withOwner(CraftConfirmMenu menu, ICraftingPlan plan, @Nullable IGrid grid, Runnable action) {
        var reservation = ProcessingReflection.field(menu, "gtlcore$inventoryReservation");
        // GTL records AEBaseMenu's stable source. CraftConfirmMenu.getActionSrc() creates a new PlayerSource.
        if (reservation == null || grid == null
                || ProcessingReflection.field(menu, "gtlcore$reservedPlan") != plan
                || ProcessingReflection.field(menu, "gtlcore$reservedGrid") != grid
                || ProcessingReflection.field(menu, "gtlcore$reservedStorage") != grid.getStorageService().getInventory()
                || ProcessingReflection.field(menu, "gtlcore$reservationSource") != menu.getActionSource()) {
            action.run();
            return;
        }

        Access.run(reservation, action);
    }

    // Keep optional GTL types out of the class loaded by every AE2 confirmation menu.
    private static final class Access {
        private static void run(Object reservation, Runnable action) {
            var context = resolve(reservation);
            if (context == null) {
                action.run();
                return;
            }

            // Both versions restore the previous owner in finally. Never retry a failed submission.
            context.call(() -> {
                action.run();
                return 0L;
            });
        }

        private static @Nullable AvailabilityContext resolve(Object reservation) {
            if (!(reservation instanceof Reservation owner)) {
                return null;
            }
            try {
                var factory = ProcessingReflection.publicNoArgMethod(Reservation.class, "availabilityContext");
                if (factory != null) {
                    return (AvailabilityContext) factory.invoke(owner);
                }

                // GTL 1.2.3.3 has the same scoped query but predates Reservation.availabilityContext().
                var constructor = AvailabilityContext.class.getDeclaredConstructor(Reservation.class);
                return constructor.trySetAccessible() ? constructor.newInstance(owner) : null;
            } catch (ReflectiveOperationException | SecurityException failure) {
                LoggerFactory.getLogger("neoecoae").warn("Cannot resolve GTL crafting reservation", failure);
                return null;
            }
        }
    }
}
