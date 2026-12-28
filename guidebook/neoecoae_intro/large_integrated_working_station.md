---
navigation:
  title: Large Integrated Working Station
  icon: neoecoae:integrated_working_station
  position: 24
  parent: neoecoae_intro/index.md
item_ids:
  - neoecoae:large_integrated_working_station_casing
  - neoecoae:large_integrated_working_station_input_hatch
  - neoecoae:large_integrated_working_station_smart_cooling_module
  - neoecoae:large_integrated_working_station_output_hatch
  - neoecoae:large_integrated_working_station_interface
  - neoecoae:integrated_working_station_module_empty
---

# Large Integrated Working Station

# What Is the Large Integrated Working Station

- A multiblock processing machine
- **Extremely efficient**, processing tens of thousands of recipe operations in parallel at once
- Install an **upgrade module** to process recipes from other AE add-ons

# Large Integrated Working Station

The structure requires the following blocks:

<ItemGrid>
<ItemIcon id="neoecoae:integrated_working_station" />
<ItemIcon id="neoecoae:large_integrated_working_station_casing" />
<ItemIcon id="neoecoae:large_integrated_working_station_interface" />
<ItemIcon id="neoecoae:large_integrated_working_station_input_hatch" />
<ItemIcon id="neoecoae:large_integrated_working_station_output_hatch" />
</ItemGrid>

> When gathering materials, you can select the structure in JEI, press "+" to encode a pattern and order every required block in one go.

Build the blocks as shown below to complete the Large Integrated Working Station.

<Row>
<GameScene interactive={true} zoom="3">
  <Block id="neoecoae:large_integrated_working_station_casing" x="0" y="0" z="0"></Block>
  <Block id="neoecoae:large_integrated_working_station_casing" x="1" y="0" z="0"></Block>
  <Block id="neoecoae:large_integrated_working_station_casing" x="2" y="0" z="0"></Block>
  <Block id="neoecoae:large_integrated_working_station_output_hatch" x="0" y="0" z="1"></Block>
  <Block id="neoecoae:large_integrated_working_station_interface" x="1" y="0" z="1"></Block>
  <Block id="neoecoae:large_integrated_working_station_input_hatch" x="2" y="0" z="1"></Block>
  <Block id="neoecoae:large_integrated_working_station_casing" x="0" y="1" z="0"></Block>
  <Block id="neoecoae:integrated_working_station" x="1" y="1" z="0"></Block>
  <Block id="neoecoae:large_integrated_working_station_casing" x="2" y="1" z="0"></Block>
  <Block id="neoecoae:large_integrated_working_station_casing" x="0" y="1" z="1"></Block>
  <Block id="neoecoae:large_integrated_working_station_casing" x="1" y="1" z="1"></Block>
  <Block id="neoecoae:large_integrated_working_station_casing" x="2" y="1" z="1"></Block>
</GameScene>
<GameScene interactive={true} zoom="3">
  <ImportStructure src="../scenes/big_worker.nbt" />
  <IsometricCamera yaw="135" pitch="30" />
</GameScene>
</Row>

# Connecting to the ME Network

<GameScene interactive={true} zoom="3">
  <ImportStructure src="../scenes/big_worker.nbt" />
  <IsometricCamera yaw="135" pitch="30" />
  <BoxAnnotation min="0 1 3" max="2 2 2" color="#FFA7FF" thickness="0.06" />
  <BoxAnnotation min="0 1 1" max="2 2 0" color="#FFA7FF" thickness="0.06" />
  <BoxAnnotation min="1 0 2" max="2 1 1" color="#FFA7FF" thickness="0.06" />
</GameScene>

> Every outlined position can connect to the AE2 network or accept FE input.

# Storing Processing Patterns

<BlockImage id="neoecoae:large_integrated_working_station_interface" scale="2"></BlockImage>

The <ItemLink id="neoecoae:large_integrated_working_station_interface" /> holds patterns; installing <ItemLink id="ae2:capacity_card" /> increases the number it can store.

---

# Upgrade Modules and Compatible Recipes

![Upgrade module](../screenshots/working_station/upgrade_module.png)

The controller screen has one **upgrade module** slot at the upper right, and a machine can hold only one card. Different cards unlock the recipes of different mods.

A module only appears once its mod is installed.

The Extended AE module unlocks circuit cutter recipes, including those that require fluid.

> With a module installed, the controller lights, running screen and interface circuits switch to that mod's theme color
>
> From left to right: Extended AE, Crystal Science, Advanced AE and the regular appearance

