package cn.dancingsnow.neoecoae.api.math;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import org.jspecify.annotations.Nullable;

/**
 * Immutable non-negative arbitrary-precision unsigned integer backed by base-2^64 unsigned {@code long} limbs,
 * with zero {@link java.math.BigInteger} usage.
 *
 * <p><b>Fast path:</b> values strictly below {@code 2^64} (including all signed {@code long} amounts in
 * {@code [0, Long.MAX_VALUE]}) store only the primitive {@link #low} field with {@code extraLimbs == null}
 * — zero array allocation and native {@code long} arithmetic speed.
 *
 * <p><b>Canonical invariant:</b> {@code extraLimbs == null} iff the value fits in a single unsigned 64-bit limb;
 * otherwise {@code extraLimbs.length >= 1} and {@code extraLimbs[extraLimbs.length - 1] != 0L}.
 */
public final class ExactAmount implements Comparable<ExactAmount> {
    public static final int MAX_LIMBS = 1_000_000;
    public static final ExactAmount ZERO = new ExactAmount(0L, null);
    public static final ExactAmount ONE = new ExactAmount(1L, null);

    private static final long DECIMAL_BASE = 1_000_000_000L;
    private static final long LOW_INT_MASK = 0xFFFF_FFFFL;

    public static final Codec<ExactAmount> CODEC = Codec
        .either(Codec.STRING, Codec.LONG.listOf(0, MAX_LIMBS))
        .flatXmap(
            encoded -> encoded.map(
                decimal -> {
                    try {
                        return DataResult.success(parseDecimal(decimal));
                    } catch (IllegalArgumentException e) {
                        return DataResult.error(e::getMessage);
                    }
                },
                limbs -> {
                    try {
                        return DataResult.success(fromLimbs(limbs));
                    } catch (IllegalArgumentException e) {
                        return DataResult.error(e::getMessage);
                    }
                }
            ),
            value -> DataResult.success(Either.right(value.toLimbList()))
        );

    public static final StreamCodec<ByteBuf, ExactAmount> STREAM_CODEC = new StreamCodec<>() {
        @Override
        public ExactAmount decode(ByteBuf buf) {
            int count = ByteBufCodecs.VAR_INT.decode(buf);
            if (count < 0 || count > MAX_LIMBS) {
                throw new IllegalArgumentException("Invalid ExactAmount limb count: " + count);
            }
            if (count == 0) {
                return ZERO;
            }
            long lo = ByteBufCodecs.VAR_LONG.decode(buf);
            if (count == 1) {
                return ofUnsigned64(lo);
            }
            long[] extra = new long[count - 1];
            for (int i = 0; i < extra.length; i++) {
                extra[i] = ByteBufCodecs.VAR_LONG.decode(buf);
            }
            return fromLowAndExtra(lo, extra);
        }

        @Override
        public void encode(ByteBuf buf, ExactAmount value) {
            int count = value.limbCount();
            ByteBufCodecs.VAR_INT.encode(buf, count);
            if (count == 0) {
                return;
            }
            ByteBufCodecs.VAR_LONG.encode(buf, value.low);
            if (value.extraLimbs != null) {
                for (long limb : value.extraLimbs) {
                    ByteBufCodecs.VAR_LONG.encode(buf, limb);
                }
            }
        }
    };

    private final long low;
    private final long @Nullable [] extraLimbs;

    private ExactAmount(long low, long @Nullable [] extraLimbs) {
        this.low = low;
        this.extraLimbs = extraLimbs;
    }

    public static ExactAmount of(long value) {
        if (value < 0L) {
            throw new IllegalArgumentException("ExactAmount must be non-negative: " + value);
        }
        return ofUnsigned64(value);
    }

    public static ExactAmount ofUnsigned64(long unsignedLow) {
        if (unsignedLow == 0L) {
            return ZERO;
        }
        if (unsignedLow == 1L) {
            return ONE;
        }
        return new ExactAmount(unsignedLow, null);
    }

