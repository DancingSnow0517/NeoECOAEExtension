package cn.dancingsnow.neoecoae.data.lang;

import dev.anvilcraft.lib.v2.registrum.providers.RegistrumLangProvider;

/**
 * English language entries for NeoForge's built-in {@code ConfigurationScreen}.
 */
final class ConfigLangs {
    private ConfigLangs() {
    }

    static void accept(RegistrumLangProvider provider) {
        // Screen & config file sections
        provider.add("neoecoae.configuration.title", "Neo ECO AE Extension Configuration");
        provider.add("neoecoae.configuration.section.neoeco.server.toml", "Server Settings");
        provider.add("neoecoae.configuration.section.neoeco.server.toml.title", "Neo ECO AE Extension - Server Settings");
        provider.add("neoecoae.configuration.section.neoeco.client.toml", "Client Settings");
        provider.add("neoecoae.configuration.section.neoeco.client.toml.title", "Neo ECO AE Extension - Client Settings");

        // Client config
        provider.add("neoecoae.configuration.workstationTemperatureUnit", "Workstation Temperature Unit");
        provider.add(
            "neoecoae.configuration.workstationTemperatureUnit.tooltip",
            "Display unit for Large Integrated Working Station and Smart Cooling temperatures."
        );
        provider.add("neoecoae.configuration.craftingGraphDarkTheme", "Crafting Graph Dark Theme");
        provider.add(
            "neoecoae.configuration.craftingGraphDarkTheme.tooltip",
            "Use dark theme for the ECO crafting graph screen."
        );
        provider.add("neoecoae.configuration.uiFontFamilies", "UI Font Families");
        provider.add(
            "neoecoae.configuration.uiFontFamilies.tooltip",
            "Ordered fallback list of system font families for ECO's AnvilLib SDF font pipeline. Leave empty to follow AnvilLib Font's default."
        );

        provider.add("gui.neoecoae.config.font.button_default", "Default...");
        provider.add("gui.neoecoae.config.font.button_count", "Edit (%s)...");
        provider.add("gui.neoecoae.config.font.preview_sample", "AaBbCc 0123456789 · Craft Plan 12.5M / ∞");
        provider.add("gui.neoecoae.config.font.active_default", "Active: AnvilLib Font Default");
        provider.add("gui.neoecoae.config.font.active_chain", "Active: %s");
        provider.add("gui.neoecoae.config.font.selected_header", "Priority Order (%s)");
        provider.add("gui.neoecoae.config.font.system_header", "System Fonts (%s / %s)");
        provider.add("gui.neoecoae.config.font.search_placeholder", "Search system fonts...");
        provider.add("gui.neoecoae.config.font.empty_hint", "Empty (using AnvilLib Font default)");
        provider.add("gui.neoecoae.config.font.no_matches", "No matching system fonts");
        provider.add("gui.neoecoae.config.font.add_custom", "+ Add custom: %s");
        provider.add("gui.neoecoae.config.font.test_header", "Custom Text Preview");
        provider.add("gui.neoecoae.config.font.test_placeholder", "Type custom text to test...");
        provider.add("gui.neoecoae.config.font.test_reset_tooltip", "Reset sample text");
        provider.add("gui.neoecoae.config.font.reset", "Reset");

        provider.add("neoecoae.configuration.temperature_unit.kelvin", "Kelvin (K)");
        provider.add("neoecoae.configuration.temperature_unit.celsius", "Celsius (°C)");
        provider.add("neoecoae.configuration.temperature_unit.fahrenheit", "Fahrenheit (°F)");
        provider.add("neoecoae.configuration.temperature_unit.percent", "Percent (%)");

        // Server config - Structure
        provider.add("neoecoae.configuration.structure", "Multiblock Structure");
        provider.add(
            "neoecoae.configuration.structure.tooltip",
            "Maximum allowed lengths for ECO storage, crafting, and computation multiblocks."
        );
        provider.add("neoecoae.configuration.craftingSystemMaxLength", "Crafting System Max Length");
        provider.add(
            "neoecoae.configuration.craftingSystemMaxLength.tooltip",
            "Maximum allowed length of the ECO Crafting System multiblock, in blocks."
        );
        provider.add("neoecoae.configuration.computationSystemMaxLength", "Computation System Max Length");
        provider.add(
            "neoecoae.configuration.computationSystemMaxLength.tooltip",
            "Maximum allowed length of the ECO Computation System multiblock, in blocks."
        );
        provider.add("neoecoae.configuration.storageSystemMaxLength", "Storage System Max Length");
        provider.add(
            "neoecoae.configuration.storageSystemMaxLength.tooltip",
            "Maximum allowed length of the ECO Storage System multiblock, in blocks."
        );

        // Server config - Storage
        provider.add("neoecoae.configuration.storage", "Storage & Cooling");
        provider.add(
            "neoecoae.configuration.storage.tooltip",
            "Storage output transfer pacing and smart cooling refill settings."
        );
        provider.add("neoecoae.configuration.outputTransferIntervalTicks", "Output Transfer Interval (Ticks)");
        provider.add(
            "neoecoae.configuration.outputTransferIntervalTicks.tooltip",
            "Transfer interval in ticks for small queued storage outputs (1-20)."
        );
        provider.add("neoecoae.configuration.outputFlushThreshold", "Output Flush Threshold");
        provider.add(
            "neoecoae.configuration.outputFlushThreshold.tooltip",
            "Queued item amount threshold that triggers an immediate storage output flush."
        );
        provider.add("neoecoae.configuration.smartCoolingRefillThresholdPercent", "Smart Cooling Refill Threshold (%)");
        provider.add(
            "neoecoae.configuration.smartCoolingRefillThresholdPercent.tooltip",
            "Coolant tank fill percentage below which smart cooling refills (1-100)."
        );

        // Server config - Crafting
        provider.add("neoecoae.configuration.crafting", "Crafting & Planner");
        provider.add(
            "neoecoae.configuration.crafting.tooltip",
            "Pattern bus capacity, crafting events, and ECO planner resource budgets."
        );
        provider.add("neoecoae.configuration.craftingPatternBusPages", "Pattern Bus Pages");
        provider.add(
            "neoecoae.configuration.craftingPatternBusPages.tooltip",
            "Number of 63-slot pattern pages per ECO Smart Pattern Bus."
        );
        provider.add("neoecoae.configuration.postCraftingEvent", "Post ItemCraftedEvent");
        provider.add(
            "neoecoae.configuration.postCraftingEvent.tooltip",
            "Whether to post vanilla ItemCraftedEvent upon ECO crafting completion."
        );
        provider.add("neoecoae.configuration.planningMaxMillis", "Planner Max Time (ms)");
        provider.add(
            "neoecoae.configuration.planningMaxMillis.tooltip",
            "Cooperative wall-clock budget in milliseconds per planning session."
        );
        provider.add("neoecoae.configuration.planningMaxWork", "Planner Max Work Steps");
        provider.add(
            "neoecoae.configuration.planningMaxWork.tooltip",
            "Cooperative work-step budget per planning session."
        );
        provider.add("neoecoae.configuration.planningMaxMemoryMiB", "Planner Max Memory (MiB)");
        provider.add(
            "neoecoae.configuration.planningMaxMemoryMiB.tooltip",
            "Estimated retained memory budget in MiB for cycle solving."
        );

        // Server config - Workstation
        provider.add("neoecoae.configuration.workstation", "Integrated Working Station");
        provider.add(
            "neoecoae.configuration.workstation.tooltip",
            "Thermal mechanics and upgrade rules for the Large Integrated Working Station."
        );
        provider.add("neoecoae.configuration.largeWorkstationThermalDifficulty", "Thermal Difficulty");
        provider.add(
            "neoecoae.configuration.largeWorkstationThermalDifficulty.tooltip",
            "Thermal difficulty for the Large Integrated Working Station (None, Easy, or Medium)."
        );
        provider.add("neoecoae.configuration.largeWorkstationIgnoreUpgradeCards", "Ignore Upgrade Card Restrictions");
        provider.add(
            "neoecoae.configuration.largeWorkstationIgnoreUpgradeCards.tooltip",
            "Ignore upgrade card restrictions on the Large Integrated Working Station."
        );

        provider.add("neoecoae.configuration.thermal_difficulty.none", "None");
        provider.add("neoecoae.configuration.thermal_difficulty.easy", "Easy");
        provider.add("neoecoae.configuration.thermal_difficulty.medium", "Medium");

        // Server config - Debug
        provider.add("neoecoae.configuration.debug", "Debug Logging");
        provider.add(
            "neoecoae.configuration.debug.tooltip",
            "Diagnostic logging switches for planner, dispatch watchdog, and storage."
        );
        provider.add("neoecoae.configuration.debug.planning", "Planner Debug Logging");
        provider.add(
            "neoecoae.configuration.debug.planning.tooltip",
            "Enable crafting planner diagnostic logging."
        );
        provider.add("neoecoae.configuration.debug.dispatch", "Dispatch Debug Logging");
        provider.add(
            "neoecoae.configuration.debug.dispatch.tooltip",
            "Enable crafting dispatch watchdog logging."
        );
        provider.add("neoecoae.configuration.debug.storage", "Storage Debug Logging");
        provider.add(
            "neoecoae.configuration.debug.storage.tooltip",
            "Enable storage persistence and transfer logging."
        );
    }
}
