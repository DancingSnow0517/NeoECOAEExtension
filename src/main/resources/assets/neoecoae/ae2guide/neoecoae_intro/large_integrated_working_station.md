---
navigation:
  title: Large Integrated Working Station
  icon: neoecoae:integrated_working_station
  position: 21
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

<GameScene interactive={true} fullWidth={true} zoom="3">
  <Block id="neoecoae:large_integrated_working_station_casing" p:formed="true" p:invisible="true" x="0" y="0" z="0"></Block>
  <Block id="neoecoae:large_integrated_working_station_casing" p:formed="true" p:invisible="true" x="1" y="0" z="0"></Block>
  <Block id="neoecoae:large_integrated_working_station_casing" p:formed="true" p:invisible="true" x="2" y="0" z="0"></Block>
  <Block id="neoecoae:large_integrated_working_station_casing" p:formed="true" p:invisible="true" x="0" y="1" z="0"></Block>
  <Block id="neoecoae:integrated_working_station" p:formed="true" x="1" y="1" z="0"></Block>
  <Block id="neoecoae:large_integrated_working_station_casing" p:formed="true" p:invisible="true" x="2" y="1" z="0"></Block>
  <Block id="neoecoae:large_integrated_working_station_output_hatch" p:formed="true" x="0" y="0" z="1"></Block>
  <Block id="neoecoae:large_integrated_working_station_interface" p:formed="true" x="1" y="0" z="1"></Block>
  <Block id="neoecoae:large_integrated_working_station_input_hatch" p:formed="true" x="2" y="0" z="1"></Block>
  <Block id="neoecoae:large_integrated_working_station_casing" p:formed="true" p:invisible="true" x="0" y="1" z="1"></Block>
  <Block id="neoecoae:large_integrated_working_station_casing" p:formed="true" p:invisible="true" x="1" y="1" z="1"></Block>
  <Block id="neoecoae:large_integrated_working_station_casing" p:formed="true" p:invisible="true" x="2" y="1" z="1"></Block>
</GameScene>

The Large Integrated Working Station expands an [Integrated Working Station](integrated_working_station.md) into a 3×2×2 multiblock. Once formed, it joins the ME network as a pattern provider, processes tens of thousands of recipe operations in parallel and, with an upgrade module, replaces processing machines from other AE add-ons.

The **Upgrade card model** button at the top right of the JEI / EMI multiblock preview cycles through currently registered cards, including addon modules. Left-click advances and right-click goes back. Selecting a card shows its formed appearance and adds the card to the material list; the regular appearance requires no card. Layer and formed-appearance controls remain available separately.

Compared with the single-block station, the large workstation:

- accepts jobs, pulls materials and delivers products through the ME network, with no manual loading;
- runs 256 parallel operations per batch normally, and up to 262,144 once heated;
- can process recipes from Advanced AE, Extended AE, Crystal Science, Lightning Tech and more with the matching upgrade module.

The four upper corner casings accept AE2 connections and direct FE input on their top faces. The two middle positions (workstation controller and smart cooling controller) do not expose top connections. The smart pattern bus still accepts patterns and ME connections. The left-side AE/FE button switches and displays power priority; the machine retains its original top textures.

## Building the structure

<ItemGrid>
  <ItemIcon id="neoecoae:integrated_working_station" />
  <ItemIcon id="neoecoae:large_integrated_working_station_casing" />
  <ItemIcon id="neoecoae:large_integrated_working_station_interface" />
  <ItemIcon id="neoecoae:large_integrated_working_station_input_hatch" />
  <ItemIcon id="neoecoae:large_integrated_working_station_output_hatch" />
</ItemGrid>

You need 1 <ItemLink id="neoecoae:integrated_working_station" /> as the controller, 8 <ItemLink id="neoecoae:large_integrated_working_station_casing" />, 1 <ItemLink id="neoecoae:large_integrated_working_station_interface" />, 1 <ItemLink id="neoecoae:large_integrated_working_station_input_hatch" /> and 1 <ItemLink id="neoecoae:large_integrated_working_station_output_hatch" />. All parts are crafted in the Integrated Working Station; their recipes are listed at the end of this section.

