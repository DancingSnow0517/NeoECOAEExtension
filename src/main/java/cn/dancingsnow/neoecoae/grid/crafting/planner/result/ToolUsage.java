package cn.dancingsnow.neoecoae.grid.crafting.planner.result;

import cn.dancingsnow.neoecoae.grid.crafting.amount.PlannerAmount;

/** Physical tools reserved, logical uses required, and uses not covered by the plan. */
public record ToolUsage(PlannerAmount held, PlannerAmount uses, PlannerAmount missingUses) {
    public ToolUsage plus(ToolUsage other) {
        return new ToolUsage(
                held.add(other.held), uses.add(other.uses), missingUses.add(other.missingUses));
    }
}
