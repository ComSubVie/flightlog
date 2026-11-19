package com.flightlog.backend.datatransfer;

import com.flightlog.backend.common.engagement.EntityType;

/** A stable identity retained by history together with its original typed numeric reference. */
record BackupRetainedTargetSnapshot(EntityType type, Long sourceId, String stableKey) {
}
