package cn.dancingsnow.neoecoae.grid.crafting.execution.fastpath.state;

import cn.dancingsnow.neoecoae.integration.ae2.keyreuse.ECOKeyFactory;

import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.nbt.ByteTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.LongTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.ShortTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import cn.dancingsnow.neoecoae.grid.crafting.execution.fastpath.ECOBatchCraftingHelper;
import cn.dancingsnow.neoecoae.grid.crafting.execution.fastpath.verify.ECOFastPathStacks;
import cn.dancingsnow.neoecoae.grid.crafting.execution.fastpath.state.reusable.ECOReusableStateModel;

/** Linear count/identity state for reusable items whose observed state is not a durability mutation. */
public final class ECOStateTransitionBatchModel implements ECOReusableStateModel {
    // These vanilla fields correspond to dedicated item components in the source version. Their changes must
    // not be mistaken for an affine custom-data counter just because 1.20 stores both in the same root tag.
    private static final java.util.Set<String> FIXED_ITEM_TAGS = java.util.Set.of(
        "Damage", "Unbreakable", "Enchantments", "StoredEnchantments", "display", "HideFlags", "RepairCost",
        "CustomModelData", "AttributeModifiers", "CanDestroy", "CanPlaceOn", "BlockEntityTag", "BlockStateTag",
        "EntityTag", "SkullOwner", "Trim", "Potion", "CustomPotionEffects", "CustomPotionColor", "BucketVariantTag",
        "map", "map_scale_direction", "map_to_lock", "Decorations", "Charged", "ChargedProjectiles", "Fireworks",
        "Explosion", "LodestonePos", "LodestoneDimension", "LodestoneTracked", "instrument", "pages", "filtered_pages",
        "title", "filtered_title", "author", "generation", "resolved", "Recipes", "Items"
    );
    private final List<Transition> transitions;
    private final long maxBatchSize;

    private ECOStateTransitionBatchModel(List<Transition> transitions) {
        this.transitions = transitions;
        long max = Long.MAX_VALUE;
        for (Transition transition : transitions) max = Math.min(max, transition.maxCrafts());
        this.maxBatchSize = max;
    }

    public static Optional<ECOStateTransitionBatchModel> analyze(List<ItemStack> before, List<ItemStack> after) {
        if (before.size() != after.size()) return Optional.empty();
        List<Transition> found = new ArrayList<>();
        for (int i = 0; i < before.size(); i++) {
            ItemStack initial = before.get(i);
            ItemStack result = after.get(i);
            if (initial == null || result == null || initial.isEmpty() || result.isEmpty()
                    || !ItemStack.isSameItem(initial, result)) continue;
            boolean unchanged = ItemStack.isSameItemSameTags(initial, result);
            if (initial.isDamageableItem() && !unchanged) continue;
            NumericCompoundDelta customDataDelta = null;
            if (!unchanged) {
                customDataDelta = NumericCompoundDelta.analyze(initial, result).orElse(null);
                if (customDataDelta == null) return Optional.empty();
            }
            long delta = (long) result.getCount() - initial.getCount();
            long maxCrafts = delta >= 0L ? Long.MAX_VALUE : initial.getCount() / -delta;
            found.add(new Transition(initial.copy(), result.copy(), delta, maxCrafts, customDataDelta));
        }
        return found.isEmpty() ? Optional.empty() : Optional.of(new ECOStateTransitionBatchModel(found));
    }

    @Override
    public long maxBatchSize() {
        return maxBatchSize;
    }

    @Override
    public List<GenericStack> batchInputs(List<GenericStack> ordinaryInputs, long crafts) {
        KeyCounter counter = new KeyCounter();
        for (GenericStack stack : ordinaryInputs) {
            if (!matchesInitial(stack.what())) counter.add(stack.what(), Math.multiplyExact(stack.amount(), crafts));
        }
        for (Transition transition : transitions) {
            GenericStack initial = ECOKeyFactory.fromItemStack(transition.initial.copyWithCount(1));
            counter.add(initial.what(), transition.initial.getCount());
        }
        return ECOFastPathStacks.copyCounter(counter);
    }

