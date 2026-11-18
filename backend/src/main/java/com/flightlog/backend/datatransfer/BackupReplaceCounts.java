package com.flightlog.backend.datatransfer;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(requiredProperties = {"existing", "incoming"})
public record BackupReplaceCounts(int existing, int incoming) {
}
