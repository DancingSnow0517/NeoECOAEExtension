---
name: neoecoae-26-4-spec
description: >-
  Project-level architecture, NeoForge 26.4 coding conventions, and LDLib2 + eco.lss UI specification
  for the Neo ECO AE Extension 26.4.1 rewrite. Load before adding or modifying blocks, block entities,
  registrations, data generation, or any LDLib2 UI screen/component in this repository.
---

# Neo ECO AE Extension (26.4.1) Project Spec

Follow these repository-wide standards on every change in the 26.4 rewrite. For detailed LDLib2 pixel geometry, LSS rules, and known 26.4 engine pitfalls, read [references/ldlib2-ui-spec.md](./references/ldlib2-ui-spec.md).

## 1. Package Layout & Separation of Concerns

- `api/component/` — Reusable immutable `DataComponent` records with `Codec` and `StreamCodec` (e.g., `AutoExportSides`).
- `block/` & `block/<subsystem>/` — `Block` subclasses organized by subsystem (`workstation`, `storage`, `crafting`, `computation`); shared core worldgen blocks live in `block/`. Plain full-cube casings use vanilla `Block` directly without custom subclasses.
- `block/entity/` & `block/entity/<subsystem>/` — Shared managed bases (`EcoNetworkedBlockEntity`, `EcoNetworkedPoweredBlockEntity`) live in `block/entity/`, while subsystem BEs live in `block/entity/<subsystem>/` (`workstation`, `storage`, `crafting`, `computation`). Keep BEs strictly free of UI layout code; UI panels read low-frequency `@DescSynced` state directly from the BE and bind high-frequency runtime telemetry only while open.
- `content/<subsystem>/` — Registrum registration declarations, capabilities, and `FMLCommonSetupEvent` hooks (e.g., `content/core/`, `content/workstation/`).
- `ui/kit/` — Reusable, themeable LDLib2 UI building blocks (`EcoModularUI`, `EcoTextures`, `EcoIcons`, `EcoLayout`, `EcoSideBar`, `EcoFluidTank`, `EcoSlotGrid`, `EcoOutputSlot`, `EcoProgressBar`, `EcoGauge`, `EcoScrollBar`, `EcoScrollContainer`, `EcoBuildPanel`, `EcoPlayerInventory`).
- `ui/<subsystem>/` — Component-composed LDLib2 panels reading directly from their BEs (`@DescSynced` for low-frequency state, open-UI bindings for high-frequency runtime telemetry).
- `util/` — Pure stateless math/logic helpers (e.g., `EnergizedCrystalConversion`, `WorkstationSpeedCurve`).
- `client/` — `@Mod(value = NeoECOAE.MOD_ID, dist = Dist.CLIENT)` client-only hooks and `client/multiblock/` pure-client virtual preview helpers (`ClientMultiblockPreviewWorld`, `ClientMultiblockScene`). Never import `net.minecraft.client.*`, `ModularUIContainerScreen`/`ModularUIScreen`, or instantiate `TrackedDummyWorld`/`Scene` on the server.

## 2. Nullness & Registration Standards

- **JSpecify `@NullMarked`**: Every Java package MUST contain a `package-info.java` annotated with `@org.jspecify.annotations.NullMarked`. Mark all nullable parameters, fields, and return values with `@org.jspecify.annotations.Nullable`.
- **Native Game Registries**: Use NeoForge Game Registries declared via `NERegistries` + `NERegistries.Keys` (`ResourceKey.createRegistryKey(...)`). Never hand-roll custom extension maps.
- **`NERegistrum` Only**: Register blocks, items, fluids, block entities, recipes, data components, and custom registry entries through `NERegistrum` (`extends AbstractRegistrum<NERegistrum>`). Do not introduce raw `DeferredRegister`.

## 3. MC 26.4 / NeoForge 26.4 Baseline Conventions

- **DataGen Models**:
  - Cross-shaped blocks (buds/clusters) MUST generate flat `minecraft:item/generated` item models via `prov.registerSimpleFlatItemModel(ctx.get())` rather than inheriting the 3D cross block model.
  - Emissive block models use `"neoforge_data": {"light_emission": 15}` (not legacy `block_light` / `sky_light`).
