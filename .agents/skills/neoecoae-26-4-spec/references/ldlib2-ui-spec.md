# LDLib2 + `eco.lss` UI Specification & Pitfalls (MC 26.4)

Detailed rules and verified workarounds for building themeable, pixel-accurate AE2/ECO UIs on LDLib2 26.4 (`26.4.2.51+`).

## 1. Theme & Stylesheet Rules (`assets/neoecoae/lss/eco.lss`)

- **Explicit texture registration**: Register every shared texture explicitly in `EcoTextures.registerBuiltin` under provider `"ui-eco"` (no reflection). Reference them in LSS via `built-in(ui-eco:KEY)`.
- **No inline visual styling in Java**:
  - Forbidden in Java: `.style(...)`, `.buttonStyle(...)`, `.textStyle(...)`, visual `.slotStyle(...)` (e.g., `slotOverlay`, `hoverOverlay`).
  - Allowed in Java:
    - Server-evaluated behavioral slot flags (`slot.slotStyle(s -> s.isPlayerSlot(true).quickMovePriority(1))`), because the dedicated server does not evaluate client LSS.
    - Dynamic runtime-only textures (e.g., `new ItemStackTexture(adjacentBlock)`).
    - Structural layout properties (Flexbox/Grid direction, alignment, gap, explicit widget sizes, out-of-flow rail positioning).
- **LSS selector specificity**:
  - `button:host` has higher specificity than a bare `.my-class`. Style custom buttons as `button.my-btn:host`, custom item slots as `item-slot.my-slot`, and toggles via `.state-class .__toggle_button__`.
  - LSS enum values use lowercase kebab-case (`hover-roll`, `down-to-up`).
- **Button icons**: LDLib2 26.4's `ButtonRenderer` draws only `buttonStyle` textures and does **not** invoke `Button.drawBackgroundAdditional`. Render button icons as a non-hit-testable child `UIElement` (`setAllowHitTest(false)`) styled by an icon CSS class (`EcoSideBar.createIconButton`).

## 2. Pixel Geometry & Alignment Spec

### Main Panel (`background.png` + `.eco-panel-root`)
- `background.png` (`16×16`) 9-slice border is `(left=2, top=2, right=2, bottom=4)`:
  - Left/Right outer frame = `2px` (`1px` `#413F54` dark + `1px` `#F2F2F2` white).
  - Bottom outer frame = `4px` (`1px` `#F2F2F2` white + `2px` `#878FA5` shadow bevel + `1px` `#413F54` dark).
- Standard content width = **`162px`** (matching `9 × 18` `InventorySlots`), producing a **`178px`** wide panel with `padding-horizontal: 8`.
- To make the visible `#CBCCD4` gray band equal (`6px`) on left, right, and bottom:
  - `padding-horizontal: 8` (`8 - 2 = 6px` gray)
  - `padding-bottom: 10` (`10 - 4 = 6px` gray)
  - `padding-top: 6`
- Align machine working rows to the full `162px` width whenever practical so outer tanks/controls sit flush with the player inventory's left and right edges.

### Slot Borders, Group Frames & Output Slots
- `slot.png` (`18×18`) has a `1px` transparent outer rim; `inventory_border.png` (`.panel_border`) is a `1px` `#F2F2F2` frame with a transparent interior. Placing `.panel_border` directly around a slot grid (`padding: 0`) overlaps the slots' outer rim cleanly.
- `ColorBorderTexture(-1, color)` draws `1px` **inside** the box; positive `1` draws **outside**. `EcoTextures.GROUP_FRAME` uses `-1` (`0xFF878FA5`):
  - `.eco-tank-frame` (`padding-all: 1`) sits flush (`0px` gap) against the tank's white `.panel_border`.
  - `.eco-input-group-frame` (`padding-all: 2`) leaves an exact `1px` `#CBCCD4` gap outside the input grid's white `.panel_border`.
  - Both `EcoFluidTank` (`18×56` slot + `1px` frame) and a 3×3 `EcoSlotGrid` (`54×54` + `2px` frame) are **`58px`** tall and align top-to-bottom automatically.
- **Large Output Slot (`EcoOutputSlot`)**: Wrap an interactive `18×18` `ItemSlot` (`item-slot.eco-output-slot-inner { background: empty; }`) centered inside a `26×26` `.eco-output-slot` (`OUTPUT_SLOT_BG = group(ITEM_SLOT, INVENTORY_BORDER)`). Keeps hit area `18×18` while giving the visual oversized output frame.

### Right-Docked Side Panels & Network Toolbox
- `SIDE_BAR_RIGHT_SLOTS` (`mirrored_button_slot_up.png`, `23×30`) **MUST** use `.setBorder(2, 5, 3, 7)` (never `left=0`).
  - Reason: `x=0` contains the `1px` transparent corner notches that preserve the main panel's vertical `#F2F2F2` border above and below the tab; `x=1` carries the corner transition into `#413F54` / `#F2F2F2` / `#878FA5`. Setting `left=0` stretches `x=0` horizontally on wide tabs (>23px) and breaks both L-corners.
