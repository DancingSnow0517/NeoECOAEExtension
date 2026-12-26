package cn.dancingsnow.neoecoae.mixins;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.neoforged.fml.loading.LoadingModList;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;
import org.spongepowered.asm.service.MixinService;
import org.spongepowered.asm.util.Bytecode;

public final class ECOMixinLoadConfig implements IMixinConfigPlugin {
    private static final String MIXIN_PACKAGE = "cn.dancingsnow.neoecoae.mixins.";
    private static final String THUNDERBOLT_MIXINS = "compat.thunderbolt.";
    private static final String THUNDERBOLT_BATCH_API = "com/moakiee/thunderbolt/api/crafting/batch/";
    private static final String KEY_REUSE_MIXINS = "ae2.keyreuse.";
    private static final String PLANNING_API = "com/moakiee/thunderbolt/api/crafting/";
    private static final String PLANNING_CAPTURE = "(Lappeng/api/networking/IGrid;L" + PLANNING_API
            + "PlanningRequest;)Ljava/lang/Object;";
    private static final String PLANNING_SESSION = "(L" + PLANNING_API + "PlanningRequest;Ljava/lang/Object;L"
            + PLANNING_API + "PlanningAttemptContext;)L" + PLANNING_API + "PlanningEngineSession;";
    private static final Map<String, List<String>> REQUIRED_MODS = Map.of(
        "compat.advancedae.", List.of("advanced_ae"),
        "compat.ae2omnicells.", List.of("ae2omnicells"),
        "compat.appbot.", List.of("appbot", "botania"),
        "compat.extendedae.", List.of("extendedae"),
        "compat.jei.", List.of("jei"),
        "compat.merequester.", List.of("merequester"),
        "jei.client.", List.of("jei")
    );
    private static final Set<String> VERIFIED_AE2_VERSIONS = Set.of("26.1.13-beta", "26.1.14-beta");
    private static final Set<String> AE2_VERSION_CHECKED = Set.of(
        "ae2.accessor.PrecisePriorityListAccessor",
        "ae2.key.DefaultKeyOwnerMixin",
        "ae2.key.AEItemKeyFactoryMixin",
        "ae2.key.AEFluidKeyFactoryMixin",
        "ae2.storage.KeyCounterSnapshotMixin",
        "ae2.storage.DelegatingStorageListingMixin",
        "ae2.storage.MEInventoryHandlerListingMixin"
    );

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        String mixin = mixinClassName.substring(MIXIN_PACKAGE.length());
        if (mixin.startsWith("compat.fluxnetworks.")
                || mixin.equals("compat.ae2omnicells.OmniWasteCellRecognitionMixin")) {
            return false;
        }
        if (mixin.startsWith("compat.mmcr.")) {
            var mods = LoadingModList.get();
            return mods != null && mods.getMods().stream().anyMatch(mod -> mod.getModId().equals("mmcr")
                && mod.getVersion().toString().equals("0.2.4"));
        }
        if (AE2_VERSION_CHECKED.contains(mixin)) {
            var mods = LoadingModList.get();
            return mods != null && mods.getMods().stream().anyMatch(mod -> mod.getModId().equals("ae2")
                && VERIFIED_AE2_VERSIONS.contains(mod.getVersion().toString()));
        }

        for (var requirement : REQUIRED_MODS.entrySet()) {
            if (mixin.startsWith(requirement.getKey())
                    && !requirement.getValue().stream().allMatch(ECOMixinLoadConfig::isModLoaded)) {
                return false;
            }
        }

