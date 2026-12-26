package cn.dancingsnow.neoecoae.api.math;

import java.math.BigInteger;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * Immutable non-negative exact integer amount with three internal representations:
 * signed {@code long} fast path, unsigned 128-bit integer, and {@link BigInteger} overflow.
 *
 * <p>Canonical invariant: {@code big != null} iff the value is {@code >= 2^128}.
 * This keeps {@link #equals}, {@link #hashCode}, and {@link #compareTo} exact and allocation-free
 * for values that fit within 128 bits.
 */
public final class ExactAmount implements Comparable<ExactAmount> {
    public static final ExactAmount ZERO = new ExactAmount(0L, 0L, null);
    public static final ExactAmount ONE = new ExactAmount(0L, 1L, null);

    private static final BigInteger TWO_POW_64 = BigInteger.ONE.shiftLeft(64);
    private static final BigInteger TWO_POW_128 = BigInteger.ONE.shiftLeft(128);
    private static final BigInteger MASK_64 = TWO_POW_64.subtract(BigInteger.ONE);

    private final long high;
    private final long low;
    private final @Nullable BigInteger big;

    private ExactAmount(long high, long low, @Nullable BigInteger big) {
        this.high = high;
        this.low = low;
        this.big = big;
    }

    public static ExactAmount of(long value) {
        if (value < 0L) {
            throw new IllegalArgumentException("ExactAmount must be non-negative: " + value);
        }
        if (value == 0L) {
            return ZERO;
        }
        if (value == 1L) {
            return ONE;
        }
        return new ExactAmount(0L, value, null);
    }

    public static ExactAmount ofUnsigned128(long high, long low) {
        if (high == 0L) {
            if (low == 0L) {
                return ZERO;
            }
            if (low == 1L) {
                return ONE;
            }
        }
        return new ExactAmount(high, low, null);
    }

    public static ExactAmount of(BigInteger value) {
        Objects.requireNonNull(value, "value");
        int sign = value.signum();
        if (sign < 0) {
            throw new IllegalArgumentException("ExactAmount must be non-negative: " + value);
        }
        if (sign == 0) {
            return ZERO;
        }
        if (value.equals(BigInteger.ONE)) {
            return ONE;
        }
        if (value.bitLength() <= 128) {
            long lo = value.longValue();
            long hi = value.shiftRight(64).longValue();
            return new ExactAmount(hi, lo, null);
        }
        return new ExactAmount(0L, 0L, value);
    }

    public static ExactAmount parseDecimal(String text) {
        Objects.requireNonNull(text, "text");
        if (text.isEmpty()) {
            throw new IllegalArgumentException("ExactAmount text must not be empty");
        }
        if (text.length() <= 18 && text.charAt(0) != '+') {
            return of(Long.parseLong(text));
        }
        return of(new BigInteger(text));
    }

    public boolean isZero() {
        return big == null && high == 0L && low == 0L;
    }

    public boolean isPositive() {
        return !isZero();
    }

    public boolean fitsInLong() {
        return big == null && high == 0L && low >= 0L;
    }

    public boolean fitsInUnsigned128() {
        return big == null;
    }

    public long toLongClamped() {
        return fitsInLong() ? low : Long.MAX_VALUE;
    }

    public long toLongExact() {
        if (!fitsInLong()) {
            throw new ArithmeticException("ExactAmount exceeds Long.MAX_VALUE: " + this);
        }
        return low;
    }

    public BigInteger toBigInteger() {
        if (big != null) {
            return big;
        }
        if (high == 0L && low >= 0L) {
            return BigInteger.valueOf(low);
        }
        BigInteger lo = unsignedLongToBigInteger(low);
        if (high == 0L) {
            return lo;
        }
        return unsignedLongToBigInteger(high).shiftLeft(64).add(lo);
    }

    public ExactAmount add(long delta) {
        if (delta < 0L) {
            throw new IllegalArgumentException("Delta must be non-negative: " + delta);
        }
        if (delta == 0L) {
            return this;
        }
        return add(of(delta));
    }

    public ExactAmount add(ExactAmount other) {
        Objects.requireNonNull(other, "other");
        if (other.isZero()) {
            return this;
        }
        if (this.isZero()) {
            return other;
        }
        if (this.big != null || other.big != null) {
            return of(this.toBigInteger().add(other.toBigInteger()));
        }
        long sumLow = this.low + other.low;
        long carry = Long.compareUnsigned(sumLow, this.low) < 0 ? 1L : 0L;
        long sumHigh = this.high + other.high;
        boolean overflowHigh = Long.compareUnsigned(sumHigh, this.high) < 0;
        long finalHigh = sumHigh + carry;
        boolean overflowCarry = carry != 0L && finalHigh == 0L;
        if (overflowHigh || overflowCarry) {
            return of(TWO_POW_128
                .add(unsignedLongToBigInteger(finalHigh).shiftLeft(64))
                .add(unsignedLongToBigInteger(sumLow)));
        }
        return ofUnsigned128(finalHigh, sumLow);
    }

    public ExactAmount subtract(ExactAmount other) {
        Objects.requireNonNull(other, "other");
        if (other.isZero()) {
            return this;
        }
        if (this.compareTo(other) < 0) {
            throw new ArithmeticException("ExactAmount underflow: " + this + " - " + other);
        }
        return subtractUnchecked(other);
    }

    public ExactAmount subtractSaturating(ExactAmount other) {
        Objects.requireNonNull(other, "other");
        if (other.isZero()) {
            return this;
        }
        if (this.compareTo(other) <= 0) {
            return ZERO;
        }
        return subtractUnchecked(other);
    }

    private ExactAmount subtractUnchecked(ExactAmount other) {
        if (this.big != null || other.big != null) {
            return of(this.toBigInteger().subtract(other.toBigInteger()));
        }
        long borrow = Long.compareUnsigned(this.low, other.low) < 0 ? 1L : 0L;
        long diffLow = this.low - other.low;
        long diffHigh = this.high - other.high - borrow;
        return ofUnsigned128(diffHigh, diffLow);
    }

    public ExactAmount multiply(long factor) {
        if (factor < 0L) {
            throw new IllegalArgumentException("Factor must be non-negative: " + factor);
        }
        if (factor == 0L || this.isZero()) {
            return ZERO;
        }
        if (factor == 1L) {
            return this;
        }
        return multiply(of(factor));
    }

    public ExactAmount multiply(ExactAmount other) {
        Objects.requireNonNull(other, "other");
        if (this.isZero() || other.isZero()) {
            return ZERO;
        }
        if (this.equals(ONE)) {
            return other;
        }
        if (other.equals(ONE)) {
            return this;
        }
        if (this.big != null || other.big != null) {
            return of(this.toBigInteger().multiply(other.toBigInteger()));
        }
        // Fast exact 64x64 -> 128 path.
        if (this.high == 0L && other.high == 0L) {
            long lo = this.low * other.low;
            long hi = Math.unsignedMultiplyHigh(this.low, other.low);
            return ofUnsigned128(hi, lo);
        }
        if (this.high != 0L && other.high != 0L) {
            return of(this.toBigInteger().multiply(other.toBigInteger()));
        }
        // One operand has high != 0, the other has high == 0.
        long aHi = this.high != 0L ? this.high : other.high;
        long aLo = this.high != 0L ? this.low : other.low;
        long bLo = this.high != 0L ? other.low : this.low;

        long hiMulHigh = Math.unsignedMultiplyHigh(aHi, bLo);
        if (hiMulHigh != 0L) {
            return of(this.toBigInteger().multiply(other.toBigInteger()));
        }
        long loProduct = aLo * bLo;
        long loCarry = Math.unsignedMultiplyHigh(aLo, bLo);
        long hiProduct = aHi * bLo;
        long finalHigh = hiProduct + loCarry;
        if (Long.compareUnsigned(finalHigh, hiProduct) < 0) {
            return of(this.toBigInteger().multiply(other.toBigInteger()));
        }
        return ofUnsigned128(finalHigh, loProduct);
    }

    public ExactAmount divideFloor(ExactAmount divisor) {
        Objects.requireNonNull(divisor, "divisor");
        if (divisor.isZero()) {
            throw new ArithmeticException("Division by zero");
        }
        if (this.isZero()) {
            return ZERO;
        }
        if (this.fitsInLong() && divisor.fitsInLong()) {
            return of(this.low / divisor.low);
        }
        return of(this.toBigInteger().divide(divisor.toBigInteger()));
    }

    public ExactAmount divideCeil(ExactAmount divisor) {
        Objects.requireNonNull(divisor, "divisor");
        if (divisor.isZero()) {
            throw new ArithmeticException("Division by zero");
        }
        if (this.isZero()) {
            return ZERO;
        }
        if (this.fitsInLong() && divisor.fitsInLong()) {
            long q = this.low / divisor.low;
            long r = this.low % divisor.low;
            return of(r == 0L ? q : q + 1L);
        }
        BigInteger[] qr = this.toBigInteger().divideAndRemainder(divisor.toBigInteger());
        return of(qr[1].signum() == 0 ? qr[0] : qr[0].add(BigInteger.ONE));
    }

    public ExactAmount min(ExactAmount other) {
        return this.compareTo(other) <= 0 ? this : other;
    }

    public ExactAmount max(ExactAmount other) {
        return this.compareTo(other) >= 0 ? this : other;
    }

    @Override
    public int compareTo(ExactAmount other) {
        Objects.requireNonNull(other, "other");
        if (this == other) {
            return 0;
        }
        if (this.big != null) {
            return other.big != null ? this.big.compareTo(other.big) : 1;
        }
        if (other.big != null) {
            return -1;
        }
        int hiCmp = Long.compareUnsigned(this.high, other.high);
        return hiCmp != 0 ? hiCmp : Long.compareUnsigned(this.low, other.low);
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }
        if (!(obj instanceof ExactAmount other)) {
            return false;
        }
        if (this.big != null || other.big != null) {
            return Objects.equals(this.big, other.big);
        }
        return this.high == other.high && this.low == other.low;
    }

    @Override
    public int hashCode() {
        if (big != null) {
            return big.hashCode();
        }
        return 31 * Long.hashCode(high) + Long.hashCode(low);
    }

    @Override
    public String toString() {
        if (fitsInLong()) {
            return Long.toString(low);
        }
        return toBigInteger().toString();
    }

    private static BigInteger unsignedLongToBigInteger(long value) {
        if (value >= 0L) {
            return BigInteger.valueOf(value);
        }
        return BigInteger.valueOf(value & Long.MAX_VALUE).setBit(63);
    }
}
