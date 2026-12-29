package cn.dancingsnow.neoecoae.api.crafting;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

final class EcoCraftingProgressApiTest {
    @Test
    void dispatchProgressClampsAndNormalizesValues() {
        EcoDispatchProgress running = EcoDispatchProgress.running(1.5F, 4, 20, null);
        assertEquals(EcoDispatchState.RUNNING, running.state());
        assertEquals(1.0F, running.progress(), 1e-6F);
        assertTrue(running.hasDeterminateProgress());
        assertEquals(4, running.activeLanes());
        assertEquals(20, running.remainingTicks());

        EcoDispatchProgress indeterminate = EcoDispatchProgress.indeterminate(null);
        assertEquals(EcoDispatchState.UNKNOWN, indeterminate.state());
        assertFalse(indeterminate.hasDeterminateProgress());
        assertEquals(-1.0F, indeterminate.progress(), 1e-6F);
        assertEquals(-1, indeterminate.remainingTicks());

        EcoDispatchProgress nan = new EcoDispatchProgress(EcoDispatchState.RUNNING, Float.NaN, -3, -5, null);
        assertFalse(nan.hasDeterminateProgress());
        assertEquals(0, nan.activeLanes());
        assertEquals(-1, nan.remainingTicks());
    }

    @Test
    void dispatchStateByOrdinalFallsBackToUnknown() {
        assertEquals(EcoDispatchState.QUEUED, EcoDispatchState.byOrdinal(0));
        assertEquals(EcoDispatchState.RUNNING, EcoDispatchState.byOrdinal(1));
        assertEquals(EcoDispatchState.WAITING_OUTPUT, EcoDispatchState.byOrdinal(2));
        assertEquals(EcoDispatchState.STALLED, EcoDispatchState.byOrdinal(3));
        assertEquals(EcoDispatchState.UNKNOWN, EcoDispatchState.byOrdinal(4));
        assertEquals(EcoDispatchState.UNKNOWN, EcoDispatchState.byOrdinal(-1));
        assertEquals(EcoDispatchState.UNKNOWN, EcoDispatchState.byOrdinal(99));
    }
}
