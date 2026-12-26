package cn.dancingsnow.neoecoae.multiblock;

/**
 * Lifecycle state of a controller-owned {@link MultiblockInstance}.
 */
public enum MultiblockLifecycleState {
    /** Not formed; no member blocks are claimed. */
    UNFORMED,
    /** All member chunks are loaded and structure validation succeeded. */
    FORMED,
    /** Previously formed, paused because one or more member chunks unloaded (claims preserved, no teardown). */
    HIBERNATED
}
