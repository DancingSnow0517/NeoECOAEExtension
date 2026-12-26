package cn.dancingsnow.neoecoae.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import cn.dancingsnow.neoecoae.config.NEClientConfig.TemperatureUnit;
import cn.dancingsnow.neoecoae.config.NEServerConfig.ThermalDifficulty;
import cn.dancingsnow.neoecoae.util.WorkstationThermal.ThermalState;
import org.junit.jupiter.api.Test;

class WorkstationThermalTest {

    @Test
    void mediumArrheniusEnergyAndParallelCurvesMatchSpecEndpoints() {
        double t85 = WorkstationThermal.PENALTY_START_TEMPERATURE;
        double t125 = WorkstationThermal.MEDIUM_OVERHEAT_POINT;

        assertEquals(1.0, WorkstationThermal.energyMultiplier(t85, ThermalDifficulty.MEDIUM), 1e-6);
        assertEquals(8.0, WorkstationThermal.energyMultiplier(t125, ThermalDifficulty.MEDIUM), 0.05);
        assertEquals(1.0, WorkstationThermal.speedMultiplier(t85, ThermalDifficulty.MEDIUM), 1e-6);
        assertEquals(0.4, WorkstationThermal.speedMultiplier(t125, ThermalDifficulty.MEDIUM), 1e-6);
        assertEquals(1.0, WorkstationThermal.parallelCurve(t85, ThermalDifficulty.MEDIUM), 1e-6);
        assertEquals(0.25, WorkstationThermal.parallelCurve(t125, ThermalDifficulty.MEDIUM), 0.01);

        // EASY has zero penalty up to its 100 C latch
        assertEquals(1.0, WorkstationThermal.energyMultiplier(WorkstationThermal.BOILING_POINT, ThermalDifficulty.EASY), 1e-6);
        assertEquals(1.0, WorkstationThermal.speedMultiplier(WorkstationThermal.BOILING_POINT, ThermalDifficulty.EASY), 1e-6);
    }

    @Test
    void parallelStepHysteresisPreventsSingleTickChatter() {
        double t85 = WorkstationThermal.PENALTY_START_TEMPERATURE;
        // Find temperature just past first 5% drop boundary
        double probe = t85;
        while (WorkstationThermal.parallelCurve(probe, ThermalDifficulty.MEDIUM) > 0.95) {
            probe += 0.05;
        }
        // Within 0.5K of boundary: stays at step 0 due to hysteresis
        assertEquals(0, WorkstationThermal.parallelStep(0, probe + 0.1, ThermalDifficulty.MEDIUM));
        // Beyond 0.5K hysteresis margin: advances to step 1 (95%)
        assertEquals(1, WorkstationThermal.parallelStep(0, probe + 0.6, ThermalDifficulty.MEDIUM));
        assertEquals(0.95, WorkstationThermal.parallelMultiplier(1), 1e-6);
    }

    @Test
    void overheatLatchesAndRequiresContinuousCryotheumRecovery() {
        ThermalState hot = ThermalState.normalized(
            WorkstationThermal.BOILING_POINT + 5.0,
            false,
            0,
            ThermalDifficulty.EASY
        );
        assertTrue(hot.overheated());
        assertEquals(WorkstationThermal.BOILING_POINT, hot.temperature(), 1e-6);

        // 100 ticks of tier-9 cryotheum advances recovery
        ThermalState state = hot;
        for (int i = 0; i < 100; i++) {
            state = WorkstationThermal.step(state, 0.0, 0.0, 9, true, ThermalDifficulty.EASY).state();
        }
        assertTrue(state.overheated());
        assertEquals(100, state.recoveryTicks());
        assertTrue(state.temperature() < WorkstationThermal.BOILING_POINT);

        // Interruption resets recovery timer completely
        state = WorkstationThermal.step(state, 0.0, 0.0, 6, true, ThermalDifficulty.EASY).state();
        assertTrue(state.overheated());
        assertEquals(0, state.recoveryTicks());

        // Full 300 ticks of continuous tier-9 cryotheum clears overheat to idle floor
        for (int i = 0; i < WorkstationThermal.RECOVERY_TICKS; i++) {
            state = WorkstationThermal.step(state, 0.0, 0.0, 9, true, ThermalDifficulty.EASY).state();
        }
        assertFalse(state.overheated());
        assertEquals(WorkstationThermal.MIN_TEMPERATURE, state.temperature(), 1e-6);
    }