The structure has a front and back row on two layers. Drag the scenes below to rotate them, and hover the colored blocks for details.

**Step 1: lower layer.** Three casings in front. In the back row, viewed from behind the structure, left to right: the **coolant output hatch, smart pattern bus and coolant input hatch**.

<GameScene interactive={true} zoom="3">
  <Block id="neoecoae:large_integrated_working_station_casing" x="0" y="0" z="0"></Block>
  <Block id="neoecoae:large_integrated_working_station_casing" x="1" y="0" z="0"></Block>
  <Block id="neoecoae:large_integrated_working_station_casing" x="2" y="0" z="0"></Block>
  <Block id="neoecoae:large_integrated_working_station_output_hatch" x="0" y="0" z="1"></Block>
  <Block id="neoecoae:large_integrated_working_station_interface" x="1" y="0" z="1"></Block>
  <Block id="neoecoae:large_integrated_working_station_input_hatch" x="2" y="0" z="1"></Block>
  <IsometricCamera yaw="45" pitch="30" />
  <BlockAnnotation x="0" y="0" z="1" color="#ffa726">
    **Coolant output hatch**: on the left when viewed from behind; receives coolant byproducts.
  </BlockAnnotation>
  <BlockAnnotation x="1" y="0" z="1" color="#4fc3f7">
    **Large Integrated Working Station Smart Pattern Bus**: in the middle of the back row; connects to the ME network and holds patterns.
  </BlockAnnotation>
  <BlockAnnotation x="2" y="0" z="1" color="#66bb6a">
    **Coolant input hatch**: on the right when viewed from behind; keep its pipes connected after installing smart cooling.
  </BlockAnnotation>
</GameScene>

**Step 2: upper layer.** Place the Integrated Working Station **in the middle of the upper front row**, facing outward, with one casing on each side and three casings behind it. The middle rear casing, directly behind the controller, can be replaced with a smart cooling controller.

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
  <BlockAnnotation x="1" y="1" z="0" color="#ffee58">
    **Controller**: the Integrated Working Station, in the middle of the upper front row, facing outward.
  </BlockAnnotation>
</GameScene>

A correct structure forms automatically; the casings hide and the whole machine switches to the large workstation model.

Alternatively, place only the controller, open its screen and click **Auto-build Large Integrated Working Station** on the side. If your inventory holds the materials (not needed in Creative) and nothing is in the way, every part is placed at once according to the controller's facing.

### Part recipes

<Row>
  <RecipeFor id="neoecoae:large_integrated_working_station_casing" />
  <RecipeFor id="neoecoae:large_integrated_working_station_interface" />
</Row>

<Row>
  <RecipeFor id="neoecoae:large_integrated_working_station_input_hatch" />
  <RecipeFor id="neoecoae:large_integrated_working_station_output_hatch" />
</Row>

## Connecting to the network and adding patterns

Connect a cable to the **smart pattern bus** and the workstation appears on the ME network as a pattern provider. Insert processing patterns that list every item and fluid input and output of the recipe. The network can read supported patterns and dispatch materials even if the upgrade card is missing or incorrect. Tasks that need a card pause until a compatible one is installed, then resume without a new order.

The workstation's own recipes and compatible recipes appear in JEI / EMI under **Large Integrated Working Station**. The single-block station cannot process these compatible recipes.

The smart pattern bus starts with **4 rows / 36 pattern slots**. Each AE2 **Capacity Card** in the right-hand upgrade slots unlocks one more row, up to 4 cards for **8 rows / 72 slots**. Empty the last row before removing a capacity card. Patterns outside the unlocked capacity in older saves can still be retrieved, but reinstall cards to insert patterns into those rows again.

