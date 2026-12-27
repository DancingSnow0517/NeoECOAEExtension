---
navigation:
  title: Crafting Controller Walkthrough
  icon: neoecoae:crafting_system_l9
  parent: neoecoae_intro/crafting_system.md
---

# Crafting Controller Walkthrough

Get to know the controller through the real interface, turn on overclocking and check the cooling.
Screenshots show a formed F9 host with 5 FX workers.
Counts, capacities and processing times are examples; use your own interface as the reference.

Read [ECO Crafting System](crafting_system.md) first, or use the [Multiblock Auto Builder](multiblock_builder.md).

## Interface Overview

![Crafting controller interface, with six main regions marked](../screenshots/crafting/overview.png)

1. **Worker layout**: each column is one physical FX.
   The upper and lower markers correspond to FT cores; outputs can be viewed while a task is running.
2. **Control switches**: cooling on the left, overclocking on the right.
   A blue upper half means the switch is on.
3. **Queue**: craft count, batch capacity and utilization.
   Hover to read complete numbers.
4. **Parallel**: FT capacity, FX batch limit and overflow ratio.<br>
   Hover to view processing time and effective overclock.
5. **Power and fluids**: power use, cooling point buffer and cooling products.
   The coolant gauge shows the buffer, while the hot fluid gauge shows the fluid in the output hatch.
6. **Status summary**: active FX, FT capacity and coolant tier.
   Exchange modules and the network multiplier are also shown here.

`FX 0 / 5` means all 5 physical workers are idle.
Before a task is requested, a queue utilization of 0% is normal.

## Step 1: Make a Pattern Reach a Task

1. Confirm the multiblock is formed and the interface shows the actual workers.
2. Connect the <ItemLink id="neoecoae:crafting_interface" /> to the ME network and make sure it has power.
3. Insert a crafting pattern into the <ItemLink id="neoecoae:crafting_pattern_bus" />.
4. Request the matching craft from an ME terminal.

The ECO crafting controller executes patterns, while the crafting CPU schedules the jobs.
Once ordinary operation works, increase the batch size and speed.

## Step 2: Enable the Right Overclock Switch

![The right overclock switch is on, the left active cooling switch is off](../screenshots/crafting/overclock.png)

Click the **overclock** switch on the right so its upper half turns blue.
In the screenshot the left cooling switch is still off.

The example host's batch capacity rises from **160** to **2560**.
The calculation: 5 FX × 32 base crafts × the F9 multiplier of 16.
There are still 5 physical FX. The F4 and F6 multipliers are 4 and 8.

Check the power supply after enabling it. Overclocking increases power use.
Active cooling can eliminate the extra power cost of overclocking.

## Step 3: Enable the Left Active Cooling Switch

![Both left active cooling and right overclocking are on](../screenshots/crafting/active-cooling.png)

Click the **cooling** switch on the left so both switches turn blue.
Feed coolant into the <ItemLink id="neoecoae:input_hatch" />.
Leave drain space for the <ItemLink id="neoecoae:output_hatch" />.

![Cooling point buffer, hot fluid and the current coolant tier](../screenshots/crafting/coolant.png)

The summary reads **water / OC limit 2**, meaning it supports at most 2 overclock levels.

The coolant gauge shows the already-converted cooling point buffer.
It does not show the remaining fluid in the input hatch; open the input hatch to check that.

This example has Mekanism installed, so converting water produces steam.
The steam is shown on the "hot fluid" gauge.
For the products of other coolants, see the cooling recipes in JEI.

## Step 4: Hover to See the Real Effective Speed

![The parallel region tooltip shows 4t processing time and overclock 2 / 9](../screenshots/crafting/effective-overclock.png)

Move the mouse over the **parallel** region to view processing time and overclock.

This example shows **4t processing time, overclock 2 / 9**.
The structure supports 9 levels in theory, while water limits the effective level to 2.
Ordinary finite mode works at whatever level is currently effective.

Sodium supports up to 6 levels, and Cryotheum Solution supports up to 9.
When changing coolant, first stop the old supply and empty the input hatch.
Let ordinary crafting consume the old cooling point buffer before supplying the new fluid.
New fluid does not directly overwrite the old fluid in the buffer.

## Step 5: Request a Craft and Watch the Queue and FX

After requesting a task from an ME terminal, watch the worker outputs.
The **active FX / total FX** display on the right shows how the workers are being used.

The queue count represents the number of crafts currently being carried.
Large numbers are abbreviated; hover to read the complete number.
When processing is fast, the queue and active FX can drop back to 0 quickly.

If no task ever arrives, check the following in order:

- Whether the pattern is loaded into the bus and whether the ME network is connected.
- Whether the materials are complete, the CPU is available and the power supply is sufficient.

See [ECO Computation System](computation_system.md) for how to use the CPU.

## Operating States

### The Output Hatch Is Full

![The hot fluid tooltip shows steam 16k / 16k mB](../screenshots/crafting/output-full.png)

In this example the "hot fluid" gauge is full, showing **steam 16k / 16k mB**.

A cooling recipe with a product cannot keep converting, so cooling points cannot be replenished.
Drain the steam from the output hatch first, then check whether replenishment resumes.
Existing buffer can still be consumed, so not every task stops immediately.

### Coolant Missing or Tier Too Low

Check the remaining fluid in the input hatch, the coolant name and the **OC limit**.
Hover over the parallel region to compare effective and theoretical overclock.
When higher speed is needed, switch to a higher-tier coolant.

### Exchange or Virtual Crafting Is Not Active

First check the exchange module and multiplier summary on the right.
Then hover over the blue **information button** at the upper right to check which conditions are missing.
For the complete requirements see [F9 network exchange and virtual crafting](crafting_system.md).
