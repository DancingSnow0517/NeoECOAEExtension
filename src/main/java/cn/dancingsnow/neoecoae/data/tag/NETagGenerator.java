package cn.dancingsnow.neoecoae.data.tag;

import cn.dancingsnow.neoecoae.all.NEFluids;
import com.tterrag.registrate.providers.RegistrateTagsProvider;
import net.minecraft.world.level.material.Fluid;
import appeng.core.definitions.AEItems;
import cn.dancingsnow.neoecoae.all.NETags;
import com.tterrag.registrate.providers.RegistrateItemTagsProvider;
import net.minecraft.world.item.Items;

public class NETagGenerator {

    public static void fluidTag(RegistrateTagsProvider.IntrinsicImpl<Fluid> provider) {
        provider.addTag(NETags.Fluids.WORKSTATION_RECOVERY_COOLANTS).add(NEFluids.CRYOTHEUM_SOLUTION.getSource());
    }

    public static void itemTag(RegistrateItemTagsProvider provider) {
        provider.addTag(NETags.Items.SKY_STONE_DUST)
            .add(AEItems.SKY_DUST.asItem());

        provider.addTag(NETags.Items.CRYSTAL_INGOT_BASE)
            .add(Items.DIAMOND)
            .add(Items.EMERALD);

        provider.addTag(NETags.Items.SUPERCONDUCTIVE_INGOT_BASE)
            .add(Items.DIAMOND)
            .add(Items.EMERALD);
    }
}
