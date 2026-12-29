package cn.dancingsnow.neoecoae.blocks.entity;

import appeng.api.crafting.IPatternDetails;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import org.jetbrains.annotations.Nullable;

/** Exact quantities for pattern inputs, batch portions and FE payments. */
final class LargeWorkstationProcessing {
    private LargeWorkstationProcessing() {}

    /** Fractions carry across ticks, refills, portions and saves. */
    record FluxPayment(long amount, long remainder) {}

    static FluxPayment fluxPayment(long energyPerCraft, long work, int ticks, long remainder) {
        if (energyPerCraft < 0 || work < 0 || ticks <= 0 || remainder < 0 || remainder >= ticks) {
            throw new IllegalArgumentException("Invalid processing payment");
        }

        if (ticks == 1) {
            return new FluxPayment(Math.multiplyExact(energyPerCraft, work), 0L);
        }

        var result = BigInteger.valueOf(energyPerCraft)
                .multiply(BigInteger.valueOf(work))
                .add(BigInteger.valueOf(remainder))
                .divideAndRemainder(BigInteger.valueOf(ticks));
        return new FluxPayment(result[0].longValueExact(), result[1].longValueExact());
    }

    /** Apply the locked batch tier after pattern scaling; tier 9 always takes one tick. */
    static int duration(int ticks, long multiplier, LargeWorkstationOverclock profile) {
        if (profile.coolingTier() == 9) {
            return 1;
        }
        int divisor = switch (profile.coolingTier()) {
            case 2 -> 2; // Displayed as tier 4; shared cooling recipes use max_overclock = 2.
            case 6 -> 5;
            default -> 1;
        };
        long scaled = Math.multiplyExact((long) ticks, multiplier);
        return Math.toIntExact(Math.max(1L, Math.ceilDiv(scaled, divisor)));
    }

    static long portionAmount(long amount, long count, long totalCount) {
        // Scaled batches can exceed Integer.MAX_VALUE even when each dispatch fits an int.
        long remainder = amount % totalCount;
        if (remainder != 0 && count > Long.MAX_VALUE / remainder) {
            return BigInteger.valueOf(amount).multiply(BigInteger.valueOf(count))
                    .divide(BigInteger.valueOf(totalCount)).longValueExact();
        }
        return amount / totalCount * count + remainder * count / totalCount;
    }

    static KeyCounter counterPortion(KeyCounter total, long count, long totalCount) {
        KeyCounter result = new KeyCounter();
        for (var entry : total) {
            long amount = portionAmount(entry.getLongValue(), count, totalCount);
            if (amount > 0) {
                result.add(entry.getKey(), amount);
            }
        }
        return result;
    }

    static KeyCounter addCountersExact(KeyCounter first, KeyCounter second) {
        KeyCounter result = new KeyCounter();
        result.addAll(first);
        for (var entry : second) {
            result.set(entry.getKey(), Math.addExact(result.get(entry.getKey()), entry.getLongValue()));
        }
        return result;
    }

    static boolean sameCounter(KeyCounter expected, @Nullable KeyCounter actual) {
        if (actual == null) {
            return false;
        }
        for (var entry : expected) {
            if (actual.get(entry.getKey()) != entry.getLongValue()) {
                return false;
            }
        }
        for (var entry : actual) {
            if (expected.get(entry.getKey()) != entry.getLongValue()) {
                return false;
            }
        }
        return true;
    }

    @Nullable
    static KeyCounter collectInputTotals(IPatternDetails pattern, @Nullable KeyCounter[] holders) {
        KeyCounter result = new KeyCounter();
        if (holders != null) {
            for (KeyCounter holder : holders) {
                if (holder != null) {
                    result.addAll(holder);
                }
            }
            return result;
        }
        var inputs = pattern.getInputs();
        if (inputs == null) {
            return null;
        }
        for (var input : inputs) {
            if (input == null || input.getMultiplier() <= 0L) {
                return null;
            }
            var possible = input.getPossibleInputs();
            if (possible == null || possible.length == 0 || possible[0] == null
                    || possible[0].what() == null || possible[0].amount() <= 0L) {
                return null;
            }
            var template = possible[0];
            try {
                long amount = Math.multiplyExact(template.amount(), input.getMultiplier());
                result.set(template.what(), Math.addExact(result.get(template.what()), amount));
            } catch (ArithmeticException overflow) {
                return null;
            }
        }
        return result;
    }

