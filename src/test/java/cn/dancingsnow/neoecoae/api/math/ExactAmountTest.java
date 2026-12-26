package cn.dancingsnow.neoecoae.api.math;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.serialization.JsonOps;
import io.netty.buffer.Unpooled;
import java.math.BigInteger;
import org.junit.jupiter.api.Test;

class ExactAmountTest {
    private static final BigInteger MAX_U64 = BigInteger.ONE.shiftLeft(64).subtract(BigInteger.ONE);
    private static final BigInteger MAX_U128 = BigInteger.ONE.shiftLeft(128).subtract(BigInteger.ONE);

    @Test
    void basicLongFastPath() {
        ExactAmount a = ExactAmount.of(120L);
        ExactAmount b = ExactAmount.of(25L);
        assertTrue(a.fitsInLong());
        assertTrue(a.fitsInUnsigned64());
        assertEquals(1, a.limbCount());
        assertEquals(145L, a.add(b).toLongExact());
        assertEquals(95L, a.subtract(b).toLongExact());
        assertEquals(ExactAmount.ZERO, b.subtractSaturating(a));
        assertEquals(3000L, a.multiply(b).toLongExact());
        assertEquals(4L, a.divideFloor(b).toLongExact());
        assertEquals(5L, a.divideCeil(b).toLongExact());
        assertEquals(4L, ExactAmount.of(100L).divideCeil(b).toLongExact());
    }

    @Test
    void promotesAndDemotesCleanlyAcross64And128And256BitBoundaries() {
        ExactAmount maxLong = ExactAmount.of(Long.MAX_VALUE);
        ExactAmount overLong = maxLong.add(1L);
        assertFalse(overLong.fitsInLong());
        assertTrue(overLong.fitsInUnsigned64());
        assertEquals(1, overLong.limbCount());
        assertEquals(Long.MAX_VALUE, overLong.toLongClamped());
        assertThrows(ArithmeticException.class, overLong::toLongExact);
        assertEquals(BigInteger.valueOf(Long.MAX_VALUE).add(BigInteger.ONE).toString(), overLong.toString());

        assertEquals(maxLong, overLong.subtract(ExactAmount.ONE));
        assertTrue(overLong.subtract(ExactAmount.ONE).fitsInLong());

        ExactAmount maxU64 = ExactAmount.parseDecimal(MAX_U64.toString());
        assertTrue(maxU64.fitsInUnsigned64());
        ExactAmount overU64 = maxU64.add(1L);
        assertFalse(overU64.fitsInUnsigned64());
        assertTrue(overU64.fitsInUnsigned128());
        assertEquals(2, overU64.limbCount());
        assertEquals(maxU64, overU64.subtract(1L));
        assertTrue(overU64.subtract(1L).fitsInUnsigned64());

        ExactAmount maxU128 = ExactAmount.parseDecimal(MAX_U128.toString());
        assertTrue(maxU128.fitsInUnsigned128());
        ExactAmount overU128 = maxU128.add(ExactAmount.ONE);
        assertFalse(overU128.fitsInUnsigned128());
        assertEquals(3, overU128.limbCount());
        assertEquals(BigInteger.ONE.shiftLeft(128).toString(), overU128.toString());
        assertEquals(maxU128, overU128.subtract(ExactAmount.ONE));
        assertTrue(overU128.subtract(ExactAmount.ONE).fitsInUnsigned128());
    }

    @Test
    void arithmeticMatchesBigIntegerOracleAcrossMultiLimbBoundaries() {
        BigInteger[] samples = {
            BigInteger.ZERO,
            BigInteger.ONE,
            BigInteger.valueOf(999_999_999L),
            BigInteger.valueOf(Long.MAX_VALUE),
            MAX_U64,
            BigInteger.ONE.shiftLeft(64),
            BigInteger.ONE.shiftLeft(96).add(BigInteger.valueOf(123456789L)),
            MAX_U128,
            BigInteger.ONE.shiftLeft(128),
            BigInteger.ONE.shiftLeft(160).add(BigInteger.valueOf(42L)),
            BigInteger.ONE.shiftLeft(256).subtract(BigInteger.valueOf(17L))
        };

        for (BigInteger x : samples) {
            ExactAmount ex = ExactAmount.parseDecimal(x.toString());
            assertEquals(x.toString(), ex.toString());
            assertEquals(ex, ExactAmount.fromLimbs(ex.toLimbs()));
            for (BigInteger y : samples) {
                ExactAmount ey = ExactAmount.parseDecimal(y.toString());
                assertEquals(x.add(y).toString(), ex.add(ey).toString());
                assertEquals(x.multiply(y).toString(), ex.multiply(ey).toString());
                assertEquals(Integer.signum(x.compareTo(y)), Integer.signum(ex.compareTo(ey)));
                if (x.compareTo(y) >= 0) {
                    assertEquals(x.subtract(y).toString(), ex.subtract(ey).toString());
                } else {
                    assertThrows(ArithmeticException.class, () -> ex.subtract(ey));
                    assertEquals(ExactAmount.ZERO, ex.subtractSaturating(ey));
                }
                if (y.signum() > 0) {
                    BigInteger[] qr = x.divideAndRemainder(y);
                    ExactAmount[] eqr = ex.divideAndRemainder(ey);
                    assertEquals(qr[0].toString(), eqr[0].toString());
                    assertEquals(qr[1].toString(), eqr[1].toString());
                    assertEquals(qr[0].toString(), ex.divideFloor(ey).toString());
                    BigInteger ceil = qr[1].signum() == 0 ? qr[0] : qr[0].add(BigInteger.ONE);
                    assertEquals(ceil.toString(), ex.divideCeil(ey).toString());
                }
            }
        }
    }

    @Test
    void codecAndStreamCodecRoundTrip() {
        ExactAmount[] values = {
            ExactAmount.ZERO,
            ExactAmount.ONE,
            ExactAmount.of(Long.MAX_VALUE),
            ExactAmount.ofUnsigned128(-1L, -1L),
            ExactAmount.fromLimbs(new long[]{0x123456789ABCDEF0L, -1L, 42L, 0L})
        };
        for (ExactAmount v : values) {
            var encoded = ExactAmount.CODEC.encodeStart(JsonOps.INSTANCE, v).getOrThrow();
            ExactAmount decoded = ExactAmount.CODEC.parse(JsonOps.INSTANCE, encoded).getOrThrow();
            assertEquals(v, decoded);
            assertArrayEquals(v.toLimbs(), decoded.toLimbs());

            var buf = Unpooled.buffer();
            ExactAmount.STREAM_CODEC.encode(buf, v);
            ExactAmount streamDecoded = ExactAmount.STREAM_CODEC.decode(buf);
            assertEquals(v, streamDecoded);
            assertEquals(0, buf.readableBytes());
        }
    }

    @Test
    void rejectsNegativeInputsAndZeroDivision() {
        assertThrows(IllegalArgumentException.class, () -> ExactAmount.of(-1L));
        assertThrows(IllegalArgumentException.class, () -> ExactAmount.ONE.add(-1L));
        assertThrows(IllegalArgumentException.class, () -> ExactAmount.ONE.subtract(-1L));
        assertThrows(IllegalArgumentException.class, () -> ExactAmount.ONE.multiply(-1L));
        assertThrows(NumberFormatException.class, () -> ExactAmount.parseDecimal("-5"));
        assertThrows(ArithmeticException.class, () -> ExactAmount.ONE.divideFloor(ExactAmount.ZERO));
        assertThrows(ArithmeticException.class, () -> ExactAmount.ONE.divideCeil(ExactAmount.ZERO));
    }
}
