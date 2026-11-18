package com.flightlog.backend.datatransfer;

import com.flightlog.backend.common.engagement.EntityType;

/**
 * A caller-supplied stable identity for a retained historical target, indexed by its typed source reference.
 */
record BackupRetainedTargetSnapshot(EntityType type, Long sourceId, String stableKey) {
}