    @Nullable
    static KeyCounter divideCounter(KeyCounter total, long divisor) {
        KeyCounter result = new KeyCounter();
        for (var entry : total) {
            long amount = entry.getLongValue();
            if (amount <= 0L || amount % divisor != 0L) {
                return null;
            }
            result.add(entry.getKey(), amount / divisor);
        }
        return result;
    }

    @Nullable
    static KeyCounter collectPatternOutputs(IPatternDetails pattern) {
        KeyCounter result = new KeyCounter();
        var outputs = pattern.getOutputs();
        if (outputs == null || outputs.isEmpty()) {
            return null;
        }
        for (var output : outputs) {
            if (output == null || output.what() == null || output.amount() <= 0L) {
                return null;
            }
            try {
                result.set(output.what(), Math.addExact(result.get(output.what()), output.amount()));
            } catch (ArithmeticException overflow) {
                return null;
            }
        }
        return result;
    }

    @Nullable
    static KeyCounter batchOutputs(
            IPatternDetails pattern,
            @Nullable KeyCounter[] holders,
            KeyCounter outputPerCraft,
            long craftCount
    ) {
        if (holders == null && craftCount == 1) {
            return outputPerCraft;
        }
        KeyCounter outputs;
        try {
            outputs = scaleCounter(outputPerCraft, craftCount);
        } catch (ArithmeticException overflow) {
            return null;
        }
        if (holders == null) {
            return outputs;
        }

        var inputs = pattern.getInputs();
        if (inputs == null || inputs.length != holders.length) {
            return null;
        }
        for (int slot = 0; slot < inputs.length; slot++) {
            var input = inputs[slot];
            var holder = holders[slot];
            if (input == null || holder == null) {
                return null;
            }
            for (var entry : holder) {
                var remainder = input.getRemainingKey(entry.getKey());
                if (remainder == null) {
                    continue;
                }
                long unit = templateAmount(input, entry.getKey());
                if (unit <= 0L || entry.getLongValue() % unit != 0L) {
                    return null;
                }
                long quantity = entry.getLongValue() / unit;
                try {
                    outputs.set(remainder, Math.addExact(outputs.get(remainder), quantity));
                } catch (ArithmeticException overflow) {
                    return null;
                }
            }
        }
        return outputs;
    }

    private static long templateAmount(IPatternDetails.IInput input, AEKey actual) {
        long exact = 0L;
        GenericStack[] possible = input.getPossibleInputs();
        if (possible == null) {
            return 0L;
        }
        for (GenericStack candidate : possible) {
            if (candidate != null && candidate.what() != null && candidate.what().equals(actual)) {
                if (exact != 0L && exact != candidate.amount()) {
                    return 0L;
                }
                exact = candidate.amount();
            }
        }
        if (exact != 0L) {
            return exact;
        }
        for (GenericStack candidate : possible) {
            if (candidate != null && candidate.what() != null
                    && candidate.what().getPrimaryKey().equals(actual.getPrimaryKey())) {
                if (exact != 0L && exact != candidate.amount()) {
                    return 0L;
                }
                exact = candidate.amount();
            }
        }
        return exact;
    }

    static KeyCounter scaleCounter(KeyCounter source, long multiplier) {
        KeyCounter result = new KeyCounter();
        for (var entry : source) {
            result.add(entry.getKey(), Math.multiplyExact(entry.getLongValue(), multiplier));
        }
        return result;
    }

    static boolean isCounterEmpty(KeyCounter counter) {
        for (var entry : counter) {
            if (entry.getLongValue() != 0L) {
                return false;
            }
        }
        return true;
    }

    static List<GenericStack> counterEntries(KeyCounter counter) {
        List<GenericStack> result = new ArrayList<>();
        for (var entry : counter) {
            if (entry.getLongValue() > 0L) {
                result.add(new GenericStack(entry.getKey(), entry.getLongValue()));
            }
        }
        return result;
    }
}