    public static ExactAmount ofUnsigned128(long high, long low) {
        if (high == 0L) {
            return ofUnsigned64(low);
        }
        return new ExactAmount(low, new long[]{high});
    }

    public static ExactAmount fromLimbs(long[] limbs) {
        Objects.requireNonNull(limbs, "limbs");
        int len = trimmedLength(limbs, limbs.length);
        if (len > MAX_LIMBS) {
            throw new IllegalArgumentException("Too many ExactAmount limbs: " + len);
        }
        if (len == 0) {
            return ZERO;
        }
        if (len == 1) {
            return ofUnsigned64(limbs[0]);
        }
        return new ExactAmount(limbs[0], Arrays.copyOfRange(limbs, 1, len));
    }

    public static ExactAmount fromLimbs(List<Long> limbs) {
        Objects.requireNonNull(limbs, "limbs");
        int len = limbs.size();
        while (len > 0 && limbs.get(len - 1) == 0L) {
            len--;
        }
        if (len > MAX_LIMBS) {
            throw new IllegalArgumentException("Too many ExactAmount limbs: " + len);
        }
        if (len == 0) {
            return ZERO;
        }
        if (len == 1) {
            return ofUnsigned64(limbs.getFirst());
        }
        long[] extra = new long[len - 1];
        for (int i = 1; i < len; i++) {
            extra[i - 1] = limbs.get(i);
        }
        return new ExactAmount(limbs.getFirst(), extra);
    }

    public static ExactAmount parseDecimal(String text) {
        Objects.requireNonNull(text, "text");
        int len = text.length();
        if (len == 0) {
            throw new IllegalArgumentException("ExactAmount text must not be empty");
        }
        if (len <= 18) {
            long acc = 0L;
            for (int i = 0; i < len; i++) {
                char c = text.charAt(i);
                if (c < '0' || c > '9') {
                    throw new NumberFormatException("Invalid unsigned integer: " + text);
                }
                acc = acc * 10L + (c - '0');
            }
            return ofUnsigned64(acc);
        }
        int firstChunkLen = len % 9;
        if (firstChunkLen == 0) {
            firstChunkLen = 9;
        }
        ExactAmount result = ofUnsigned64(parseDecimalChunk(text, 0, firstChunkLen));
        for (int offset = firstChunkLen; offset < len; offset += 9) {
            result = result.multiplyAddSmall(DECIMAL_BASE, parseDecimalChunk(text, offset, 9));
        }
        return result;
    }

    public boolean isZero() {
        return extraLimbs == null && low == 0L;
    }

    public boolean isPositive() {
        return extraLimbs != null || low != 0L;
    }

    public boolean fitsInLong() {
        return extraLimbs == null && low >= 0L;
    }

    public boolean fitsInUnsigned64() {
        return extraLimbs == null;
    }

    public boolean fitsInUnsigned128() {
        return extraLimbs == null || extraLimbs.length == 1;
    }

    public int limbCount() {
        if (extraLimbs != null) {
            return 1 + extraLimbs.length;
        }
        return low == 0L ? 0 : 1;
    }

    public long[] toLimbs() {
        int count = limbCount();
        if (count == 0) {
            return new long[0];
        }
        long[] out = new long[count];
        out[0] = low;
        if (extraLimbs != null) {
            System.arraycopy(extraLimbs, 0, out, 1, extraLimbs.length);
        }
        return out;
    }

