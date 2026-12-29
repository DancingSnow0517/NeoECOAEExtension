package cn.dancingsnow.neoecoae.mixins;

import cn.dancingsnow.neoecoae.config.NELogConfig;

import cn.dancingsnow.neoecoae.platform.mixin.CraftingPlanningInjectionInfo;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraftforge.fml.loading.LoadingModList;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;
import org.spongepowered.asm.mixin.injection.struct.InjectionInfo;
import org.spongepowered.asm.service.MixinService;

public final class ECOMixinLoadConfig implements IMixinConfigPlugin {
    private static final String MIXIN_PACKAGE = "cn.dancingsnow.neoecoae.mixins";
    private static final Map<String, String> ADDON_ANCHORS = Map.of(
        "advanced_ae.", "net/pedroksl/advanced_ae/common/logic/AdvCraftingCPULogic.class",
        "ae2omnicells.", "com/wintercogs/ae2omnicells/common/me/IAEUniversalCell.class",
        "ae2ct.", "com/neuvillette/ae2ct/gui/CraftingTreeScreen.class",
        "appmek.", "me/ramidzkh/mekae2/ae2/stack/MekanismExternalStorageStrategy.class",
        "extendedae.", "com/glodblock/github/extendedae/common/tileentities/TileExIOPort.class",
        "gregtech.", "com/gregtechceu/gtceu/integration/ae2/machine/MEPatternBufferPartMachine.class"
    );
    private static final Set<String> AE2_VERSION_CHECKED = Set.of(
        "ae2.accessor.PrecisePriorityListAccessor",
        "ae2.storage.DelegatingStorageListingMixin",
        "ae2.storage.MEInventoryHandlerListingMixin",
        "ae2.storage.TerminalSnapshotCounterMixin"
    );

    @Override
    public void onLoad(String mixinPackage) {
        if (MIXIN_PACKAGE.equals(mixinPackage)) {
            InjectionInfo.register(CraftingPlanningInjectionInfo.class);
        }
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        String mixin = mixinClassName.substring(MIXIN_PACKAGE.length() + 1);
        if (AE2_VERSION_CHECKED.contains(mixin) || mixin.startsWith("ae2.key.")) {
            var mods = LoadingModList.get();
            return mods != null && mods.getMods().stream().anyMatch(mod -> mod.getModId().equals("ae2")
                && mod.getVersion().toString().equals("15.4.11"));
        }
        if (mixin.startsWith("extendedae.plus.")) {
            // These releases use the same private queue layout and do not persist it themselves.
            var mods = LoadingModList.get();
            return mods != null && mods.getMods().stream().anyMatch(mod -> mod.getModId().equals("extendedae_plus")
                && Set.of("1.6.3", "1.6.4").contains(mod.getVersion().toString())) && hasTarget(targetClassName);
        }
        if (mixin.startsWith("jei.client.") || mixin.startsWith("merequester.")
                || mixin.startsWith("ae2wtlib.")) {
            return hasTarget(targetClassName);
        }
        return switch (mixin) {
            case "pattern.PatternStorageHostMixin" -> hasMappedBlockMethods(targetClassName, false);
            case "storage.ConfigurableCellDriveMixin" -> hasMappedBlockMethods(targetClassName, true);
            case "ae2.keyreuse.MekanismKeyReuseMixin" -> supportsMekanismKey(targetClassName);
            case "ae2.storage.StorageServiceMixin" ->
                !hasClassResource("org/gtlcore/gtlcore/integration/ae2/InventorySnapshotVersion.class");
            case "ae2.storage.NetworkStoragePerformanceMixin" -> Boolean.getBoolean("neoecoae.storagePerformance");
            case "gregtech.GTMultiblockPartAccessor" ->
                hasGTMember(targetClassName, "controllerPositions", "Ljava/util/Set;");
            case "gregtech.GTRecipeLogicAccessor" ->
                hasGTMember(targetClassName, "waitingReason", "Lnet/minecraft/network/chat/Component;");
            case "gregtech.GTRecipeRunsMixin" -> hasGTMember(targetClassName, "getTotalRuns", "()I");
            case "gregtech.GTPatternBufferAccessor" -> hasGTMember(targetClassName, "proxies", "Ljava/util/Set;");
            case "gregtech.GTLegacyPatternBufferMixin" ->
                hasGTMember(targetClassName, "proxies", "Ljava/util/HashSet;");
            case "gregtech.GTLFastInfinityCellTransferMixin" -> hasTarget(targetClassName);
            case "gregtech.GTLInfinityCellInventoryMixin" ->
                hasClassResource("org/gtlcore/gtlcore/integration/ae2/storage/PreciseStorageAmount.class")
                    && hasTarget(targetClassName);
            case "appmek.MekanismExternalStorageStrategyMixin" ->
                hasClassResource("mekanism/api/chemical/IChemicalHandler.class") && hasAddonAnchor(mixin);
            case "ae2omnicells.OmniWasteCellRecognitionMixin" ->
                hasClassResource("me/ramidzkh/mekae2/ae2/MekanismKey.class") && hasAddonAnchor(mixin);
            default -> hasAddonAnchor(mixin);
        };
    }