The viewport shows up to 7 rows and scrolls smoothly with the mouse wheel and draggable scrollbar, clipping partial rows at both edges. Empty the last row before removing a capacity card. Existing patterns outside the currently unlocked capacity remain retrievable when loading older saves; reinstall capacity cards to insert patterns into those rows again.

## Upgrade modules and compatible recipes

The controller screen has one **Upgrade module** slot in the top-right corner. Each module unlocks recipes from one mod:

| Upgrade module | Unlocked recipes |
| --- | --- |
| Blank | None; used as a crafting material for the other modules |
| Advanced AE | Advanced AE Reaction Chamber, including fluid products |
| Extended AE | Extended AE and EAEP crystal assembler recipes |
| Crystal Science | Crystal growth, aggregation, circuit etching, pulverizing and entropy variation |
| Lightning Tech | Overload Processing Factory, Lightning Assembly Chamber, Lightning Simulation Chamber |
| Data Energistics | Data reassembly, charging and pressurizing |
| Applied Generators | Genesis Synthesizer, including fluid products |

A module only exists when its mod is installed. All modules are crafted in the large workstation for 16,384,000 AE each, using the blank module as a base. The workstation's own recipes and compatible recipes without a dedicated module are always available.

<RecipeFor id="neoecoae:integrated_working_station_module_empty" />

An installed module switches the controller lights, screen and pattern bus circuits to that mod's theme color. From left to right below: normal, Advanced AE, Crystal Science and Applied Generators.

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
  <Block id="neoecoae:integrated_working_station" p:formed="true" p:working="true" p:module="appgen" x="13" y="1" z="0"></Block>
  <Block id="neoecoae:large_integrated_working_station_casing" p:formed="true" p:invisible="true" x="14" y="1" z="1"></Block>
  <BlockAnnotation x="1" y="1" z="0" color="#878fa5">Normal (no module or the blank module)</BlockAnnotation>
  <BlockAnnotation x="5" y="1" z="0" color="#b668d0">Advanced AE</BlockAnnotation>
  <BlockAnnotation x="9" y="1" z="0" color="#7dcbe8">Crystal Science</BlockAnnotation>
  <BlockAnnotation x="13" y="1" z="0" color="#f5a23c">Applied Generators</BlockAnnotation>
</GameScene>

- **Any one matching module works.** Identical products from several mods share one JEI / EMI entry with every usable module listed on the right; install any of them. Hover a module to see that route's batch output, processing time and cost. Each route keeps its own minimum batch: if Extended AE makes 4 per batch and Crystal Science 32, the Crystal Science module requires batches of 32.
- **Changing modules keeps your tasks.** The machine changes to the module's theme color without hiding patterns. Tasks that already passed the card check keep their materials and progress and do not repeat the check.
- **Servers can ignore modules.** `largeWorkstationIgnoreUpgradeCards` defaults to `false`. Set it to `true` and reopen the world or restart the server to allow every compatible recipe without a module.

Route-specific rules:

- **Crystal growth** (Crystal Science): each seed produces one matching purified crystal without consuming water; partially grown seeds work too. Each seed pays for its full growth cycle, by default 6,000 AE with a 200-tick source duration shown in JEI / EMI; newly accepted batches actually process in one tick.
- **Lightning** (Lightning Tech): recipes keep their original lightning tier and amount. The workstation pulls lightning from the ME network, so it does not belong in the pattern; missing lightning pauses the batch. High-voltage lightning cannot replace extreme-high-voltage lightning. Cancelling an unfinished crafting job returns lightning already withdrawn.
- **Genesis Synthesizer** (Applied Generators): supports Applied Generators 0.2.x and 0.3.0. Charged ember crystals are consumed only when the recipe lists them.

## Parallelism and temperature

Temperature mode is enabled by default: turn on overclocking and heat the machine to unlock more parallelism.