    public List<Long> toLimbList() {
        int count = limbCount();
        if (count == 0) {
            return List.of();
        }
        List<Long> list = new ArrayList<>(count);
        list.add(low);
        if (extraLimbs != null) {
            for (long limb : extraLimbs) {
                list.add(limb);
            }
        }
        return list;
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

    public ExactAmount add(long delta) {
        if (delta < 0L) {
            throw new IllegalArgumentException("Delta must be non-negative: " + delta);
        }
        if (delta == 0L) {
            return this;
        }
        if (extraLimbs == null) {
            long sum = low + delta;
            if (Long.compareUnsigned(sum, low) < 0) {
                return new ExactAmount(sum, new long[]{1L});
            }
            return ofUnsigned64(sum);
        }
        return addUnsigned64(delta);
    }

    public ExactAmount add(ExactAmount other) {
        Objects.requireNonNull(other, "other");
        if (other.isZero()) {
            return this;
        }
        if (this.isZero()) {
            return other;
        }
        if (this.extraLimbs == null && other.extraLimbs == null) {
            long sum = this.low + other.low;
            if (Long.compareUnsigned(sum, this.low) < 0) {
                return new ExactAmount(sum, new long[]{1L});
            }
            return ofUnsigned64(sum);
        }
        return addMultiLimb(other);
    }

    private ExactAmount addMultiLimb(ExactAmount other) {
        if (other.extraLimbs == null) {
            return this.addUnsigned64(other.low);
        }
        if (this.extraLimbs == null) {
            return other.addUnsigned64(this.low);
        }

        long[] aExtra = this.extraLimbs;
        long[] bExtra = other.extraLimbs;
        long lo = this.low + other.low;
        long carry = Long.compareUnsigned(lo, this.low) < 0 ? 1L : 0L;

        // Fast path for 128-bit + 128-bit (single allocation, zero intermediate buffer).
        if (aExtra.length == 1 && bExtra.length == 1) {
            long a1 = aExtra[0];
            long b1 = bExtra[0];
            long sum1 = a1 + b1;
            long c1 = Long.compareUnsigned(sum1, a1) < 0 ? 1L : 0L;
            long hi = sum1 + carry;
            long c2 = Long.compareUnsigned(hi, sum1) < 0 ? 1L : 0L;
            if ((c1 | c2) == 0L) {
                return new ExactAmount(lo, new long[]{hi});
            }
            return new ExactAmount(lo, new long[]{hi, 1L});
        }

        int aLen = aExtra.length;
        int bLen = bExtra.length;
        int maxExtra = Math.max(aLen, bLen);
        long[] outExtra = new long[maxExtra];
        for (int i = 0; i < maxExtra; i++) {
            long a = i < aLen ? aExtra[i] : 0L;
            long b = i < bLen ? bExtra[i] : 0L;
            long sum = a + b;
            long c1 = Long.compareUnsigned(sum, a) < 0 ? 1L : 0L;
            long withCarry = sum + carry;
            long c2 = Long.compareUnsigned(withCarry, sum) < 0 ? 1L : 0L;
            outExtra[i] = withCarry;
            carry = c1 | c2;
        }
        if (carry != 0L) {
            if (maxExtra + 2 > MAX_LIMBS) {
                throw new IllegalArgumentException("ExactAmount limb overflow");
            }
            long[] grown = Arrays.copyOf(outExtra, maxExtra + 1);
            grown[maxExtra] = carry;
            return new ExactAmount(lo, grown);
        }
        return new ExactAmount(lo, outExtra);
    }

    public ExactAmount subtract(long delta) {
        if (delta < 0L) {
            throw new IllegalArgumentException("Delta must be non-negative: " + delta);
        }
        if (delta == 0L) {
            return this;
        }
        if (extraLimbs == null) {
            if (Long.compareUnsigned(low, delta) < 0) {
                throw new ArithmeticException("ExactAmount underflow: " + this + " - " + delta);
            }
            return ofUnsigned64(low - delta);
        }
        return subtractUnsigned64Unchecked(delta);
    }

    public ExactAmount subtract(ExactAmount other) {
        Objects.requireNonNull(other, "other");
        if (other.isZero()) {
            return this;
        }
        if (this.extraLimbs == null && other.extraLimbs == null) {
            if (Long.compareUnsigned(this.low, other.low) < 0) {
                throw new ArithmeticException("ExactAmount underflow: " + this + " - " + other);
            }
            return ofUnsigned64(this.low - other.low);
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
        if (this.extraLimbs == null && other.extraLimbs == null) {
            return Long.compareUnsigned(this.low, other.low) <= 0 ? ZERO : ofUnsigned64(this.low - other.low);
        }
        if (this.compareTo(other) <= 0) {
            return ZERO;
        }
        return subtractUnchecked(other);
    }

    public ExactAmount multiply(long factor) {
        if (factor < 0L) {
            throw new IllegalArgumentException("Factor must be non-negative: " + factor);
        }
        if (factor == 0L || isZero()) {
            return ZERO;
        }
        if (factor == 1L) {
            return this;
        }
        if (extraLimbs == null) {
            long lo = low * factor;
            long hi = Math.unsignedMultiplyHigh(low, factor);
            return hi == 0L ? ofUnsigned64(lo) : new ExactAmount(lo, new long[]{hi});
        }
        return multiplyAddSmall(factor, 0L);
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
        if (this.extraLimbs == null && other.extraLimbs == null) {
            long lo = this.low * other.low;
            long hi = Math.unsignedMultiplyHigh(this.low, other.low);
            return hi == 0L ? ofUnsigned64(lo) : new ExactAmount(lo, new long[]{hi});
        }
        if (other.extraLimbs == null) {
            return this.multiplyAddSmall(other.low, 0L);
        }
        if (this.extraLimbs == null) {
            return other.multiplyAddSmall(this.low, 0L);
        }

        int aLen = 1 + this.extraLimbs.length;
        int bLen = 1 + other.extraLimbs.length;
        if (aLen + bLen > MAX_LIMBS) {
            throw new IllegalArgumentException("ExactAmount multiplication exceeds MAX_LIMBS");
        }
        long[] acc = new long[aLen + bLen];
        for (int i = 0; i < aLen; i++) {
            long a = this.limbAt(i);
            long carry = 0L;
            for (int j = 0; j < bLen; j++) {
                long b = other.limbAt(j);
                long prodLo = a * b;
                long prodHi = Math.unsignedMultiplyHigh(a, b);

                long sum1 = acc[i + j] + prodLo;
                long c1 = Long.compareUnsigned(sum1, acc[i + j]) < 0 ? 1L : 0L;
                long sum2 = sum1 + carry;
                long c2 = Long.compareUnsigned(sum2, sum1) < 0 ? 1L : 0L;
                acc[i + j] = sum2;

                carry = prodHi + c1 + c2;
            }
            int k = i + bLen;
            while (carry != 0L) {
                long sum = acc[k] + carry;
                carry = Long.compareUnsigned(sum, acc[k]) < 0 ? 1L : 0L;
                acc[k] = sum;
                k++;
            }
        }
        return fromNormalizedArray(acc, trimmedLength(acc, acc.length));
    }

    public ExactAmount divideFloor(ExactAmount divisor) {
        Objects.requireNonNull(divisor, "divisor");
        if (divisor.isZero()) {
            throw new ArithmeticException("Division by zero");
        }
        if (isZero()) {
            return ZERO;
        }
        if (this.extraLimbs == null && divisor.extraLimbs == null) {
            return ofUnsigned64(Long.divideUnsigned(this.low, divisor.low));
        }
        int cmp = this.compareTo(divisor);
        if (cmp < 0) {
            return ZERO;
        }
        if (cmp == 0) {
            return ONE;
        }
        return divideAndRemainder(divisor)[0];
    }

    public ExactAmount divideCeil(ExactAmount divisor) {
        Objects.requireNonNull(divisor, "divisor");
        if (divisor.isZero()) {
            throw new ArithmeticException("Division by zero");
        }
        if (isZero()) {
            return ZERO;
        }
        if (this.extraLimbs == null && divisor.extraLimbs == null) {
            long q = Long.divideUnsigned(this.low, divisor.low);
            long r = Long.remainderUnsigned(this.low, divisor.low);
            return r == 0L ? ofUnsigned64(q) : ofUnsigned64(q).add(1L);
        }
        int cmp = this.compareTo(divisor);
        if (cmp <= 0) {
            return ONE;
        }
        ExactAmount[] qr = divideAndRemainder(divisor);
        return qr[1].isZero() ? qr[0] : qr[0].add(1L);
    }

    public ExactAmount[] divideAndRemainder(ExactAmount divisor) {
        Objects.requireNonNull(divisor, "divisor");
        if (divisor.isZero()) {
            throw new ArithmeticException("Division by zero");
        }
        if (isZero()) {
            return new ExactAmount[]{ZERO, ZERO};
        }
        if (this.extraLimbs == null && divisor.extraLimbs == null) {
            long q = Long.divideUnsigned(this.low, divisor.low);
            long r = Long.remainderUnsigned(this.low, divisor.low);
            return new ExactAmount[]{ofUnsigned64(q), ofUnsigned64(r)};
        }
        int cmp = this.compareTo(divisor);
        if (cmp < 0) {
            return new ExactAmount[]{ZERO, this};
        }
        if (cmp == 0) {
            return new ExactAmount[]{ONE, ZERO};
        }
        return divideMultiLimb(this.toLimbs(), divisor.toLimbs());
    }

    public ExactAmount min(ExactAmount other) {
        return this.compareTo(other) <= 0 ? this : other;
    }

    public ExactAmount max(ExactAmount other) {
        return this.compareTo(other) >= 0 ? this : other;
    }

    public int compareTo(long value) {
        if (value < 0L) {
            throw new IllegalArgumentException("Value must be non-negative: " + value);
        }
        if (extraLimbs != null) {
            return 1;
        }
        return Long.compareUnsigned(low, value);
    }

    @Override
    public int compareTo(ExactAmount other) {
        Objects.requireNonNull(other, "other");
        if (this == other) {
            return 0;
        }
        int lenA = this.extraLimbs == null ? 0 : this.extraLimbs.length;
        int lenB = other.extraLimbs == null ? 0 : other.extraLimbs.length;
        if (lenA != lenB) {
            return Integer.compare(lenA, lenB);
        }
        for (int i = lenA - 1; i >= 0; i--) {
            int c = Long.compareUnsigned(this.extraLimbs[i], other.extraLimbs[i]);
            if (c != 0) {
                return c;
            }
        }
        return Long.compareUnsigned(this.low, other.low);
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }
        if (!(obj instanceof ExactAmount other)) {
            return false;
        }
        return this.low == other.low && Arrays.equals(this.extraLimbs, other.extraLimbs);
    }

    @Override
    public int hashCode() {
        int h = Long.hashCode(low);
        return extraLimbs == null ? h : 31 * h + Arrays.hashCode(extraLimbs);
    }

    @Override
    public String toString() {
        if (extraLimbs == null) {
            return low >= 0L ? Long.toString(low) : Long.toUnsignedString(low);
        }
        long[] current = toLimbs();
        int currentLen = current.length;
        int[] chunks = new int[Math.max(2, currentLen * 3)];
        int chunkCount = 0;
        while (currentLen > 0) {
            long remainder = 0L;
            for (int i = currentLen - 1; i >= 0; i--) {
                long limb = current[i];
                long high = (remainder << 32) | (limb >>> 32);
                long qHigh = high / DECIMAL_BASE;
                remainder = high % DECIMAL_BASE;
                long loPart = (remainder << 32) | (limb & LOW_INT_MASK);
                long qLow = loPart / DECIMAL_BASE;
                remainder = loPart % DECIMAL_BASE;
                current[i] = (qHigh << 32) | qLow;
            }
            if (chunkCount == chunks.length) {
                chunks = Arrays.copyOf(chunks, chunks.length * 2);
            }
            chunks[chunkCount++] = (int) remainder;
            while (currentLen > 0 && current[currentLen - 1] == 0L) {
                currentLen--;
            }
        }
        StringBuilder sb = new StringBuilder(chunkCount * 9);
        sb.append(chunks[chunkCount - 1]);
        for (int i = chunkCount - 2; i >= 0; i--) {
            appendPaddedChunk(sb, chunks[i]);
        }
        return sb.toString();
    }

    private long limbAt(int index) {
        return index == 0 ? low : extraLimbs[index - 1];
    }

    private ExactAmount addUnsigned64(long unsignedDelta) {
        long sumLow = low + unsignedDelta;
        if (Long.compareUnsigned(sumLow, low) >= 0) {
            return new ExactAmount(sumLow, extraLimbs);
        }
        long[] nextExtra = extraLimbs.clone();
        int i = 0;
        while (i < nextExtra.length && nextExtra[i] == -1L) {
            nextExtra[i++] = 0L;
        }
        if (i == nextExtra.length) {
            if (nextExtra.length + 2 > MAX_LIMBS) {
                throw new IllegalArgumentException("ExactAmount overflow beyond MAX_LIMBS");
            }
            nextExtra = Arrays.copyOf(nextExtra, nextExtra.length + 1);
            nextExtra[nextExtra.length - 1] = 1L;
        } else {
            nextExtra[i]++;
        }
        return new ExactAmount(sumLow, nextExtra);
    }

    private ExactAmount subtractUnsigned64Unchecked(long unsignedDelta) {
        long diffLow = low - unsignedDelta;
        if (Long.compareUnsigned(low, unsignedDelta) >= 0) {
            return new ExactAmount(diffLow, extraLimbs);
        }
        long[] nextExtra = extraLimbs.clone();
        int i = 0;
        while (i < nextExtra.length && nextExtra[i] == 0L) {
            nextExtra[i++] = -1L;
        }
        nextExtra[i]--;
        return fromLowAndExtra(diffLow, nextExtra);
    }

    private ExactAmount subtractUnchecked(ExactAmount other) {
        if (other.extraLimbs == null) {
            return this.subtractUnsigned64Unchecked(other.low);
        }
        int aLen = 1 + this.extraLimbs.length;
        int bLen = 1 + other.extraLimbs.length;
        long[] out = new long[aLen];
        long borrow = 0L;
        for (int i = 0; i < aLen; i++) {
            long a = this.limbAt(i);
            long b = i < bLen ? other.limbAt(i) : 0L;
            long diff = a - b - borrow;
            boolean nextBorrow = borrow == 0L
                ? Long.compareUnsigned(a, b) < 0
                : Long.compareUnsigned(a, b) <= 0;
            out[i] = diff;
            borrow = nextBorrow ? 1L : 0L;
        }
        return fromNormalizedArray(out, trimmedLength(out, aLen));
    }

    private ExactAmount multiplyAddSmall(long unsignedMultiplier, long unsignedAddend) {
        if (isZero()) {
            return ofUnsigned64(unsignedAddend);
        }
        int len = limbCount();
        long[] out = new long[len + 1];
        long carry = unsignedAddend;
        for (int i = 0; i < len; i++) {
            long limb = limbAt(i);
            long prodLo = limb * unsignedMultiplier;
            long prodHi = Math.unsignedMultiplyHigh(limb, unsignedMultiplier);
            long withCarry = prodLo + carry;
            if (Long.compareUnsigned(withCarry, prodLo) < 0) {
                prodHi++;
            }
            out[i] = withCarry;
            carry = prodHi;
        }
        out[len] = carry;
        int finalLen = carry != 0L ? len + 1 : trimmedLength(out, len);
        return fromNormalizedArray(out, finalLen);
    }

    private static ExactAmount[] divideMultiLimb(long[] dividend, long[] divisor) {
        int n = dividend.length;
        int m = divisor.length;
        long[] quotient = new long[n];
        long[] remainder = new long[m + 1];
        int remLen = 0;

        int totalBits = bitLength(dividend, n);
        for (int bit = totalBits - 1; bit >= 0; bit--) {
            // remainder = (remainder << 1) | bit(dividend, bit)
            long carry = (dividend[bit >>> 6] >>> (bit & 63)) & 1L;
            for (int i = 0; i < remLen; i++) {
                long nextCarry = remainder[i] >>> 63;
                remainder[i] = (remainder[i] << 1) | carry;
                carry = nextCarry;
            }
            if (carry != 0L) {
                remainder[remLen++] = carry;
            }
            if (compareArrays(remainder, remLen, divisor, m) >= 0) {
                long borrow = 0L;
                for (int i = 0; i < remLen; i++) {
                    long a = remainder[i];
                    long b = i < m ? divisor[i] : 0L;
                    long diff = a - b - borrow;
                    boolean nextBorrow = borrow == 0L
                        ? Long.compareUnsigned(a, b) < 0
                        : Long.compareUnsigned(a, b) <= 0;
                    remainder[i] = diff;
                    borrow = nextBorrow ? 1L : 0L;
                }
                while (remLen > 0 && remainder[remLen - 1] == 0L) {
                    remLen--;
                }
                quotient[bit >>> 6] |= 1L << (bit & 63);
            }
        }
        return new ExactAmount[]{
            fromNormalizedArray(quotient, trimmedLength(quotient, n)),
            fromNormalizedArray(remainder, remLen)
        };
    }

    private static int bitLength(long[] limbs, int len) {
        if (len == 0) {
            return 0;
        }
        return ((len - 1) << 6) + (64 - Long.numberOfLeadingZeros(limbs[len - 1]));
    }

    private static int compareArrays(long[] a, int lenA, long[] b, int lenB) {
        if (lenA != lenB) {
            return Integer.compare(lenA, lenB);
        }
        for (int i = lenA - 1; i >= 0; i--) {
            int c = Long.compareUnsigned(a[i], b[i]);
            if (c != 0) {
                return c;
            }
        }
        return 0;
    }

    private static ExactAmount fromLowAndExtra(long low, long[] extra) {
        int extraLen = trimmedLength(extra, extra.length);
        if (extraLen == 0) {
            return ofUnsigned64(low);
        }
        long[] canonical = extraLen == extra.length ? extra : Arrays.copyOf(extra, extraLen);
        return new ExactAmount(low, canonical);
    }

    private static ExactAmount fromNormalizedArray(long[] limbs, int len) {
        if (len == 0) {
            return ZERO;
        }
        if (len == 1) {
            return ofUnsigned64(limbs[0]);
        }
        if (len > MAX_LIMBS) {
            throw new IllegalArgumentException("Too many ExactAmount limbs: " + len);
        }
        return new ExactAmount(limbs[0], Arrays.copyOfRange(limbs, 1, len));
    }

    private static int trimmedLength(long[] limbs, int length) {
        int len = length;
        while (len > 0 && limbs[len - 1] == 0L) {
            len--;
        }
        return len;
    }

    private static int parseDecimalChunk(String text, int offset, int length) {
        int result = 0;
        int end = offset + length;
        for (int i = offset; i < end; i++) {
            char digit = text.charAt(i);
            if (digit < '0' || digit > '9') {
                throw new NumberFormatException("Invalid unsigned integer: " + text);
            }
            result = result * 10 + (digit - '0');
        }
        return result;
    }

    private static void appendPaddedChunk(StringBuilder out, int chunk) {
        int divisor = 100_000_000;
        while (divisor > 0) {
            out.append((char) ('0' + chunk / divisor));
            chunk %= divisor;
            divisor /= 10;
        }
    }
}