- **Transfer & Persistence API**:
  - Capabilities: `Capabilities.Item.BLOCK` (`ResourceHandler<ItemResource>`), `Capabilities.Fluid.BLOCK` (`ResourceHandler<FluidResource>`), `Capabilities.Energy.BLOCK` (`EnergyHandler`), `AECapabilities.IN_WORLD_GRID_NODE_HOST`.
  - Fluid tanks use `FluidStacksResourceHandler` with atomic `Transaction.openRoot()` mutations.
  - `BlockEntity` persistence and client sync use LDLib2's `FieldManagedStorage` (`EcoNetworkedBlockEntity` / `EcoNetworkedPoweredBlockEntity` implementing `ISyncPersistRPCBlockEntity` with `@Persisted` / `@DescSynced` / `@RequireRerender` and custom value types registered in `integration/ldlib2/NeoECOAELDLibPlugin#onLoad`); AE2 internal inventories (`AppEngInternalInventory`, `IUpgradeInventory`, `IConfigManager`) persist inside `saveCustomPersistedData` / `loadCustomPersistedData`.
  - **Strict `@DescSynced` vs UI-only sync separation**: Annotate ONLY low-frequency configuration, multiblock topology, or world-rendering fields with `@DescSynced`. **NEVER** annotate high-frequency per-tick runtime fields (`progressStep`, `activeTotalSteps`, `storedAe`, `internalAePower`, `thermalState`, `activeJobs`, active fluid `tank`s, cooling rates) with `@DescSynced`; sync those exclusively while a player has the UI open via compact LDLib2 UI bindings / `FluidSlot`.
  - Recipes use `ItemStackTemplate` / `FluidStackTemplate` and `ServerLevel#recipeAccess().getRecipeFor(...)`.
  - Vanilla `Slot` requires 5 arguments including `Slot.Section`. Clamp floats with `Math.clamp(...)`.

## 4. LDLib2 UI Core Rules (Summary)

Before writing or editing any UI screen or widget, read [references/ldlib2-ui-spec.md](./references/ldlib2-ui-spec.md). Non-negotiable rules:

1. **Stylesheet-only visuals**: All visual styling MUST live in `assets/neoecoae/lss/eco.lss` referencing `built-in(ui-eco:*)` textures registered explicitly in `EcoTextures`. **Do NOT** call `.style(...)`, `.buttonStyle(...)`, `.textStyle(...)`, or visual `.slotStyle(...)` in Java (exceptions: server-side behavioral slot flags `isPlayerSlot`/`quickMovePriority`, and runtime dynamic textures like adjacent block `ItemStackTexture`).
2. **Declarative Flexbox / Grid layout**: Compose screens with `EcoLayout.row` / `EcoLayout.column` and `ui/kit/` components. **Do NOT** use hardcoded `(x, y)` `place(...)` helpers for in-flow content, and **do NOT** use monolithic baked panel background PNGs.
3. **Always use `EcoModularUI.create(root, player)`**: Automatically attaches `eco.lss`, the `eco-screen` marker, and LDLib2's native `.screenBackground(ScreenBackground.DIMMED)` translucent dark backdrop.
4. **No negative margins on in-flow Flexbox children**: Avoids LDLib2 26.4's `calculateStyleAndLayout()` 10-iteration negative-margin bug.
5. **AE2-accurate empty-slot tooltips**: Attach `UIEvents.HOVER_TOOLTIPS` on panel containers (upgrade rail / network toolbox), never unconditionally on individual `ItemSlot`s.
6. **Verify layout with headless unit tests**: Add/update JUnit assertions under `src/test/.../ui/` and run `.\gradlew.bat test jar --no-daemon` before finishing.

## 5. Pre-Delivery Checklist

Run through every applicable item before asking for user acceptance or committing:

