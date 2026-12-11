package cn.dancingsnow.neoecoae.integration.clothconfig;

import com.electronwill.nightconfig.core.UnmodifiableConfig;
import me.shedaniel.clothconfig2.api.AbstractConfigListEntry;
import me.shedaniel.clothconfig2.api.ConfigBuilder;
import me.shedaniel.clothconfig2.api.ConfigCategory;
import me.shedaniel.clothconfig2.api.ConfigEntryBuilder;
import me.shedaniel.clothconfig2.impl.builders.AbstractFieldBuilder;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.config.ModConfigs;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.TranslatableEnum;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Builds the Cloth screen by walking every registered {@link ModConfigSpec} of the mod, so a new config value
 * appears here without touching this class. Editing follows NeoForge's own config screen: unloaded configs, and
 * server configs of a remote or LAN-published world, are shown read-only with the reason.
 */
final class ClothConfigScreen {
    private static final String LANG = "neoecoae.configuration.cloth.";

    private final ConfigEntryBuilder entries;
    /** Specs with at least one changed value; saved once each when the screen is saved. */
    private final Set<ModConfigSpec> dirty = new LinkedHashSet<>();

    private ClothConfigScreen(ConfigEntryBuilder entries) {
        this.entries = entries;
    }

    static Screen create(ModContainer container, Screen parent) {
        ConfigBuilder builder = ConfigBuilder.create()
            .setParentScreen(parent)
            .setTitle(Component.translatable(LANG + "title", container.getModInfo().getDisplayName()));
        ClothConfigScreen screen = new ClothConfigScreen(builder.entryBuilder());
        for (ModConfig.Type type : ModConfig.Type.values()) {
            for (ModConfig config : ModConfigs.getModConfigs(container.getModId())) {
                if (config.getType() == type && config.getSpec() instanceof ModConfigSpec spec) {
                    screen.addCategory(builder, config, spec);
                }
            }
        }
        // Each save fires ModConfigEvent.Reloading, which is how NeoECO's config classes refresh their caches.
        builder.setSavingRunnable(() -> {
            screen.dirty.forEach(ModConfigSpec::save);
            screen.dirty.clear();
        });
        return builder.build();
    }

    private void addCategory(ConfigBuilder builder, ModConfig config, ModConfigSpec spec) {
        ConfigCategory category = builder.getOrCreateCategory(categoryName(config));
        category.addEntry(entries.startTextDescription(
            Component.translatable(LANG + "file", config.getFileName()).withStyle(ChatFormatting.GRAY)).build());
        Component locked = lockReason(config, spec);
        if (locked != null) {
            category.addEntry(entries.startTextDescription(locked.copy().withStyle(ChatFormatting.RED)).build());
            return;
        }
        section(spec, spec.getValues(), spec.getSpec(), List.of()).forEach(category::addEntry);
    }

    private static Component categoryName(ModConfig config) {
        // neoeco/key-reuse.toml -> neoecoae.configuration.cloth.file.key_reuse
        String file = config.getFileName();
        String base = file.substring(file.lastIndexOf('/') + 1).replaceFirst("\\.toml$", "").replace('-', '_');
        String key = LANG + "file." + base;
        return Language.getInstance().has(key) ? Component.translatable(key) : Component.literal(file);
    }

