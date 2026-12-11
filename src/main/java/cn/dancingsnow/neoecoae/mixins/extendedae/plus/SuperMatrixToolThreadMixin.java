package cn.dancingsnow.neoecoae.mixins.extendedae.plus;

import appeng.api.stacks.GenericStack;
import cn.dancingsnow.neoecoae.integration.extendedaeplus.EAEPSuperMatrixWork;
import java.util.List;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;

@Pseudo
@Mixin(
        targets =
                "com.extendedae_plus.content.matrix.supermatrix.SuperAssemblerMatrixCluster$VirtualThreadTask",
        remap = false)
public class SuperMatrixToolThreadMixin implements EAEPSuperMatrixWork.ToolThread {
    @Unique private List<GenericStack> neoecoae$completion;

    @Override
    public List<GenericStack> neoecoae$completion() {
        return neoecoae$completion;
    }

    @Override
    public void neoecoae$setCompletion(List<GenericStack> completion) {
        neoecoae$completion = List.copyOf(completion);
    }
}