| Tier | Required temperature | Batch limit |
| --- | ---: | ---: |
| Normal | None | 256 |
| 4 | ≥ 293.15 K (20 °C) | 16,384 |
| 6 | ≥ 323.15 K (50 °C) | 65,536 |
| 9 | ≥ 353.15 K (80 °C) | 262,144 |

Energy is paid per recipe operation actually processed: a batch of 100 operations pays for 100 recipes. Higher tiers process more at once but never reduce total energy.

The tier is read-only and follows the current temperature. **Left-click** the Overclock button to toggle overclocking. Overclocking alone generates no heat; recipes must actually be processing.

The three lower rows of the controller screen show tier and temperature, coolant and actual cooling rate, then overclock status and parallel capacity. Hover for details, including last-second processing heat, preheating, cooling and net change.

**Temperature unit.** The temperature unit button below the power priority button on the left side cycles the display between Kelvin, Celsius, Fahrenheit and Percent; the smart cooling controller panel uses the same unit. The unit only changes your own display, and the temperature mechanic always runs in kelvin. This page gives values in kelvin; Percent shows the position between 273.15 K and the shutdown point of the active difficulty.

**Tier up.** New batches use the highest temperature-ready tier. Available parallelism is filled from ready tasks in the same crafting job with the same recipe and identical per-craft inputs and outputs. Fully owned, unstarted tasks for other recipes may be skipped and retain their positions in the queue. Before crossing another recipe, a simulation checks whether current AE, buffered FE and network FE can pay the enlarged next processing step; otherwise the runnable smaller batch is retained. Scanning stops at another crafting job, progressed or downgraded work, blocked output or missing compatibility inputs; later compatibility inputs are never acquired ahead of another recipe. Any portion that does not fit stays on its original task. Refilling works in temperature and coolant modes, preserving paid work, fractional progress and remaining input/output ledgers across save/reload without charging twice.

**Tier down.** If temperature falls below a batch's threshold, its remaining work continues in portions of at most 256 operations, with no reheating and no double charge. Once overclocking is on and temperature returns to the original threshold, the original parallelism is restored automatically.

## Heating and preheating

Temperature runs in kelvin from **273.15 K to 373.15 K** (0–100 °C) and limits sustained overclocking. Successfully paid recipe progress with overclocking enabled counts as one working tick; multiple batches or processing calls within the same server tick generate heat only once. Continuous processing generates `0.65 + 3.35 × ((373.15 − temperature) / 100)²` K/s, scaled by actual working ticks, **independently of batch size, multiplied patterns, recipe duration or maximum parallel capacity**. New batches still process in one tick, and small batches no longer generate negligible heat at high capacities. Normal batches below the first threshold can also warm up an overclocked machine. **Heating starts quickly and slows as temperature rises.** Disabled overclocking, idle, failed payment, missing inputs and blocked output generate no processing heat; progress already paid before saving never generates heat again.

Approximate times at 20 TPS with overclocked processing every tick and no cooling:

| Range | Time |
| --- | ---: |
| 273.15 K → 293.15 K | ~6 s |
| 293.15 K → 323.15 K | ~15 s |
| 323.15 K → 353.15 K | ~29 s |
| 353.15 K → 373.15 K | ~29 s |

**Electric preheating.** **Right-click** the Overclock button to start or stop preheating. At full power it costs 1,000 AE/t and heats twice as fast as full-load processing; a weaker supply slows it proportionally. Preheating stops at the next threshold (293.15 / 323.15 / 353.15 K) until you right-click again, and also stops once processing advances. Reaching 293.15 / 323.15 / 353.15 K from 273.15 K takes about 3 / 10 / 25 seconds of preheating in total.

**Natural cooling.** Without overclocked processing or preheating, temperature falls by 0.1 K per second down to 273.15 K.

## Cooling

Reaching 373.15 K overheats the machine, so sustained full load needs active cooling. Coolant enters through the **coolant input hatch** and byproducts go to the **coolant output hatch**; each holds 1,024,000 mB.