<GameScene interactive={true} fullWidth={true} zoom="2">
  <Block id="neoecoae:large_integrated_working_station_casing" p:formed="true" p:invisible="true" x="0" y="0" z="0"></Block>
  <Block id="neoecoae:integrated_working_station" p:formed="true" p:working="true" p:module="regular" x="1" y="1" z="0"></Block>
  <Block id="neoecoae:large_integrated_working_station_casing" p:formed="true" p:invisible="true" x="2" y="1" z="1"></Block>
  <Block id="neoecoae:large_integrated_working_station_casing" p:formed="true" p:invisible="true" x="4" y="0" z="0"></Block>
  <Block id="neoecoae:integrated_working_station" p:formed="true" p:working="true" p:module="advanced_ae" x="5" y="1" z="0"></Block>
  <Block id="neoecoae:large_integrated_working_station_casing" p:formed="true" p:invisible="true" x="6" y="1" z="1"></Block>
  <Block id="neoecoae:large_integrated_working_station_casing" p:formed="true" p:invisible="true" x="8" y="0" z="0"></Block>
  <Block id="neoecoae:integrated_working_station" p:formed="true" p:working="true" p:module="ae2cs" x="9" y="1" z="0"></Block>
  <Block id="neoecoae:large_integrated_working_station_casing" p:formed="true" p:invisible="true" x="10" y="1" z="1"></Block>
  <Block id="neoecoae:large_integrated_working_station_casing" p:formed="true" p:invisible="true" x="12" y="0" z="0"></Block>
  <Block id="neoecoae:integrated_working_station" p:formed="true" p:working="true" p:module="extendedae" x="13" y="1" z="0"></Block>
  <Block id="neoecoae:large_integrated_working_station_casing" p:formed="true" p:invisible="true" x="14" y="1" z="1"></Block>
  <BlockAnnotation x="1" y="1" z="0" color="#878fa5">Regular (no module or the blank module)</BlockAnnotation>
  <BlockAnnotation x="5" y="1" z="0" color="#b668d0">Advanced AE</BlockAnnotation>
  <BlockAnnotation x="9" y="1" z="0" color="#7dcbe8">Crystal Science</BlockAnnotation>
  <BlockAnnotation x="13" y="1" z="0" color="#45d9a0">Extended AE</BlockAnnotation>
  <IsometricCamera yaw="185" pitch="20" />
</GameScene>

> The `largeWorkstationIgnoreUpgradeCards` config defaults to `false`. Set it to `true` and re-enter the world or restart the server to use every compatible recipe without installing a module.

---

# Improving Efficiency

The machine runs 256 parallel operations per batch by default, reaching up to 262,144 once accelerated, and acceleration requires the **temperature mechanic**.

## Temperature Mechanic

![Temperature](../screenshots/computation/temperature.png)

Enabling **overclocking** and running the machine continuously raises its temperature, which in turn raises its tier, accelerating operation and increasing power use.

Once the machine stops working, its temperature **cools down naturally**.

| Tier   |   Required temperature |  Parallel limit per batch |
|------|--------:|--------:|
| Regular   |     None |     256 |
| 4 zones | ≥ 20 °C |  16,384 |
| 6 zones | ≥ 50 °C |  65,536 |
| 9 zones | ≥ 80 °C | 262,144 |

## Preheat System

![Preheat](../screenshots/computation/preheat.png)

Instead of waiting for processing to heat the machine up, right-click the overclock button to toggle the **preheat system**, which keeps the machine in a high temperature zone at a continuous power cost.

## Cooling System

Reaching 100 °C overheats the machine and stops it, and it may even need **Cryotheum Solution** for forced cooling, so long full-load operation requires active cooling.

- With **active cooling** enabled on the controller screen, the machine continuously consumes coolant to cool down, all the way to the minimum temperature
- Active cooling does nothing when coolant is missing or the output hatch is full
- With coolants that produce byproducts, drain the waste fluid from the output hatch promptly

| Coolant  |   Cooling per second | Byproduct                   |
|------|-------:|-----------------------|
| Water    | 0.1 °C | Steam when Mekanism is installed, otherwise none |
| Liquid Sodium  | 0.3 °C | Superheated Sodium (Mekanism)         |
| Cryotheum Solution | 0.6 °C | None                     |

Stronger coolants cool faster, but can also push the temperature too low and slow the machine down.

## Smart Cooling Controller

The <ItemLink id="neoecoae:large_integrated_working_station_smart_cooling_module" /> can adjust the machine's temperature automatically, holding it steady in a chosen temperature zone.

