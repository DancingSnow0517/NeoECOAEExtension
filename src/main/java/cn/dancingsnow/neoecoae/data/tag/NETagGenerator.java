package cn.dancingsnow.neoecoae.data.tag;

import cn.dancingsnow.neoecoae.all.NEFluids;
import cn.dancingsnow.neoecoae.all.NETags;
import com.tterrag.registrate.providers.RegistrateItemTagsProvider;
import com.tterrag.registrate.providers.RegistrateTagsProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluid;

public class NETagGenerator {

    public static void fluidTag(RegistrateTagsProvider.IntrinsicImpl<Fluid> provider) {
        provider.addTag(NETags.Fluids.WORKSTATION_RECOVERY_COOLANTS).add(NEFluids.CRYOTHEUM_SOLUTION.getSource());
    }

    public static void itemTag(RegistrateItemTagsProvider provider) {
        provider.addTag(NETags.Items.ENERGIZED_CRYSTAL)
            .addOptional(ResourceLocation.parse("ae2cs:purified_energized_certus_quartz_crystal"));

        provider.addTag(NETags.Items.ENERGIZED_FLUIX_CRYSTAL)
            .addOptional(ResourceLocation.parse("ae2cs:purified_energized_fluix_crystal"));

        provider.addTag(NETags.Items.CRYSTAL_INGOT_BASE)
            .add(Items.DIAMOND)
            .add(Items.EMERALD);

        provider.addTag(NETags.Items.SUPERCONDUCTIVE_INGOT_BASE)
            .add(Items.DIAMOND)
            .add(Items.EMERALD);
    }
}