    @Override
    public List<GenericStack> batchRemainders(List<GenericStack> ordinaryRemainders, long crafts) {
        var returnedStates = transitions.stream()
                .map(transition -> ECOKeyFactory.fromItemStack(transition.observedResult()))
                .toList();
        var counter = new KeyCounter();
        for (var stack : ECOBatchCraftingHelper.subtract(ordinaryRemainders, returnedStates)) {
            counter.set(stack.what(), Math.multiplyExact(stack.amount(), crafts));
        }

        for (Transition transition : transitions) {
            long finalCount = Math.addExact(transition.initial.getCount(),
                Math.multiplyExact(transition.countDelta, crafts));
            if (finalCount > 0L) {
                ItemStack finalStack = transition.apply(crafts);
                GenericStack result = ECOKeyFactory.fromItemStack(finalStack.copyWithCount(1));
                counter.set(result.what(), Math.addExact(counter.get(result.what()), finalCount));
            }
        }
        return ECOFastPathStacks.copyCounter(counter);
    }

    @Override
    public boolean requiresSecondStepProof() {
        return transitions.stream().anyMatch(transition ->
            transition.countDelta != 0L || transition.customDataDelta != null);
    }

    @Override
    public boolean sameTransition(ECOReusableStateModel other) {
        if (!(other instanceof ECOStateTransitionBatchModel state)
                || transitions.size() != state.transitions.size()) return false;
        for (int i = 0; i < transitions.size(); i++) {
            Transition left = transitions.get(i);
            Transition right = state.transitions.get(i);
            if ((left.customDataDelta == null) != (right.customDataDelta == null)
                    || left.customDataDelta != null && !left.customDataDelta.sameRulesAs(right.customDataDelta)) {
                return false;
            }
            Map<String, NumericDelta> leftDeltas = left.customDataDelta == null
                ? Map.of() : left.customDataDelta.deltas;
            Map<String, NumericDelta> rightDeltas = right.customDataDelta == null
                ? Map.of() : right.customDataDelta.deltas;
            if (left.countDelta != right.countDelta || !sameRules(leftDeltas, rightDeltas)
                    || !ItemStack.isSameItem(left.initial, right.initial)) return false;
        }
        return true;
    }

    private static boolean sameRules(Map<String, NumericDelta> left, Map<String, NumericDelta> right) {
        if (!left.keySet().equals(right.keySet())) return false;
        for (String key : left.keySet()) {
            NumericDelta a = left.get(key);
            NumericDelta b = right.get(key);
            if (a.type != b.type || a.deltaLong != b.deltaLong
                    || Double.doubleToLongBits(a.deltaDouble) != Double.doubleToLongBits(b.deltaDouble)) {
                return false;
            }
        }
        return true;
    }

    private boolean matchesInitial(AEKey key) {
        return transitions.stream().anyMatch(transition ->
            ECOKeyFactory.fromItemStack(transition.initial.copyWithCount(1)).what().equals(key));
    }

    ItemStack applyTransition(int index, long crafts) {
        return transitions.get(index).apply(crafts);
    }

    private record Transition(
        ItemStack initial,
        ItemStack observedResult,
        long countDelta,
        long maxCrafts,
        NumericCompoundDelta customDataDelta
    ) {
        private Transition {
            initial = initial.copy();
            observedResult = observedResult.copy();
        }

        private ItemStack apply(long crafts) {
            ItemStack result = initial.copyWithCount(1);
            if (customDataDelta != null) {
                result.setTag(customDataDelta.apply(crafts));
            }
            return result;
        }
    }

