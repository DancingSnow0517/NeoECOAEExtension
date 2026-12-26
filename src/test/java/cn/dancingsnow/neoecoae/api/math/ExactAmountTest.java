package cn.dancingsnow.neoecoae.api.math;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigInteger;
import org.junit.jupiter.api.Test;

class ExactAmountTest {
    private static final BigInteger MAX_U128 = BigInteger.ONE.shiftLeft(128).subtract(BigInteger.ONE);

    @Test
    void basicLongFastPath() {
        ExactAmount a = ExactAmount.of(120L);
        ExactAmount b = ExactAmount.of(25L);
        assertTrue(a.fitsInLong());
        assertEquals(145L, a.add(b).toLongExact());
        assertEquals(95L, a.subtract(b).toLongExact());
        assertEquals(ExactAmount.ZERO, b.subtractSaturating(a));
        assertEquals(3000L, a.multiply(b).toLongExact());
        assertEquals(4L, a.divideFloor(b).toLongExact());
        assertEquals(5L, a.divideCeil(b).toLongExact());
        assertEquals(4L, ExactAmount.of(100L).divideCeil(b).toLongExact());
    }

    @Test
    void promotesCleanlyAcrossLongAndU128AndBigInteger() {
        ExactAmount maxLong = ExactAmount.of(Long.MAX_VALUE);
        ExactAmount overLong = maxLong.add(1L);
        assertFalse(overLong.fitsInLong());
        assertTrue(overLong.fitsInUnsigned128());
        assertEquals(Long.MAX_VALUE, overLong.toLongClamped());
        assertThrows(ArithmeticException.class, overLong::toLongExact);
        assertEquals(BigInteger.valueOf(Long.MAX_VALUE).add(BigInteger.ONE), overLong.toBigInteger());

        // Subtracting back below Long.MAX_VALUE re-normalizes cleanly.
        assertEquals(maxLong, overLong.subtract(ExactAmount.ONE));
        assertTrue(overLong.subtract(ExactAmount.ONE).fitsInLong());

        // Crossing 2^128 promotes to BigInteger and matches BigInteger arithmetic exactly.
        ExactAmount maxU128 = ExactAmount.of(MAX_U128);
        assertTrue(maxU128.fitsInUnsigned128());
        ExactAmount overU128 = maxU128.add(ExactAmount.ONE);
        assertFalse(overU128.fitsInUnsigned128());
        assertEquals(BigInteger.ONE.shiftLeft(128), overU128.toBigInteger());
        assertEquals(maxU128, overU128.subtract(ExactAmount.ONE));
        assertTrue(overU128.subtract(ExactAmount.ONE).fitsInUnsigned128());
    }

    @Test
    void multiplicationAndDivisionMatchesBigIntegerAcrossBoundaries() {
        BigInteger[] samples = {
            BigInteger.ZERO,
            BigInteger.ONE,
            BigInteger.valueOf(Long.MAX_VALUE),
            BigInteger.ONE.shiftLeft(64).subtract(BigInteger.ONE),
            BigInteger.ONE.shiftLeft(64),
            BigInteger.ONE.shiftLeft(96).add(BigInteger.valueOf(123456789L)),
            MAX_U128,
            BigInteger.ONE.shiftLeft(160).add(BigInteger.valueOf(42L))
        };

        for (BigInteger x : samples) {
            ExactAmount ex = ExactAmount.of(x);
            assertEquals(x, ex.toBigInteger());
            assertEquals(ex, ExactAmount.parseDecimal(x.toString()));
            for (BigInteger y : samples) {
                ExactAmount ey = ExactAmount.of(y);
                assertEquals(x.add(y), ex.add(ey).toBigInteger());
                assertEquals(x.multiply(y), ex.multiply(ey).toBigInteger());
                assertEquals(Integer.signum(x.compareTo(y)), Integer.signum(ex.compareTo(ey)));
                if (x.compareTo(y) >= 0) {
                    assertEquals(x.subtract(y), ex.subtract(ey).toBigInteger());
                } else {
                    assertThrows(ArithmeticException.class, () -> ex.subtract(ey));
                    assertEquals(ExactAmount.ZERO, ex.subtractSaturating(ey));
                }
                if (y.signum() > 0) {
                    BigInteger[] qr = x.divideAndRemainder(y);
                    assertEquals(qr[0], ex.divideFloor(ey).toBigInteger());
                    BigInteger ceil = qr[1].signum() == 0 ? qr[0] : qr[0].add(BigInteger.ONE);
                    assertEquals(ceil, ex.divideCeil(ey).toBigInteger());
                }
            }
        }
    }

    @Test
    void rejectsNegativeInputsAndZeroDivision() {
        assertThrows(IllegalArgumentException.class, () -> ExactAmount.of(-1L));
        assertThrows(IllegalArgumentException.class, () -> ExactAmount.of(BigInteger.valueOf(-5)));
        assertThrows(ArithmeticException.class, () -> ExactAmount.ONE.divideFloor(ExactAmount.ZERO));
        assertThrows(ArithmeticException.class, () -> ExactAmount.ONE.divideCeil(ExactAmount.ZERO));
    }
}
