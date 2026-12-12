package com.flightlog.backend.datatransfer;

import java.util.Map;

record BackupMergePlan(Map<String, BackupMergeCounts> counts, boolean currentUserChanged) {
}
