<p align="center"><img src="/images/logo.png" alt="Logo"></p>
<h1 align="center">Neo ECO AE Extension</h1>
<p align="center">ECO AE Extension for modern Minecraft versions NeoForge (1.21.1+).</p>
<h1 align="center">

English | [简体中文](/README_ZH_CN.md) | [繁體中文](/README_ZH_HK.md) | [文言文](/README_LZH.md)

</h1>

## Minecraft 26.1.2 integration scope

- **Base:** AE2 and LDLib2 for this Minecraft version; the Computatio planner library is bundled.
- **UI:** JEI workstation recipe navigation, REI filter-slot dragging, Jade status tooltips and an optional Cloth Config screen. NeoForge config files still work without Cloth Config.
- **Addons:** Existing ExtendedAE, AdvancedAE, Bigger AE2, Applied Flux, Omni Cells, Applied Replicatics and KubeJS integrations use target-version APIs. ExtendedAE Plus is compiled against its 26.1.2 build (1.6.3). MMCR hosted dispatch and progress inspection target **0.2.4** only.
- **Not enabled:** the 26.1.2 AE2LT alpha lacks the time-wheel CPU API used by the Thunderbolt planner. No 1.21.1 runtime fallback is installed for Thunderbolt Core, AE2 Pattern Disk, EMI, MEGA Cells, Mekanism / Applied Mekanistics, Applied Create, Applied Botanics, Ars Énergistique or Replication AE2 Bridge. The old OmniSequence: Transfinite dispatch bridge was removed; Omni Cells is a separate, supported addon.

## Overview

API documentation: [English](docs/API.md) · [简体中文](docs/API_ZH_CN.md).

Neo Eco AE Extension is an upgraded version of [Eco AE Extension](https://github.com/sddsd2332/NovaEngineering-ECOAEExtension), incorporating the MMCE multi-block structures from [Nova Engineering - World](https://www.mcmod.cn/modpack/784.html). With the original author's consent, it is distributed under the GNU GENERAL PUBLIC LICENSE Version 3 (GPLv3).

## What does Neo Eco AE Extension offer?

Neo Eco AE Extension introduces three large-scale components to Applied Energistics 2, separating crafting, storage, and computation into three independent multiblock structures. Each structure has three tiers, with each tier providing a significant performance boost over the previous one.

In addition, the mod offers a range of high-performance components, greatly enhancing the ease and comfort of automation, making your automation journey as effortless as breathing.

## Important Reminder

Neo Eco AE Extension and Eco AE Extension are related only through an authorized porting relationship. There is no direct affiliation or dependency between the two projects. Each is independently maintained and developed by separate development teams.

Please do not submit issues, bug reports, or technical support requests related to Neo Eco AE Extension to the Eco AE Extension project. Such reports cannot be properly addressed and may cause unnecessary disruption to the maintenance and development work of the Eco AE Extension team.

Project maintenance and development information:   
Eco AE Extension is led and developed by **Hikari_Nova**;    
Neo Eco AE Extension is led and developed by **DancingSnow0517**.    