    @Test
    void smartCoolingRegulatesTargetAndRespectsDifficultyBilling() {
        double target = WorkstationThermal.ZERO_CELSIUS + 80.0;
        ThermalState idleAtTarget = ThermalState.normalized(target, false, 0, ThermalDifficulty.MEDIUM);

        // MEDIUM idle at target bills 0 coolant when baseline <= target
        var mediumPlan = WorkstationThermal.regulate(idleAtTarget, 0.0, target, 9, 100, ThermalDifficulty.MEDIUM);
        assertEquals(0, mediumPlan.coolantAmount());
        assertEquals(target, mediumPlan.result().state().temperature(), 0.5);

        // EASY circulates at least its minimum circulation even when idle
        var easyPlan = WorkstationThermal.regulate(idleAtTarget, 0.0, target, 9, 100, ThermalDifficulty.EASY);
        assertTrue(easyPlan.coolantAmount() >= 100);

        // NONE difficulty freezes temperature and consumes 0 coolant
        var nonePlan = WorkstationThermal.regulate(idleAtTarget, 1.0, target, 9, 100, ThermalDifficulty.NONE);
        assertEquals(0, nonePlan.coolantAmount());
        assertEquals(target, nonePlan.result().state().temperature(), 1e-6);
    }

    @Test
    void overclockTiersAndEffectiveParallelismMatchTemperatureZones() {
        assertEquals(256, WorkstationOverclock.forTemperature(false, WorkstationThermal.ZERO_CELSIUS + 85.0, ThermalDifficulty.MEDIUM).maxParallelism());
        assertEquals(256, WorkstationOverclock.forTemperature(true, WorkstationThermal.ZERO_CELSIUS + 19.9, ThermalDifficulty.MEDIUM).maxParallelism());
        assertEquals(16_384, WorkstationOverclock.forTemperature(true, WorkstationThermal.ZERO_CELSIUS + 20.0, ThermalDifficulty.MEDIUM).maxParallelism());
        assertEquals(65_536, WorkstationOverclock.forTemperature(true, WorkstationThermal.ZERO_CELSIUS + 50.0, ThermalDifficulty.MEDIUM).maxParallelism());
        assertEquals(262_144, WorkstationOverclock.forTemperature(true, WorkstationThermal.ZERO_CELSIUS + 80.0, ThermalDifficulty.MEDIUM).maxParallelism());

        // At max MEDIUM penalty step 15 (25%), tier 9 drops cleanly to 65,536 (tier 6 equivalent)
        assertEquals(65_536, WorkstationOverclock.TIER_9.effectiveParallelism(15));

        // Coolant mode (NONE)
        assertEquals(262_144, WorkstationOverclock.forCoolant(true, true, 9).maxParallelism());
        assertEquals(256, WorkstationOverclock.forCoolant(true, false, 9).maxParallelism());
    }

    @Test
    void powerPriorityRoutesAeAndFeWithoutRoundingLoss() {
        // 100 AE = 200 FE
        var aeFirst = WorkstationPowerPriority.AE_FIRST.planDraw(100.0, 40.0, 200);
        assertTrue(aeFirst.covered());
        assertEquals(40.0, aeFirst.aeCost(), 1e-6);
        assertEquals(120, aeFirst.feCost());

        var feFirst = WorkstationPowerPriority.FE_FIRST.planDraw(100.0, 100.0, 100);
        assertTrue(feFirst.covered());
        assertEquals(50.0, feFirst.aeCost(), 1e-6);
        assertEquals(100, feFirst.feCost());

        assertFalse(WorkstationPowerPriority.AE_ONLY.planDraw(100.0, 99.0, 100_000).covered());
        assertFalse(WorkstationPowerPriority.FE_ONLY.planDraw(100.0, 100_000.0, 199).covered());
        assertTrue(WorkstationPowerPriority.FE_ONLY.planDraw(100.0, 0.0, 200).covered());
    }

    @Test
    void temperatureUnitsRoundTripCleanly() {
        double kelvin = WorkstationThermal.ZERO_CELSIUS + 80.0;
        for (TemperatureUnit unit : TemperatureUnit.values()) {
            double converted = TemperatureFormat.fromKelvin(kelvin, unit, ThermalDifficulty.MEDIUM);
            assertEquals(kelvin, TemperatureFormat.toKelvin(converted, unit, ThermalDifficulty.MEDIUM), 1e-6);
        }
    }
}
