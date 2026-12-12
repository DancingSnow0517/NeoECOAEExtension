---
navigation:
  title: Multiblock Auto Builder
  icon: neoecoae:crafting_system_l9
  position: 30
  parent: neoecoae_intro/index.md
---

# Multiblock Auto Builder

Controllers provide structure preview and automatic building.

It supports the [storage](storage_system.md), [computation](computation_system.md) and [crafting](crafting_system.md) systems.

## Building

Open the building panel with the button on the side of the controller and choose the structure length.

Check the structure preview and materials in the panel, enable mirroring if needed, then click **Build** to start construction.

Changing the controller's facing or the structure length requires a new preview.

## Structure Preview

| Preview Entry | Meaning |
|-------|-----------|
| Missing blocks | Structure blocks waiting to be placed |
| Conflicting blocks | Existing blocks that must be cleared |
| Reusable blocks | Structure blocks that can be kept |
| Required items | Amount of materials needed to build |

Valid structure blocks can be reused; conflicting blocks must be cleared first.

## Material Consumption

Materials come from the player's inventory and from supported containers such as shulker boxes and backpacks.

## Interrupted Builds

If materials run out or a target position is blocked, the build stops. Resolve the problem, preview again and click **Build** to continue.

## JEI / EMI Structure Preview

The preview supports switching layers, length and formed appearance.

Cycle controls: left-click for the next option, right-click for the previous one.
