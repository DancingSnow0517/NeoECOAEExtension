package cn.dancingsnow.neoecoae.grid.storage.infinite.persist;

import cn.dancingsnow.neoecoae.grid.storage.persistence.StorageAmounts;

/** Compatibility name for the shared server-thread quantity table. */
final class InfiniteStorageAmounts extends StorageAmounts {
    InfiniteStorageAmounts() { enableChangeLog(CHANGE_LOG_CAPACITY); }
}
