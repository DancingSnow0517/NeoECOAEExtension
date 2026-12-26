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
- `block/` — `Block` subclasses only. Plain full-cube casings use vanilla `Block` directly without custom subclasses.
- `block/entity/` — `BlockEntity` subclasses only (no per-feature top-level `workstation/` package). Keep BEs strictly free of UI layout code; expose a clean ViewModel interface for UI screens.
- `content/<subsystem>/` — Registrum registration declarations, capabilities, and `FMLCommonSetupEvent` hooks (e.g., `content/core/`, `content/workstation/`).
- `ui/kit/` — Reusable, themeable LDLib2 UI building blocks (`EcoModularUI`, `EcoTextures`, `EcoLayout`, `EcoSideBar`, `EcoFluidTank`, `EcoSlotGrid`, `EcoOutputSlot`, `EcoProgressBar`, `EcoPlayerInventory`).
- `ui/<subsystem>/` — Screen viewmodels, `ModularUIContainerMenu` subclasses, and component-composed panels.
- `util/` — Pure stateless math/logic helpers (e.g., `EnergizedCrystalConversion`, `WorkstationSpeedCurve`).
- `client/` — `@Mod(value = NeoECOAE.MOD_ID, dist = Dist.CLIENT)` client-only hooks. Never import `net.minecraft.client.*` or `ModularUIContainerScreen` / `ModularUIScreen` from common packages.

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
  - `BlockEntity` persistence uses `ValueInput` / `ValueOutput` (`store`, `read`, `child`, `childOrEmpty`).
  - Recipes use `ItemStackTemplate` / `FluidStackTemplate` and `ServerLevel#recipeAccess().getRecipeFor(...)`.
  - Vanilla `Slot` requires 5 arguments including `Slot.Section`. Clamp floats with `Math.clamp(...)`.

## 4. LDLib2 UI Core Rules (Summary)

Before writing or editing any UI screen or widget, read [references/ldlib2-ui-spec.md](./references/ldlib2-ui-spec.md). Non-negotiable rules:

1. **Stylesheet-only visuals**: All visual styling MUST live in `assets/neoecoae/lss/eco.lss` referencing `built-in(ui-eco:*)` textures registered explicitly in `EcoTextures`. **Do NOT** call `.style(...)`, `.buttonStyle(...)`, `.textStyle(...)`, or visual `.slotStyle(...)` in Java (exceptions: server-side behavioral slot flags `isPlayerSlot`/`quickMovePriority`, and runtime dynamic textures like adjacent block `ItemStackTexture`).
2. **Declarative Flexbox / Grid layout**: Compose screens with `EcoLayout.row` / `EcoLayout.column` and `ui/kit/` components. **Do NOT** use hardcoded `(x, y)` `place(...)` helpers for in-flow content, and **do NOT** use monolithic baked panel background PNGs.
3. **Always use `EcoModularUI.create(root, player)`**: Automatically attaches `eco.lss` and the `eco-screen` marker required by `NeoECOAEClient` to restore the vanilla translucent dark screen backdrop.
4. **No negative margins on in-flow Flexbox children**: Avoids LDLib2 26.4's `calculateStyleAndLayout()` 10-iteration negative-margin bug.
5. **AE2-accurate empty-slot tooltips**: Attach `UIEvents.HOVER_TOOLTIPS` on panel containers (upgrade rail / network toolbox), never unconditionally on individual `ItemSlot`s.
6. **Verify layout with headless unit tests**: Add/update JUnit assertions under `src/test/.../ui/` and run `.\gradlew.bat test jar --no-daemon` before finishing.
