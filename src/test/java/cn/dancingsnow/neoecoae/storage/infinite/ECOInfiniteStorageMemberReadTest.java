package cn.dancingsnow.neoecoae.storage.infinite;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;


import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.component.CustomData;
import org.junit.jupiter.api.Test;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

class ECOInfiniteStorageMemberReadTest {
    @Test void detectsMalformedLegacyEvidenceWithoutCopyingOrClaimingTheDisk() {
        cn.dancingsnow.neoecoae.util.InventoryTestBootstrap.initialize();
        var stack = new ItemStack(Items.STONE);
        var tag = new CompoundTag();
        tag.putString("neoecoae_infinite_domain", "broken");
        tag.putIntArray("unrelated", new int[10000]);
        var data = spy(CustomData.of(tag));
        stack.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA, data);
        assertTrue(ECOInfiniteStorageMember.hasTransactionEvidence(stack));
        verify(data, never()).copyTag();
        stack.remove(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
        assertFalse(ECOInfiniteStorageMember.hasTransactionEvidence(stack));
    }
}