<Row>
<GameScene interactive={true} zoom="3">
  <Block id="neoecoae:large_integrated_working_station_casing" p:formed="true" p:invisible="true" x="0" y="0" z="0"></Block>
  <Block id="neoecoae:large_integrated_working_station_casing" p:formed="true" p:invisible="true" x="1" y="0" z="0"></Block>
  <Block id="neoecoae:large_integrated_working_station_casing" p:formed="true" p:invisible="true" x="2" y="0" z="0"></Block>
  <Block id="neoecoae:large_integrated_working_station_casing" p:formed="true" p:invisible="true" x="0" y="1" z="0"></Block>
  <Block id="neoecoae:integrated_working_station" p:formed="true" p:smart_cooling="true" x="1" y="1" z="0"></Block>
  <Block id="neoecoae:large_integrated_working_station_casing" p:formed="true" p:invisible="true" x="2" y="1" z="0"></Block>
  <Block id="neoecoae:large_integrated_working_station_output_hatch" p:formed="true" x="0" y="0" z="1"></Block>
  <Block id="neoecoae:large_integrated_working_station_interface" p:formed="true" x="1" y="0" z="1"></Block>
  <Block id="neoecoae:large_integrated_working_station_input_hatch" p:formed="true" x="2" y="0" z="1"></Block>
  <Block id="neoecoae:large_integrated_working_station_casing" p:formed="true" p:invisible="true" x="0" y="1" z="1"></Block>
  <Block id="neoecoae:large_integrated_working_station_smart_cooling_module" p:formed="true" p:facing="south" x="1" y="1" z="1"></Block>
  <Block id="neoecoae:large_integrated_working_station_casing" p:formed="true" p:invisible="true" x="2" y="1" z="1"></Block>
  <IsometricCamera yaw="45" pitch="30" />
  <BlockAnnotation x="1" y="1" z="1" color="#66bb6a" />
</GameScene>
![Cooling controller](../screenshots/computation/cool_control.png)
</Row>

- **Thermostatic control**: when the temperature is too low it spends **power** to heat automatically; when too high it spends **coolant** to cool automatically
- **Automatic coolant from the ME network**: drag a fluid in from JEI/EMI to specify the coolant in the marking slot of the **coolant buffer** area

> The panel does not show the player inventory; hold a fluid container in your main hand, then open the module and right-click the marking slot.

---

# Troubleshooting

| Symptom             | Cause and fix                                                      |
|----------------|------------------------------------------------------------|
| Blocks placed but not formed      | Check the structure is correct, or switch to the auto builder                                           |
| Overclocking on but still only 256 parallel | The temperature has not reached 20 °C yet; keep the machine running, or right-click the overclock button to preheat                              |
| Tasks only use 256 parallel after cooling down | Enable overclocking so the temperature climbs back over the original tier threshold and it recovers automatically                                        |
| Temperature still rising with cooling on     | Heat production exceeds cooling; use a stronger coolant, or check the fluid amount and output hatch                                   |
| Temperature keeps falling and losing tiers after switching to Cryotheum  | Cooling exceeds heat production; use a weaker coolant, or use the smart cooling controller                                 |
| Tasks report an upgrade card mismatch     | Install the upgrade card that recipe supports in the workstation controller; if the ME network cannot read the pattern, check that the structure is formed and that the pattern's materials, products and batch size match the recipe |
| Overheat recovery progress does not grow or resets to zero   | Check the recovery coolant (default Cryotheum Solution), active cooling is on, the output hatch is clear, and nothing interrupts or reloads during recovery                          |

> Every temperature problem can be solved by installing the <ItemLink id="neoecoae:large_integrated_working_station_smart_cooling_module" />

---

## Thermal Difficulty: MEDIUM, EASY and NONE

> This part gets deep

The server config `largeWorkstationThermalDifficulty` sets the difficulty of the temperature mechanic, with `NONE` / `EASY` / `MEDIUM` available and **MEDIUM** as the default; re-enter the world or restart the server after changing it. `NONE` disables the whole temperature mechanic, see the next section. The heating, cooling, overheating and smart cooling values above and below are all **EASY** rules; MEDIUM differs from it as follows:

|      | EASY                                | MEDIUM (default)                                                                      |
|------|-------------------------------------|---------------------------------------------------------------------------------|
| Overheat shutdown | 373.15 K (100 °C)                    | **398.15 K (125 °C)**                                                            |
| Active cooling | Fixed rate: water / sodium / cryotheum 0.1 / 0.3 / 0.6 K per second | Varies with temperature: cooling per second = fixed rate × (temperature − 273.15) / 85, the same as EASY at 358.15 K, and faster the hotter it gets             |
| Overheat penalty | None                                   | Above **358.15 K (85 °C)** it enters the overheat zone                                                    |
| Smart cooling | Fixed 100000 AE/t, at least 300 mB/t          | Billed by the heat actually removed, see below                                                                  |
| Processing heat | Any processing produces full-load heat, regardless of count                    | **Scales linearly with count**: load = crafts this tick ÷ 291,271, up to 100%; a full 9-tier batch of 262,144 heats at 90%, while 256 barely heats |

**The overheat zone.** As the temperature climbs from 358.15 K toward 398.15 K, three penalties grow steadily:

