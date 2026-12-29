package cn.dancingsnow.neoecoae.api.integration;

import cn.dancingsnow.neoecoae.NeoECOAE;
import java.lang.annotation.ElementType;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLLoader;
import net.neoforged.fml.loading.LoadingModList;
import net.neoforged.fml.loading.moddiscovery.ModFileInfo;
import net.neoforged.neoforgespi.language.ModFileScanData;
import org.jspecify.annotations.Nullable;

/**
 * Discovers and activates {@link EcoIntegration}-annotated {@link IEcoIntegration} classes via
 * NeoForge {@link ModFileScanData} without prematurely loading optional mod classes.
 */
public final class EcoIntegrationManager {
    public static final EcoIntegrationManager INSTANCE = new EcoIntegrationManager();

    private static final String ANNOTATION_DESCRIPTOR =
        "L" + EcoIntegration.class.getName().replace('.', '/') + ";";

    private static final Comparator<Descriptor> DESCRIPTOR_ORDER = Comparator
        .comparingInt(Descriptor::priority).reversed()
        .thenComparing(Descriptor::className);

    public record Descriptor(
        String primaryModId,
        List<String> requiredMods,
        int priority,
        String className
    ) {
        public Descriptor {
            Objects.requireNonNull(primaryModId, "primaryModId");
            requiredMods = List.copyOf(requiredMods);
            Objects.requireNonNull(className, "className");
        }

        public boolean matches(Predicate<String> modLoadedCheck) {
            if (!modLoadedCheck.test(primaryModId)) {
                return false;
            }
            for (String extra : requiredMods) {
                if (!modLoadedCheck.test(extra)) {
                    return false;
                }
            }
            return true;
        }
    }

    private final List<Descriptor> discovered = new ArrayList<>();
    private final Map<String, IEcoIntegration> instances = new LinkedHashMap<>();
    private final Set<String> commonLoaded = new LinkedHashSet<>();
    private final Set<String> clientLoaded = new LinkedHashSet<>();
    private boolean scanned = false;

    private EcoIntegrationManager() {
    }

    /**
     * Checks whether {@code modId} is present using {@link ModList} when initialized, falling back
     * safely to {@link LoadingModList} during early mod loading.
     */
    public static boolean isModLoaded(String modId) {
        ModList modList = ModList.get();
        if (modList != null) {
            return modList.isLoaded(modId);
        }
        LoadingModList loading = FMLLoader.getCurrent().getLoadingModList();
        return loading != null && loading.getModFileById(modId) != null;
    }

    /** Scans all loaded mod files once for {@link EcoIntegration} class annotations. */
    public synchronized void discover() {
        if (scanned) {
            return;
        }
        scanned = true;
        discovered.clear();

        LoadingModList loading = FMLLoader.getCurrent().getLoadingModList();
        if (loading == null) {
            return;
        }
        for (ModFileInfo modFile : loading.getModFiles()) {
            ModFileScanData scanData = modFile.getFile().getScanResult();
            if (scanData == null) {
                continue;
            }
            for (ModFileScanData.AnnotationData annotation : scanData.getAnnotations()) {
                if (annotation.targetType() != ElementType.TYPE
                    || !ANNOTATION_DESCRIPTOR.equals(annotation.annotationType().getDescriptor())) {
                    continue;
                }
                Descriptor descriptor = parseDescriptor(annotation);
                if (descriptor != null) {
                    discovered.add(descriptor);
                }
            }
        }
        discovered.sort(DESCRIPTOR_ORDER);
    }