    private static boolean hasMappedBlockMethods(String targetClassName, boolean requireRemovalCheck) {
        try {
            var node = MixinService.getService().getBytecodeProvider().getClassNode(targetClassName);
            return hasMappedMethod(node, "m_58899_", "getBlockPos", "()Lnet/minecraft/core/BlockPos;")
                    && (!requireRemovalCheck || hasMappedMethod(node, "m_58901_", "isRemoved", "()Z"));
        } catch (ClassNotFoundException | IOException failure) {
            LoggerFactory.getLogger("neoecoae").warn("Cannot inspect mapped methods on {}", targetClassName, failure);
            return false;
        }
    }

    private static boolean hasMappedMethod(ClassNode node, String mappedName, String sourceName, String descriptor) {
        int required = Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT;
        boolean mapped = node.methods.stream().anyMatch(method -> method.name.equals(mappedName)
                && method.desc.equals(descriptor) && (method.access & required) == required);
        return mapped && node.methods.stream().noneMatch(method -> method.name.equals(sourceName)
                && method.desc.equals(descriptor));
    }

    private static boolean hasAddonAnchor(String mixin) {
        for (var requirement : ADDON_ANCHORS.entrySet()) {
            if (mixin.startsWith(requirement.getKey())) {
                return hasClassResource(requirement.getValue());
            }
        }
        return true;
    }

    private static boolean hasTarget(String targetClassName) {
        return hasClassResource(targetClassName.replace('.', '/') + ".class");
    }

    private static boolean hasClassResource(String resource) {
        return ECOMixinLoadConfig.class.getClassLoader().getResource(resource) != null;
    }

    // GTM 1.4.x and 7.x use different field descriptors and only newer recipes expose getTotalRuns().
    private static boolean hasGTMember(String targetClassName, String name, String descriptor) {
        if (!hasTarget(targetClassName)) {
            return false;
        }
        try {
            var node = MixinService.getService().getBytecodeProvider().getClassNode(targetClassName);
            if (descriptor.startsWith("(")) {
                return node.methods.stream().anyMatch(method -> method.name.equals(name)
                        && method.desc.equals(descriptor)
                        && (method.access & (Opcodes.ACC_STATIC | Opcodes.ACC_PUBLIC)) == Opcodes.ACC_PUBLIC);
            }
            return node.fields.stream().anyMatch(field -> field.name.equals(name)
                    && field.desc.equals(descriptor) && (field.access & Opcodes.ACC_STATIC) == 0);
        } catch (Exception | LinkageError failure) {
            LoggerFactory.getLogger("neoecoae").warn("Cannot inspect GTM member {}.{}", targetClassName, name, failure);
            return false;
        }
    }

    private static boolean supportsMekanismKey(String targetClassName) {
        String stackType = "Lmekanism/api/chemical/ChemicalStack;";
        try {
            var node = MixinService.getService().getBytecodeProvider().getClassNode(targetClassName);
            boolean field = node.fields.stream().anyMatch(value -> value.name.equals("stack")
                && value.desc.equals(stackType) && (value.access & Opcodes.ACC_STATIC) == 0);
            boolean getter = node.methods.stream().anyMatch(method -> method.name.equals("getStack")
                && method.desc.equals("()" + stackType) && (method.access & Opcodes.ACC_STATIC) == 0);
            boolean hashCode = node.methods.stream().anyMatch(method ->
                method.name.equals("hashCode") && method.desc.equals("()I"));
            return field && getter && hashCode;
        } catch (ClassNotFoundException absent) {
            return false;
        } catch (Exception | LinkageError failure) {
            if (NELogConfig.AUXILIARY_DEBUG) LoggerFactory.getLogger("neoecoae/keyreuse").debug(
                "Cannot protect ECO key view for {}; retaining uncached addon keys", targetClassName, failure);
            return false;
        }
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
    }

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }
}
