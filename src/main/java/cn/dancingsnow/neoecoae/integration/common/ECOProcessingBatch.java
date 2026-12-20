package cn.dancingsnow.neoecoae.integration.common;

import appeng.api.crafting.IPatternDetails;
import appeng.api.stacks.KeyCounter;

/** ECO owns materialization and settlement. Both calls receive a single copy of the inputs. */
public interface ECOProcessingBatch {
    long inspect(IPatternDetails pattern, KeyCounter[] inputs, long requested);

    /** Returns unaccepted copies. A thrown exception leaves ownership indeterminate. */
    long submit(IPatternDetails pattern, KeyCounter[] inputs, long copies);
}