    /** Preserve unchanged metadata and model only numeric changes in equal-shape compounds. */
    private record NumericCompoundDelta(CompoundTag initial, Map<String, NumericDelta> deltas,
                                        Map<String, NumericCompoundDelta> children) {
        private static Optional<NumericCompoundDelta> analyze(ItemStack initialStack, ItemStack resultStack) {
            ItemStack initialBase = initialStack.copyWithCount(1);
            ItemStack resultBase = resultStack.copyWithCount(1);
            CompoundTag initialData = initialBase.getTag();
            CompoundTag resultData = resultBase.getTag();
            initialBase.setTag(null);
            resultBase.setTag(null);
            // Native comparison also checks Forge capabilities, which live outside the ordinary item tag.
            if (!ItemStack.isSameItemSameTags(initialBase, resultBase)
                    || initialData == null || resultData == null) return Optional.empty();
            for (String key : FIXED_ITEM_TAGS) {
                if (!java.util.Objects.equals(initialData.get(key), resultData.get(key))) return Optional.empty();
            }
            return analyze(initialData, resultData);
        }

        private static Optional<NumericCompoundDelta> analyze(CompoundTag before, CompoundTag after) {
            if (!before.getAllKeys().equals(after.getAllKeys())) return Optional.empty();
            Map<String, NumericDelta> deltas = new LinkedHashMap<>();
            Map<String, NumericCompoundDelta> children = new LinkedHashMap<>();
            for (String key : before.getAllKeys()) {
                Tag left = before.get(key);
                Tag right = after.get(key);
                if (java.util.Objects.equals(left, right)) continue;
                if (left instanceof CompoundTag leftCompound && right instanceof CompoundTag rightCompound) {
                    var child = analyze(leftCompound, rightCompound);
                    if (child.isEmpty()) return Optional.empty();
                    children.put(key, child.get());
                    continue;
                }
                if (!(left instanceof NumericTag leftNumber) || !(right instanceof NumericTag rightNumber)
                        || left.getId() != right.getId()) return Optional.empty();
                try {
                    NumericDelta delta = NumericDelta.of(leftNumber, rightNumber);
                    if (!Double.isFinite(delta.initialDouble()) || !Double.isFinite(delta.deltaDouble())) {
                        return Optional.empty();
                    }
                    deltas.put(key, delta);
                } catch (ArithmeticException overflow) {
                    return Optional.empty();
                }
            }
            return Optional.of(new NumericCompoundDelta(before.copy(), deltas, children));
        }

        private CompoundTag apply(long crafts) {
            CompoundTag result = initial.copy();
            for (Map.Entry<String, NumericDelta> entry : deltas.entrySet()) {
                result.put(entry.getKey(), entry.getValue().apply(crafts));
            }
            for (var entry : children.entrySet()) result.put(entry.getKey(), entry.getValue().apply(crafts));
            return result;
        }

        private boolean sameRulesAs(NumericCompoundDelta other) {
            if (!sameRules(deltas, other.deltas) || !children.keySet().equals(other.children.keySet())) return false;
            for (var entry : children.entrySet()) {
                if (!entry.getValue().sameRulesAs(other.children.get(entry.getKey()))) return false;
            }
            return true;
        }
    }

    static boolean isUnchangedState(CompoundTag before, CompoundTag after) {
        return before.equals(after);
    }

    static Optional<CompoundTag> applyCustomDataTransition(
        CompoundTag before,
        CompoundTag after,
        long crafts
    ) {
        return NumericCompoundDelta.analyze(before, after).map(delta -> delta.apply(crafts));
    }

    private record NumericDelta(byte type, long initialLong, long deltaLong, double initialDouble, double deltaDouble) {
        private static NumericDelta of(NumericTag before, NumericTag after) {
            byte type = before.getId();
            if (type == Tag.TAG_FLOAT || type == Tag.TAG_DOUBLE) {
                return new NumericDelta(type, 0L, 0L, before.getAsDouble(),
                    after.getAsDouble() - before.getAsDouble());
            }
            long initial = before.getAsLong();
            return new NumericDelta(type, initial, Math.subtractExact(after.getAsLong(), initial), 0.0D, 0.0D);
        }

        private NumericTag apply(long crafts) {
            long integral = type == Tag.TAG_FLOAT || type == Tag.TAG_DOUBLE
                ? 0L : Math.addExact(initialLong, Math.multiplyExact(deltaLong, crafts));
            double floating = initialDouble + deltaDouble * crafts;
            return switch (type) {
                case Tag.TAG_BYTE -> ByteTag.valueOf((byte) checkedRange(integral, Byte.MIN_VALUE, Byte.MAX_VALUE));
                case Tag.TAG_SHORT -> ShortTag.valueOf((short) checkedRange(integral, Short.MIN_VALUE, Short.MAX_VALUE));
                case Tag.TAG_INT -> IntTag.valueOf((int) checkedRange(integral, Integer.MIN_VALUE, Integer.MAX_VALUE));
                case Tag.TAG_LONG -> LongTag.valueOf(integral);
                case Tag.TAG_FLOAT -> FloatTag.valueOf((float) checkedFinite(floating));
                case Tag.TAG_DOUBLE -> DoubleTag.valueOf(checkedFinite(floating));
                default -> throw new IllegalStateException("Unsupported numeric tag type " + type);
            };
        }

        private static long checkedRange(long value, long min, long max) {
            if (value < min || value > max) throw new ArithmeticException("Linear NBT transition overflow");
            return value;
        }

        private static double checkedFinite(double value) {
            if (!Double.isFinite(value)) throw new ArithmeticException("Linear NBT transition overflow");
            return value;
        }
    }
}