    /** Activates common hooks for every discovered integration whose required mods are loaded. */
    public synchronized void loadCommon(IEventBus modBus, ModContainer modContainer) {
        discover();
        for (Descriptor descriptor : discovered) {
            if (!descriptor.matches(EcoIntegrationManager::isModLoaded)) {
                continue;
            }
            if (!commonLoaded.add(descriptor.className())) {
                continue;
            }
            IEcoIntegration integration = instantiate(descriptor);
            if (integration == null) {
                continue;
            }
            NeoECOAE.LOGGER.info(
                "Loading NeoECOAE integration {} for mod '{}'",
                descriptor.className(),
                descriptor.primaryModId()
            );
            integration.registerCommon(
                new EcoIntegrationContext(descriptor.primaryModId(), modBus, modContainer)
            );
        }
    }

    /** Activates client hooks (physical CLIENT only) for every eligible discovered integration. */
    public synchronized void loadClient(IEventBus modBus, ModContainer modContainer) {
        discover();
        for (Descriptor descriptor : discovered) {
            if (!descriptor.matches(EcoIntegrationManager::isModLoaded)) {
                continue;
            }
            if (!clientLoaded.add(descriptor.className())) {
                continue;
            }
            IEcoIntegration integration = instantiate(descriptor);
            if (integration == null) {
                continue;
            }
            NeoECOAE.LOGGER.info(
                "Loading NeoECOAE client integration {} for mod '{}'",
                descriptor.className(),
                descriptor.primaryModId()
            );
            integration.registerClient(
                new EcoIntegrationContext(descriptor.primaryModId(), modBus, modContainer)
            );
        }
    }

    public synchronized List<Descriptor> discoveredDescriptors() {
        return List.copyOf(discovered);
    }

    public synchronized Set<String> activeCommonIntegrations() {
        return Collections.unmodifiableSet(new LinkedHashSet<>(commonLoaded));
    }

    public synchronized Set<String> activeClientIntegrations() {
        return Collections.unmodifiableSet(new LinkedHashSet<>(clientLoaded));
    }

    static List<Descriptor> selectEligible(List<Descriptor> all, Predicate<String> modLoadedCheck) {
        List<Descriptor> result = new ArrayList<>();
        for (Descriptor d : all) {
            if (d.matches(modLoadedCheck)) {
                result.add(d);
            }
        }
        result.sort(DESCRIPTOR_ORDER);
        return List.copyOf(result);
    }

    private static @Nullable Descriptor parseDescriptor(ModFileScanData.AnnotationData annotation) {
        Map<String, Object> data = annotation.annotationData();
        Object rawValue = data.get("value");
        if (!(rawValue instanceof String primaryModId) || primaryModId.isBlank()) {
            NeoECOAE.LOGGER.warn("Skipping @EcoIntegration on {} with blank modId", annotation.memberName());
            return null;
        }
        List<String> extraMods = new ArrayList<>();
        Object rawRequired = data.get("requiredMods");
        if (rawRequired instanceof List<?> list) {
            for (Object item : list) {
                if (item instanceof String s && !s.isBlank()) {
                    extraMods.add(s);
                }
            }
        }
        int priority = data.get("priority") instanceof Number n ? n.intValue() : 0;
        return new Descriptor(primaryModId, extraMods, priority, annotation.memberName());
    }

    private @Nullable IEcoIntegration instantiate(Descriptor descriptor) {
        IEcoIntegration existing = instances.get(descriptor.className());
        if (existing != null) {
            return existing;
        }
        try {
            Class<?> raw = Class.forName(descriptor.className());
            if (!IEcoIntegration.class.isAssignableFrom(raw)) {
                NeoECOAE.LOGGER.error(
                    "@EcoIntegration class {} does not implement IEcoIntegration; skipping",
                    descriptor.className()
                );
                return null;
            }
            IEcoIntegration created = (IEcoIntegration) raw.getDeclaredConstructor().newInstance();
            instances.put(descriptor.className(), created);
            return created;
        } catch (ReflectiveOperationException | LinkageError e) {
            NeoECOAE.LOGGER.error(
                "Failed to instantiate @EcoIntegration {} for mod '{}'",
                descriptor.className(),
                descriptor.primaryModId(),
                e
            );
            return null;
        }
    }
}