With **Active Cooling** enabled on the controller screen, the machine consumes 100 mB of coolant per tick (2 B per second). Active cooling is independent of overclocking: even while idle it keeps consuming and cooling while temperature is above 273.15 K and coolant is available.

| Coolant | Cooling per second | Byproduct |
| --- | ---: | --- |
| Water | 0.1 points | Steam with Mekanism installed; otherwise none |
| Sodium | 0.3 points | Superheated sodium (Mekanism) |
| Cryotheum Solution | 0.6 points | None |

Stronger coolant removes more heat, which can also push temperature below a tier threshold:

Stronger coolant can lower temperature. At 353.15 K, continuous overclocked processing adds **0.784 K/s**; Cryotheum Solution removes 0.6 K/s, leaving a net gain of **0.184 K/s**. Continuous processing with Cryotheum takes about **4 minutes 10 seconds** to go from 353.15 K to 373.15 K. Working for only half the ticks generates about **0.392 K/s** of processing heat, with additional natural cooling during idle ticks, so the same coolant can lower temperature. Small batches processed every tick still use the continuous processing heat rate. Falling below the highest-tier requirement switches the existing task to 256-craft portions, while new batches follow the current temperature band.

With manual control, aim to keep temperature within the tier you need and below 373.15 K. For automatic regulation, use the smart cooling controller below.

Cooling does nothing, and consumes nothing, while coolant is missing or the output hatch is full. Keep the output hatch drained when using a coolant with byproducts.

## Overheating and recovery

At **373.15 K**, the machine locks: processing stops, no new jobs are accepted and preheating turns off. Accepted materials and progress are kept.

The only way out is forced cooling with **Cryotheum Solution**:

1. Keep Active Cooling enabled.
2. Supply Cryotheum Solution continuously and keep the output hatch clear.
3. Cool without interruption for **15 seconds**, using 30,000 mB.

Temperature then drops to 273.15 K and the lock clears; hover the information button on the right of the controller screen to watch progress. Existing high-tier tasks resume in 256-operation portions and regain their parallelism once reheated to their original tier.

Recovery must be **uninterrupted**. Disabling cooling, running out of coolant, a blocked output, breaking the structure or reloading resets the timer to 373.15 K. Water, sodium, other coolants, toggling overclocking or simply waiting cannot clear the lock.

## Smart cooling controller

The <ItemLink id="neoecoae:large_integrated_working_station_smart_cooling_module" /> replaces the upper casing directly behind the workstation controller. The lower coolant input hatch stays in place, and the formed model shows the cooling controller at the rear:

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
  <BlockAnnotation x="1" y="1" z="1" color="#66bb6a">
    **Smart cooling controller**: directly behind the workstation controller; right-click to set the target temperature. The lower input hatch keeps its pipe connection.
  </BlockAnnotation>
</GameScene>

Replace the upper rear middle casing with a **Large Integrated Working Station Smart Cooling Controller**, directly behind the workstation controller. Keep the coolant input hatch in its original position. Right-click to set a target temperature from 273.15 to 372.15 K (default 348.15 K, i.e. 75 °C; the input field and ±1 / ±10 step buttons use your selected display unit) and mark coolant in the slot at the top right of the buffer card. Right-click with a fluid container or drag from JEI/EMI; left-click with an empty cursor to clear. Marking consumes no fluid. Both settings are saved. The module only extracts the marked fluid from the same ME network, without choosing or switching tiers automatically. Every **200 ticks (10 seconds)**, it replenishes the deficit up to its **16,384,000 mB** capacity without scanning network stock. Byproducts still go to the output hatch. The ordinary inlet feeds the controller buffer: while a coolant is marked it accepts that type, and with no mark it can run on coolant supplied directly by pipes.

The panel has no player inventory. Hold a fluid container in your main hand before opening the module, then right-click the marker slot; the container is not consumed. A container already on the cursor takes precedence.