- Dock any right-attached tab of width `W_tab` at `right(-(W_tab - 2))` so its left edge lands at `x = W_main - 2` (overlapping the main panel's `2px` right frame seamlessly).
- With `padding-left: 0` on `.eco-toolbox-panel` (`width = 59`, `right(-57)`), the 3×3 slot grid's left white border lands on `x = W_main - 2`, colinear with both the main panel's right white border and the right upgrade rail above it.
- Vertical alignment of the 3×3 Network Toolbox with the 3×9 main inventory (`54px` tall):
  - `bottom = rootPadBottom + hotbarHeight + hotbarMarginTop - toolboxPadBottom`
  - With `.eco-panel-root` (`10`), hotbar (`18`), gap (`4`), and `.eco-toolbox-panel` (`7`): `bottom = 10 + 18 + 4 - 7 = 25`.

## 3. Verified LDLib2 26.4 Pitfalls & Mandatory Patterns

### Pitfall A: Negative Margins Break Auto-Height Layout
- **Bug**: In LDLib2 `26.4.2.51` + Taffy `1.1.5`, any in-flow child with a negative `marginTop` inside an auto-sized `COLUMN` root causes `ModularUI.calculateStyleAndLayout()` to re-dirty layout on every iteration and run all 10 retries, subtracting `marginTop` 11 times from the root height (shrinking the panel and causing the hotbar to overflow).
- **Rule**: **Never** use negative margins on in-flow Flexbox children. Group related rows into nested `EcoLayout.column(...)` containers with positive `gapAll(...)` / `paddingTop(...)` instead.

### Pitfall B: Subclassing `FluidSlot` Breaks LSS Styling
- **Bug**: Subclassing `FluidSlot` changes `getElementName()`, preventing `fluid-slot { ... }` rules in `eco.lss` from matching and leaving `FluidSlot`'s dark default `Sprites.RECT_DARK` background active.
- **Rule**: Always **compose** a plain `new FluidSlot()` inside a wrapper `UIElement` (`EcoFluidTank`) and draw always-visible overlays (such as graduation tick marks) as a non-hit-testable child `UIElement` (`setAllowHitTest(false)`).

### Pitfall C: Missing Dark Screen Dimming Backdrop
- **Bug**: LDLib2 26.4's `ModularUIContainerScreen` and `ModularUIScreen` override MC 26.4's `Screen.extractBackground(GuiGraphicsExtractor)` with an empty method, suppressing vanilla `Screen.extractTransparentBackground`.
- **Rule**: Always construct screens via `EcoModularUI.create(root, player)`. It tags `root` with `eco-screen`, and `NeoECOAEClient.onScreenRenderBackground` listens to `ScreenEvent.Render.Background` to call `screen.extractTransparentBackground(event.getGuiGraphics())` strictly for ECO UIs without Mixins.

### Pitfall D: Empty-Slot Tooltips Overwriting Installed Item Tooltips
- **Mechanism**: LDLib2 `ModularUIWidget` dispatches `UIEvents.HOVER_TOOLTIPS` starting at `lastHoveredElement` and walks up `el.getParent()` until a node sets `event.hoverTooltips != null`. `ItemSlot.onHoverTooltips` returns early when `getValue().isEmpty()`.
- **Rule**: Attach AE2 empty-slot tooltips on the **parent panel container** (`EcoPlayerInventory.createNetworkToolbox` for `toolbeltName + GuiText.UpgradeToolbelt`, `EcoSideBar.rightUpgradeSlots(slots, machine)` for `GuiText.CompatibleUpgrades + Upgrades.getTooltipLinesForMachine(machine)`). Filled slots set the item tooltip first and stop traversal; empty slots and panel padding fall through to the AE2 tooltip.

### Pitfall E: Headless Layout Unit Tests (`LDLib2.isServer()`)
- **Gotcha**: `UIElement.layout(Consumer)` returns early when `LDLib2.isServer()` is true (including NeoForge's `unitTest` server distribution).
- **Rule**: In headless JUnit layout tests (see `WorkstationLayoutTest`), mutate layout via `element.getLayout()` directly, parse `assets/neoecoae/lss/eco.lss` via `Stylesheet.parse(lss)`, run `mui.init(854, 480)`, and assert exact computed coordinates and sizes.

### Pitfall F: Never Return `null` from `BlockUI#createUI` (Simultaneous Break + Right-Click Crash)
- **Bug**: LDLib2 26.4's `ModularUIContainerMenu.<init>` calls `setModularUI(createUI(holder))` unconditionally and throws `NullPointerException` (disconnecting the client) if `createUI` returns `null`. When a player presses left-click (break) and right-click (open UI) simultaneously, the server can send `OpenMenu` right before the client breaks the block, causing `level.getBlockEntity(pos)` to be `null` on the client.
- **Rule**: Verify the target BE exists in `useWithoutItem` before calling `BlockUIMenuType.openUI`, AND **never** return `null` from `BlockUI#createUI(holder)` — always return `ModularUI.of(UI.empty(), holder.player)` as a non-null fallback when the BE is absent or mismatched.
