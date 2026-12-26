package cn.dancingsnow.neoecoae;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class BaselineSmokeTest {
    @Test
    void modIdAndIdentifier() {
        assertEquals("neoecoae", NeoECOAE.MOD_ID);
        assertEquals("neoecoae:test", NeoECOAE.id("test").toString());
    }
}
