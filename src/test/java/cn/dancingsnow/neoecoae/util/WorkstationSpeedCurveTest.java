package cn.dancingsnow.neoecoae.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class WorkstationSpeedCurveTest {

    @Test
    void speedCardsFollowExpectedStepTable() {
        assertEquals(2, WorkstationSpeedCurve.stepsPerTick(0));
        assertEquals(3, WorkstationSpeedCurve.stepsPerTick(1));
        assertEquals(5, WorkstationSpeedCurve.stepsPerTick(2));
        assertEquals(10, WorkstationSpeedCurve.stepsPerTick(3));
        assertEquals(50, WorkstationSpeedCurve.stepsPerTick(4));
        assertEquals(50, WorkstationSpeedCurve.stepsPerTick(8));
    }

    @Test
    void energyFundingAdvancesProportionallyAndNeverOvershoots() {
        int totalSteps = WorkstationSpeedCurve.totalSteps(100);
        assertEquals(200, totalSteps);

        long halfCost = WorkstationSpeedCurve.cumulativeEnergyForStep(20_000, 100, totalSteps);
        assertEquals(10_000L, halfCost);

        // Full payment reaches target step
        assertEquals(100, WorkstationSpeedCurve.fundedStep(10_000.0, halfCost, 100, 20_000, totalSteps));
        // Partial payment funds proportional step
        assertEquals(50, WorkstationSpeedCurve.fundedStep(5_000.0, halfCost, 100, 20_000, totalSteps));
        // Zero-energy recipes advance immediately
        assertEquals(10, WorkstationSpeedCurve.fundedStep(0.0, 0L, 10, 0, totalSteps));
    }

    @Test
    void displayProgressScalesToDefaultBarWidth() {
        assertEquals(0, WorkstationSpeedCurve.displayProgress(0, 200));
        assertEquals(100, WorkstationSpeedCurve.displayProgress(50, 100));
        assertEquals(200, WorkstationSpeedCurve.displayProgress(400, 400));
        assertThrows(IllegalArgumentException.class, () -> WorkstationSpeedCurve.totalSteps(0));
    }
}