        if (mixin.startsWith(THUNDERBOLT_MIXINS)) {
            return switch (mixin.substring(THUNDERBOLT_MIXINS.length())) {
                case "Ae2LtIOPortBlockEntityMixin", "Ae2LtIOPortMenuMixin",
                        "Ae2LtTimeWheelCraftingCpuLogicMixin", "Ae2LtWorkstationWirelessMixin",
                        "BulkLightningListingMixin", "FixedInfiniteListingMixin" ->
                    hasVersion("ae2lt", "2.1.5+26.1.2") && isModLoaded("thunderbolt")
                            && !hasClassResource("com/moakiee/ae2lt/integration/neoeco/NeoEcoIntegration.class")
                            && hasClassResource(targetClassName.replace('.', '/') + ".class");
                case "IndexedCellListingMixin" ->
                    hasVersion("thunderbolt", "2.0.3+26.1.2", "2.0.5-beta+26.1.2")
                            && hasClassResource(targetClassName.replace('.', '/') + ".class");
                case "ThunderboltPlanningEngineMixin", "ThunderboltPlanningCaptureMixin",
                        "ThunderboltDefaultCaptureMixin" -> isModLoaded("thunderbolt")
                        && hasClassResource(PLANNING_API + "PlanningRequest.class")
                        && supportsPlanningEngine(targetClassName, mixin);
                case "ECOProcessingPatternFuzzyMixin" -> isModLoaded("thunderbolt")
                    && hasClassResource("com/moakiee/thunderbolt/core/crafting/pattern/FuzzyPatternInputs.class");
                case "ECOThunderboltWorkstationProviderMixin" ->
                    hasClassResource(THUNDERBOLT_BATCH_API + "IBatchCraftingProvider.class")
                        && hasClassResource(THUNDERBOLT_BATCH_API + "BatchJobView.class");
                default -> false;
            };
        }
        if (mixin.startsWith(KEY_REUSE_MIXINS)) {
            return mixin.equals(KEY_REUSE_MIXINS + "MatterKeyReuseMixin") && supportsSharedMatterKey(targetClassName);
        }
        return true;
    }

    private static boolean supportsPlanningEngine(String targetClassName, String mixin) {
        try {
            var node = MixinService.getService().getBytecodeProvider().getClassNode(targetClassName);
            // V2 inherits both methods from the shared V2/V3 engine starting with 2.1.0-alpha.2.
            if (Bytecode.findMethod(node, "createSession", PLANNING_SESSION) == null) {
                return false;
            }

            var capture = Bytecode.findMethod(node, "capture", PLANNING_CAPTURE);
            boolean usesDefault = capture == null && node.interfaces.contains(PLANNING_API + "CraftingPlanningEngine");
            return switch (mixin) {
                case THUNDERBOLT_MIXINS + "ThunderboltDefaultCaptureMixin" -> usesDefault;
                case THUNDERBOLT_MIXINS + "ThunderboltPlanningCaptureMixin" -> capture != null;
                default -> usesDefault || capture != null;
            };
        } catch (ClassNotFoundException absent) {
            return false;
        } catch (IOException | LinkageError failure) {
            LoggerFactory.getLogger("neoecoae/thunderbolt").warn("Cannot inspect {}", targetClassName, failure);
            return false;
        }
    }

    private static boolean isModLoaded(String modId) {
        var mods = LoadingModList.get();
        return mods != null && mods.getMods().stream().anyMatch(mod -> mod.getModId().equals(modId));
    }

    private static boolean hasVersion(String modId, String... versions) {
        var mods = LoadingModList.get();
        if (mods == null) {
            return false;
        }
        var supported = List.of(versions);
        return mods.getMods().stream().anyMatch(mod -> mod.getModId().equals(modId)
                && supported.contains(mod.getVersion().toString()));
    }

    private static boolean hasClassResource(String resource) {
        return ECOMixinLoadConfig.class.getClassLoader().getResource(resource) != null;
    }

    private static boolean supportsSharedMatterKey(String targetClassName) {
        String stackType = "Lcom/buuz135/replication/api/matter_fluid/MatterStack;";
        try {
            var node = MixinService.getService().getBytecodeProvider().getClassNode(targetClassName);
            boolean field = node.fields.stream().anyMatch(value -> value.name.equals("stack")
                && value.desc.equals(stackType) && (value.access & Opcodes.ACC_STATIC) == 0);
            boolean getter = node.methods.stream().anyMatch(method -> method.name.equals("getStack")
                && method.desc.equals("()" + stackType) && (method.access & Opcodes.ACC_STATIC) == 0);
            return field && getter;
        } catch (ClassNotFoundException absent) {
            return false;
        } catch (Exception | LinkageError failure) {
            LoggerFactory.getLogger("neoecoae/keyreuse").warn(
                "Cannot protect ECO key view for {}; retaining uncached addon keys", targetClassName, failure);
            return false;
        }
    }

    @Override public void onLoad(String mixinPackage) {}
    @Override public String getRefMapperConfig() { return null; }
    @Override public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {}
    @Override public List<String> getMixins() { return null; }
    @Override public void preApply(String target, ClassNode node, String mixin, IMixinInfo info) {}
    @Override public void postApply(String target, ClassNode node, String mixin, IMixinInfo info) {}
}