    /** Mirrors the editability rules of NeoForge's {@code ConfigurationScreen}. */
    private static @Nullable Component lockReason(ModConfig config, ModConfigSpec spec) {
        if (!spec.isLoaded()) {
            return Component.translatable(LANG + (config.getType() == ModConfig.Type.SERVER
                ? "locked.server_not_loaded" : "locked.not_loaded"));
        }
        if (config.getType() != ModConfig.Type.SERVER) return null;
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.getCurrentServer() != null && !minecraft.isSingleplayer()) {
            return Component.translatable(LANG + "locked.remote");
        }
        if (minecraft.hasSingleplayerServer() && minecraft.getSingleplayerServer().isPublished()) {
            return Component.translatable(LANG + "locked.lan");
        }
        return null;
    }

    @SuppressWarnings("rawtypes")
    private List<AbstractConfigListEntry> section(
        ModConfigSpec spec, UnmodifiableConfig values, UnmodifiableConfig specs, List<String> path) {
        List<AbstractConfigListEntry> result = new ArrayList<>();
        for (Map.Entry<String, Object> entry : values.valueMap().entrySet()) {
            String key = entry.getKey();
            List<String> childPath = append(path, key);
            Object raw = entry.getValue();
            if (raw instanceof ModConfigSpec.ConfigValue<?> value
                && specs.valueMap().get(key) instanceof ModConfigSpec.ValueSpec valueSpec) {
                result.add(value(spec, value, valueSpec, key));
            } else if (raw instanceof UnmodifiableConfig child
                && specs.valueMap().get(key) instanceof UnmodifiableConfig childSpecs) {
                var sub = entries.startSubCategory(
                    label(spec.getLevelTranslationKey(childPath), key),
                    section(spec, child, childSpecs, childPath));
                Component[] tooltip = tooltip(spec.getLevelTranslationKey(childPath), spec.getLevelComment(childPath), null);
                if (tooltip.length > 0) sub.setTooltip(tooltip);
                result.add(sub.build());
            }
        }
        return result;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private AbstractConfigListEntry value(
        ModConfigSpec spec, ModConfigSpec.ConfigValue<?> value, ModConfigSpec.ValueSpec valueSpec, String key) {
        String langKey = valueSpec.getTranslationKey();
        Component name = label(langKey, key);
        Component[] tooltip = tooltip(langKey, valueSpec.getComment(), valueSpec.restartType());
        ModConfigSpec.ConfigValue raw = value;
        Consumer save = next -> {
            if (!Objects.equals(raw.getRaw(), next)) {
                raw.set(next);
                dirty.add(spec);
            }
        };
        Object current = value.getRaw();
        Object fallback = valueSpec.getDefault();
        ModConfigSpec.Range range = valueSpec.getRange();
        AbstractFieldBuilder field;
        if (current instanceof Boolean b) {
            field = entries.startBooleanToggle(name, b).setDefaultValue((Boolean) fallback).setSaveConsumer(save);
        } else if (current instanceof Integer i) {
            var f = entries.startIntField(name, i).setDefaultValue((Integer) fallback).setSaveConsumer(save);
            if (range != null) f.setMin((Integer) range.getMin()).setMax((Integer) range.getMax());
            field = f;
        } else if (current instanceof Long l) {
            var f = entries.startLongField(name, l).setDefaultValue((Long) fallback).setSaveConsumer(save);
            if (range != null) f.setMin((Long) range.getMin()).setMax((Long) range.getMax());
            field = f;
        } else if (current instanceof Double d) {
            var f = entries.startDoubleField(name, d).setDefaultValue((Double) fallback).setSaveConsumer(save);
            if (range != null) f.setMin((Double) range.getMin()).setMax((Double) range.getMax());
            field = f;
        } else if (current instanceof Enum<?> e) {
            field = entries.startEnumSelector(name, (Class) e.getDeclaringClass(), e)
                .setDefaultValue((Enum) fallback)
                .setEnumNameProvider(v -> enumName((Enum<?>) v))
                .setSaveConsumer(save);
        } else if (current instanceof String s) {
            field = entries.startStrField(name, s).setDefaultValue((String) fallback)
                .setErrorSupplier(next -> valueSpec.test(next)
                    ? Optional.empty()
                    : Optional.of(Component.translatable(LANG + "invalid")))
                .setSaveConsumer(save);
        } else {
            // Lists and custom types: shown, edited in the file. NeoECO declares none today.
            return entries.startTextDescription(Component.empty().append(name).append(": ")
                .append(Component.literal(String.valueOf(current)).withStyle(ChatFormatting.YELLOW))
                .append(Component.translatable(LANG + "file_only").withStyle(ChatFormatting.GRAY))).build();
        }
        if (tooltip.length > 0) field.setTooltip(tooltip);
        // Cloth's restart prompt offers to quit the game, so only a game restart uses it; a world restart is a tooltip line.
        if (valueSpec.restartType() == ModConfigSpec.RestartType.GAME) field.requireRestart();
        return (AbstractConfigListEntry) field.build();
    }

    private static Component enumName(Enum<?> value) {
        return value instanceof TranslatableEnum translatable
            ? translatable.getTranslatedName()
            : Component.literal(value.name());
    }

    private static Component label(@Nullable String langKey, String key) {
        return langKey != null && Language.getInstance().has(langKey)
            ? Component.translatable(langKey)
            : Component.literal(key);
    }

    /** Prefers the {@code .tooltip} translation; the spec comment (already bilingual) is the fallback. */
    private static Component[] tooltip(
        @Nullable String langKey, @Nullable String comment, ModConfigSpec.RestartType restart) {
        List<Component> lines = new ArrayList<>();
        if (langKey != null && Language.getInstance().has(langKey + ".tooltip")) {
            for (String line : Language.getInstance().getOrDefault(langKey + ".tooltip").split("\n")) {
                lines.add(Component.literal(line));
            }
        } else if (comment != null && !comment.isBlank()) {
            Arrays.stream(comment.split("\n")).map(String::strip).filter(s -> !s.isEmpty())
                .map(Component::literal).forEach(lines::add);
        }
        if (restart == ModConfigSpec.RestartType.WORLD) {
            lines.add(warning(LANG + "restart.world"));
        } else if (restart == ModConfigSpec.RestartType.GAME) {
            lines.add(warning(LANG + "restart.game"));
        }
        return lines.toArray(Component[]::new);
    }

    private static MutableComponent warning(String key) {
        return Component.translatable(key).withStyle(ChatFormatting.GOLD);
    }

    private static List<String> append(List<String> path, String key) {
        List<String> result = new ArrayList<>(path.size() + 1);
        result.addAll(path);
        result.add(key);
        return List.copyOf(result);
    }
}
