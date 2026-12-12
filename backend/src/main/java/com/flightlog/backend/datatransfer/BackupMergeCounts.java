package com.flightlog.backend.datatransfer;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(requiredProperties = {"create", "update", "noOp"})
public record BackupMergeCounts(int create, int update, int noOp) {
}