Changing or clearing the mark returns the old fluid to ME on the next refill attempt. Rejected or partially accepted returns stay in the buffer; the new type is only extracted after all old fluid has been returned. An empty mark never extracts fluid. Older saves retain real stock but require the player to set a mark explicitly.

The module automatically heats, cools and holds its target, **including while idle, paused or waiting for processed outputs**. At a target of 353.15 K, it gradually heats below the target and cools above it, then compensates for processing heat and natural cooling to remain at 353.15 K. Change the target at any time; it replaces the manual preheat and cooling switches while installed. Overheating still requires uninterrupted cryotheum recovery before returning to the target. Manually mark cryotheum for recovery; the module never overrides your selection.

Each successfully regulated tick costs a fixed **100,000 AE**, including holding and idle operation. Module heating is included; recipe energy is separate, and the operating cost is charged at most once per tick. Coolant circulation consumes at least **300 mB/t**, three times an ordinary hatch, and increases as needed to remove processing heat. Byproducts scale with the actual fluid consumed. Missing power or coolant, or blocked coolant outputs, pauses active regulation without freezing natural temperature changes; regulation resumes when resources return. Existing stock remains usable while ME is offline; refills resume on the normal interval after reconnection. Disabling temperature mechanics disables target regulation and retains coolant mode at 300 mB per tick of actual overclocked progress.

Craft the smart cooling controller in the Large Integrated Working Station using 12 ingredient types and 512 buckets of Cryotheum Solution. See JEI/EMI for the full ingredient list.

## Thermal difficulty: MEDIUM, EASY and NONE

The server option `largeWorkstationThermalDifficulty` selects the temperature rules, `NONE`, `EASY` or `MEDIUM`, and defaults to **MEDIUM**; `NONE` turns the temperature mechanic off, as described in the next section. Reopen the world or restart the server after changing it. The heating, cooling, overheating and smart cooling figures elsewhere on this page are the **EASY** rules; MEDIUM differs as follows:

| | EASY | MEDIUM (default) |
|---|---|---|
| Overheat shutdown | 373.15 K (100 °C) | **398.15 K (125 °C)** |
| Active cooling | Fixed: water / sodium / cryotheum remove 0.1 / 0.3 / 0.6 K/s | Scales with temperature: rate = fixed rate × (temperature − 273.15) / 85, equal to EASY at 358.15 K and faster when hotter |
| Overheat penalty | None | Above **358.15 K (85 °C)** the machine enters the overheat zone |
| Smart cooling | Flat 100000 AE/t, at least 300 mB/t | Billed by the heat it removes, see below |
| Processing heat | Any work heats at full load, regardless of craft count | **Linear in crafts**: load = crafts worked this tick ÷ 291,271, at most 100%; a full 9-tier batch of 262,144 crafts heats at 90% and 256 crafts barely heat |

**Overheat zone.** As the temperature rises from 358.15 K towards 398.15 K, three penalties grow:

- **Energy**: recipe AE and FE costs are multiplied by `e^(7413 × (1/358.15 − 1/temperature))` — about ×2.3 at 100 °C, ×3.7 at 109 °C and ×8 at 125 °C. FE is taken from the original ledger, multiplied and rounded up.
- **Speed**: falls linearly to 40% at the shutdown point; skipped ticks neither advance nor generate processing heat.
- **Parallel limit**: falls with the energy multiplier to the power of −2/3 (`parallel = energy multiplier^(−2/3)`) in 5% steps. It drops fastest just above 85 °C and flattens out, reaching 25% at the shutdown point (262,144 down to 65,536 on tier 9); the lowest share while running is 30%. It only affects newly accepted and refilled work, never shrinking a running batch.

Processing heat in the overheat zone also ripples irregularly with temperature. The ripple only changes the temperature, never the energy bill. Combined with cooling that grows with temperature, manually cooled machines settle at different equilibrium points: the same load and coolant may settle somewhere completely different depending on the starting temperature, and crossing certain temperatures can push the machine to a much hotter equilibrium or into shutdown. The workstation temperature card shows the current energy multiplier, speed and parallel share.

