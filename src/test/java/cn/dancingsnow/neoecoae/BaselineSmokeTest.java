package cn.dancingsnow.neoecoae;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import cn.dancingsnow.neoecoae.config.NEClientConfig;
import cn.dancingsnow.neoecoae.config.NEServerConfig;
import org.junit.jupiter.api.Test;

class BaselineSmokeTest {
    @Test
    void modEntryAndDefaultsAreReady() {
        assertEquals("neoecoae", NeoECOAE.MOD_ID);
        assertEquals("neoecoae:test", NeoECOAE.id("test").toString());
        assertNotNull(NeoECOAE.REGISTRUM);
        assertEquals(15, NEServerConfig.craftingSystemMaxLength());
        assertEquals(NEServerConfig.ThermalDifficulty.MEDIUM, NEServerConfig.workstationThermalDifficulty());
        assertEquals(NEClientConfig.TemperatureUnit.KELVIN, NEClientConfig.temperatureUnit());
    }
}