### A. Architecture, Nullness & Registration
- [ ] Every new package under `src/main/java` has a `package-info.java` with `@org.jspecify.annotations.NullMarked`; all nullable types use `@org.jspecify.annotations.Nullable`.
- [ ] All blocks, items, fluids, BEs, recipes, data components, and custom registries go through `NERegistrum` and `NERegistries` (zero raw `DeferredRegister`, zero ad-hoc extension maps).
- [ ] No client-only classes (`net.minecraft.client.*`, `TrackedDummyWorld`, `Scene`, `ModularUI*Screen`) are loaded or instantiated on the server side.
- [ ] Pure gameplay math / multiblock rules live in standalone testable classes without `Level` / `BlockEntity` coupling where practical.

### B. AE2 Network, Multiblock & Conservation
- [ ] All AE2-networked BEs extend `AEBaseBlockEntity` / `AENetworkedBlockEntity` and register their visual icon via `AEBaseBlockEntity.registerBlockEntityItem(...)` (verified in AE2 Network Status screen).
- [ ] Networked ticking machines implement `IGridTickable` (`SLEEP`/`URGENT`/`alertDevice`) rather than raw `BlockEntityTicker`.
- [ ] Non-interface multiblock members reject external ME cables (`setExposedOnSides(Set.of())`, `AECableType.NONE`) and link internally via `GridHelper.createConnection`; interfaces expose patterns via `ICraftingProvider` + `PatternContainer`.
- [ ] Items, fluids, and energy are strictly conserved across transactions, machine morphing/disbanding, and block breaking (no quantity truncation, no duplication/loss on rollback).

### C. Block Models, Textures & Rendering
- [ ] Formed multiblock sub-blocks avoid Z-fighting (hidden via `RenderShape.INVISIBLE` + `getShadeBrightness = 1.0F` + `propagatesSkylightDown = true` when covered by controller model).
- [ ] Blocks with `BlockTintSources` reserve `tintIndex == 0` as untinted white (`0xFFFFFFFF`) so `TerrainParticle` break/sprint particles are never tinted; custom emissive/accent layers use `tintIndex >= 1`.
- [ ] Cross-shaped blocks (buds/clusters) generate flat `item/generated` item models; emissive faces use `"neoforge_data": {"light_emission": 15}`.
- [ ] Zero vendored AE2 sprite atlases or monolithic baked GUI panel PNGs; every custom sprite is a clean single-file asset under `textures/gui/`.

### D. LDLib2 UI & AE2 Visual Alignment
- [ ] Checked legacy UI/screenshots *before* coding to align visual layout 1:1 while decomposing into reusable `ui/kit/` components + `eco.lss`.
- [ ] Zero inline visual `.style(...)` / `.buttonStyle(...)` / `.textStyle(...)` in Java; zero negative margins on in-flow Flexbox children; zero `null` return from `BlockUI#createUI`.
- [ ] Every screen uses `EcoModularUI.create(root, player)` (restoring the translucent dark backdrop).
- [ ] Every horizontally centered `TextElement` has an explicit `.width(...)`; cards with vertical pixel-art bars/sliders use exact integer gaps/margins (never odd-remainder `SPACE_BETWEEN`).
- [ ] Inputs use AE2 `inset.png` (`#f2f2f2` text + shadow); buttons use AE2-aligned `2px -> 1px` downward sink with `1px` inner icon/text depression; pattern slots use `background_blank_pattern.png`; locked optional slots use `0.2f` disabled wash (`ITEM_SLOT_DISABLED`).
- [ ] All tooltips follow AE2 palette (`WHITE` title, `GRAY` details, `RED` only for critical alerts) and reuse AE2 native `ButtonToolTips` / `GuiText` keys where applicable; no raw debug/config enum names exposed.
- [ ] All `FluidSlot`s are composed (never subclassed); phantom fluid slots bind `DataBindingBuilder.fluidStack`, enable `xeiPhantom()` on client, and handle cursor container clicks via RPC.

### E. Build, DataGen, Tests & Git Hygiene
- [ ] `.\gradlew.bat runData` regenerated all changed lang/model/recipe/loot/tag files cleanly when registrations or lang keys changed.
- [ ] `.\gradlew.bat test jar --no-daemon` passes with 0 failures and 0 compiler warnings; layout & logic unit tests updated.
- [ ] User has verified in-game changes before committing; commit contains only scoped changes with **no** AI `Co-authored-by:` trailer.