**Smart cooling on MEDIUM.** Holding or heating consumes no coolant. Cooling uses `300 × heat to remove ÷ cooling per 100 mB at the current temperature` mB, so targets closer to 273.15 K and heavier loads cost more; operating power is `100000 AE × (coolant used ÷ 300)²`. Module heating is billed at the manual preheat price. Targets inside the overheat zone still incur the overheat penalties on recipes.

## Disabling temperature: coolant mode

Set `largeWorkstationThermalDifficulty` to `NONE` and reopen the world or restart the server to use **coolant mode**: no heating, no overheating, and the batch limit comes directly from the coolant.

| Coolant | Batch limit |
| --- | ---: |
| None, or overclocking and active cooling not both enabled | 256 |
| Water | 16,384 |
| Sodium | 65,536 |
| Cryotheum Solution | 262,144 |

Both **Overclock** and **Active Cooling** must be on. An overclocked batch consumes 100 mB of coolant per processing tick that actually advances (300 mB with the smart cooling controller); idle, unpowered and paused machines consume none. Insufficient coolant, a coolant tier below the batch's requirement or blocked byproducts pause the batch without losing materials or progress. Higher-tier coolant can keep lower-tier batches running.

Switching modes never discards accepted batches. Saved temperature and overheat state are kept while disabled and checked again when temperature mode returns, so an overheated machine still needs Cryotheum recovery.

## Processing time and energy

- **Processing time.** Newly accepted batches currently process in **one tick**. Parallelism determines simultaneous operations, and total per-craft costs stay unchanged. JEI / EMI retain the converted source-recipe duration as a reference rather than the workstation's actual runtime; the source duration's 200-tick cap and integration-specific timing references do not limit new batches. Multiplied patterns scale materials and costs proportionally; new batches still process in one tick. Waiting for output space does not charge processing energy; energy or cooling shortages preserve progress. Previously accepted tasks retain their recorded duration, costs and paid progress without being repriced during processing.
- **Power priority.** The left-side AE/FE button switches between AE first with FE fallback and FE first with AE fallback. AE comes from the ME grid; FE enters directly through the four top sockets, or from ME storage with Applied Flux installed. Shortfalls use AE2's current conversion settings. Switching never changes accepted recipe prices or paid progress.
- **Advanced AE Reaction Chamber** routes use AE or FE according to the selected priority. Recipes with two independent energy costs still pay the sum of both.
- Preheating and smart regulation follow the same priority. Energy never substitutes for lightning or other additional resources.

JEI / EMI list energy, processing time and any additional requirements below each recipe; FE recipes show FE when Applied Flux is installed and equivalent AE otherwise.

## Troubleshooting

| Symptom | Cause and fix |
| --- | --- |
| Blocks are placed but the structure doesn't form | Check that the controller is in the middle of the upper front row and that the lower back row reads "output hatch, smart pattern bus, input hatch" from behind; or use auto-build |
| Overclocking is on but capacity is still 256 | Temperature is below 293.15 K; let recipes run or right-click Overclock to preheat |
| A task only uses 256 after cooling down | Temporary portion mode; it recovers once overclocked and back at its original threshold |
| Temperature keeps rising with cooling on | Heating exceeds cooling; use a stronger coolant or check the coolant level and output hatch |
| With Cryotheum, temperature keeps falling and drops a tier | Cooling exceeds heating; use a weaker coolant or the smart cooling controller |
| A task reports a missing or incorrect upgrade card | Install a card supported by the recipe. If the pattern is missing from the network, check that the structure is formed and the pattern's materials, outputs and batch size match a supported recipe. |
| Overheat recovery doesn't advance or resets | Supply real Cryotheum Solution with Active Cooling on and a clear output hatch, without interruptions or reloads |