- **Power**: the recipe's AE and FE costs are multiplied by `e^(7413 × (1/358.15 − 1/temperature))`. At 100 °C about ×2.3, at 109 °C about ×3.7, and ×8 at 125 °C. The FE portion is calculated from the original ledger, then multiplied and rounded up.
- **Speed**: falls linearly, leaving only 40% at the shutdown line; skipped ticks neither advance nor produce processing heat.
- **Parallel limit**: falls by the −2/3 power of the power multiplier (`parallel = power multiplier^(−2/3)`), in 5% steps; it drops fastest just above 85 °C and flattens out later, reaching 25% at the shutdown line, i.e. 262,144 at 9 tiers falls to 65,536, with an actual in-operation floor of 30%. Only new orders and refills are affected; batches already being processed do not shrink.

Processing heat inside the overheat zone also fluctuates with temperature, which affects only the temperature change and never the power bill. Combined with cooling that gets faster the hotter it is, manual temperature control settles at different equilibrium points: with the same load and coolant, starting from different temperatures can settle in completely different places, and occasionally crossing a certain temperature pushes the machine to a higher equilibrium or even to a shutdown. The controller temperature card shows the current power multiplier, speed and parallel ratio.

**MEDIUM smart cooling.** Holding or heating consumes no coolant; when cooling is needed, the coolant used is `300 × heat to remove ÷ cooling per 100 mB at the current temperature`, and the closer the target is to 273.15 K and the higher the load, the more is used; the running power cost is `100000 AE × (coolant used ÷ 300)²`. Module heating is billed at the manual preheat price. When the target is set inside the overheat zone, recipes are still penalised by the overheat zone rules.

## Disabling the Temperature Mechanic: Coolant Mode

After setting `largeWorkstationThermalDifficulty` to `NONE` and re-entering the world or restarting the server, the workstation switches to **coolant mode**: no heating is needed and it cannot overheat, and the parallel limit is set directly by the coolant tier.

| Coolant                |  Parallel limit per batch |
|--------------------|--------:|
| No coolant, or overclocking and active cooling not both enabled |     256 |
| Water                  |  16,384 |
| Sodium                  |  65,536 |
| Cryotheum Solution               | 262,144 |

**Overclocking** and **active cooling** must both be enabled. An overclocked batch consumes 100 mB of coolant for each processing tick it actually advances (300 mB for the smart cooling controller), and nothing is consumed while idle, unpowered or paused. It pauses when coolant runs short, the tier is below the batch requirement, or byproducts are blocked, keeping materials and progress. A higher-tier coolant can sustain lower-tier batches.

Switching modes does not discard existing batches. The temperature and overheat state saved while the mechanic was off are retained, and checks resume when it is turned back on; machines that are already overheated still need to complete the cryotheum recovery.

## Processing Time and Energy

- **Processing time.** Newly accepted batches are all processed in **1 tick**, with parallelism deciding how many operations run at once and the total cost of each recipe unchanged. JEI / EMI still show the converted time of the source recipe as a reference, which does not represent the workstation's actual time; the 200 tick cap on source time and the time bases of each integration no longer limit new batches. A doubled pattern adds materials and cost proportionally, and new batches are still processed in 1 tick. Waiting for output no longer deducts processing energy; progress is kept when energy or cooling conditions are missing. Old jobs accepted before the update keep their original processing time, cost and paid progress, and are not repriced mid-job.
- **Power priority.** The button on the left of the screen switches between "AE first, FE tops up" and "FE first, AE tops up". AE comes from the ME grid; FE can be fed directly into the four top ports, or drawn from ME stock when Applied Flux is installed. The shortfall is covered using AE2's current conversion settings, and the switch never changes the price or paid progress of accepted orders.
- **The Advanced AE reaction chamber** can use AE or FE according to the chosen priority; recipes with two separate energy costs still pay both.
- Preheating and smart thermostatting use the same power priority; extra resources such as lightning cannot be replaced by energy.

JEI / EMI show energy use, processing time and extra requirements below each recipe; with Applied Flux installed FE recipes display FE, otherwise the equivalent AE.

## Server controls and custom coolants

Operators can inspect settings with `/neoecoae workstation`. Append `temperature none`, `temperature easy` or `temperature medium` to select the thermal rules. Use `ignore_upgrade_cards true` to bypass card requirements and `ignore_upgrade_cards false` to restore them. Commands apply after saving. Reload the world after manual config edits.

Cooling recipes may set `workstation_cooling_rate` in K/s at 100 mB per tick and `workstation_parallelism` for overclocked batches with active cooling in NONE mode. Defaults interpolate between the built-in tiers. Recovery requires a valid coolant in `#neoecoae:workstation_recovery_coolants` for 15 uninterrupted seconds.
