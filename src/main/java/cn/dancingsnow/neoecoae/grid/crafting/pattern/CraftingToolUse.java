package cn.dancingsnow.neoecoae.grid.crafting.pattern;

import appeng.api.crafting.IPatternDetails;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import cn.dancingsnow.neoecoae.grid.crafting.planner.control.ECOCancellation;
import cn.dancingsnow.neoecoae.integration.ae2.keyreuse.ECOKeyFactory;
import net.minecraft.world.item.ItemStack;

/** A returning tool is working stock. Only Damage may vary within a wear sequence. */
public final class CraftingToolUse {
    private CraftingToolUse() {}

    public static boolean returnsTool(IPatternDetails.IInput slot, AEKey key) {
        try {
            return returnsTool(slot, key, slot.getRemainingKey(key));
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    public static boolean returnsTool(IPatternDetails.IInput slot, AEKey key, AEKey returned) {
        return key instanceof AEItemKey item && (key.equals(returned) || wear(key, returned) > 0
                || returned == null && terminalWear(slot, item) > 0);
    }

    /** Witness for an encoded tool whose concrete last-use remainder is empty. */
    public static int terminalWear(IPatternDetails.IInput slot, AEItemKey sample) {
        if (slot == null || !sample.toStack(1).isDamaged()) return 0;
        try {
            if (slot.getRemainingKey(sample) != null) return 0;
            var fresh = atDamage(sample, 0);
            return acceptsWear(slot, sample, fresh) ? wear(fresh, slot.getRemainingKey(fresh)) : 0;
        } catch (RuntimeException unavailable) {
            return 0;
        }
    }

    /** Physical make-up tools may be crafted in their undamaged state even if the encoded sample was worn. */
    public static AEItemKey acquisitionKey(IPatternDetails.IInput slot, AEItemKey encoded) {
        if (!encoded.toStack(1).isDamaged()) return encoded;
        var fresh = atDamage(encoded, 0);
        return acceptsWear(slot, encoded, fresh) && wear(fresh, slot.getRemainingKey(fresh)) > 0 ? fresh : encoded;
    }

    public static int wear(AEKey key, AEKey returned) {
        if (!(key instanceof AEItemKey before) || !(returned instanceof AEItemKey after)) return 0;
        var a = before.toStack(1);
        var b = after.toStack(1);
        int delta = b.getDamageValue() - a.getDamageValue();
        return delta > 0 && sameWearFamily(a, b)
                ? delta
                : 0;
    }

    public static boolean sameWearFamily(ItemStack left, ItemStack right) {
        if (left == null
                || right == null
                || left.isEmpty()
                || right.isEmpty()
                || !ItemStack.isSameItem(left, right)) return false;
        ItemStack normalizedLeft = left.copyWithCount(1);
        ItemStack normalizedRight = right.copyWithCount(1);
        if (!normalizedLeft.isDamageableItem() || !normalizedRight.isDamageableItem()) return false;
        if (normalizedLeft.getMaxDamage() != normalizedRight.getMaxDamage()) return false;
        normalizedLeft.setDamageValue(0);
        normalizedRight.setDamageValue(0);
        return ItemStack.isSameItemSameTags(normalizedLeft, normalizedRight);
    }

    public static boolean matchesMember(AEKey sample, AEKey actual) {
        return sample != null && (sample.equals(actual) || sample instanceof AEItemKey a && actual instanceof AEItemKey b
                && sameWearFamily(a.toStack(1), b.toStack(1)));
    }

    public static boolean member(GenericStack[] choices, AEKey actual) {
        for (var choice : choices) if (choice != null && matchesMember(choice.what(), actual)) return true;
        return false;
    }

    public static AEKey family(AEKey key) {
        return key instanceof AEItemKey item && item.toStack(1).isDamageableItem() ? atDamage(item, 0) : key;
    }

    public static AEItemKey atDamage(AEItemKey template, int damage) {
        var stack = template.toStack(1);
        stack.setDamageValue(damage);
        return ECOKeyFactory.item(stack);
    }

    public static boolean acceptsWear(
            IPatternDetails.IInput slot, AEItemKey encoded, AEItemKey actual) {
        if (encoded.equals(actual) && actual.equals(slot.getPossibleInputs()[0].what())) return true;
        try {
            return slot.isValid(actual, null);
        } catch (RuntimeException requiresWorld) {
            return false;
        }
    }

    /** A single physical tool, advanced by the recipe itself, not by a guessed break-at-max convention. */
    public record Span(long uses, AEItemKey remainder) {}

    public static Span trace(
            IPatternDetails.IInput slot,
            AEItemKey sample,
            AEItemKey start,
            long limit,
            ECOCancellation cancellation)
            throws InterruptedException {
        long uses = 0;
        AEItemKey current = start;
        while (uses < limit && current != null && acceptsWear(slot, sample, current)) {
            if ((uses & 31L) == 0) cancellation.checkpoint();
            AEKey next = slot.getRemainingKey(current);
            uses++;
            if (!(next instanceof AEItemKey item)
                    || !sameWearFamily(
                            start.toStack(1), item.toStack(1))) {
                current = null; // Broken, or a byproduct rather than a continued tool.
            } else {
                int progress = wear(current, item);
                current = item;
                if (progress <= 0) break; // No proof of further monotonic wear.
            }
        }
        return new Span(uses, current);
    }
}
