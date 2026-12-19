package com.flightlog.backend.battery;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.ArrayList;
import java.util.List;

@Schema(requiredProperties = {"previewToken", "counts", "batteries"})
public record BatteryImportPreviewResponse(String previewToken, BatteryImportCounts counts,
        List<BatteryPreview> batteries) {
    static BatteryImportPreviewResponse from(String token, BatteryImportPlan plan) {
        List<BatteryPreview> batteries = new ArrayList<>();
        for (BatteryImportPlan.PlannedBattery item : plan.batteries()) {
            List<BatteryPilotResponse> existingPilots = item.existingPilots().stream()
                    .map(BatteryPilotResponse::from).toList();
            batteries.add(new BatteryPreview(item.incoming().key(), item.incoming().name(),
                    action(item.existing() == null, item.noOp()), existingPilots));
        }
        return new BatteryImportPreviewResponse(token, plan.counts(), batteries);
    }

    private static String action(boolean created, boolean noOp) {
        if (created) {
            return "create";
        }
        return noOp ? "noOp" : "update";
    }

    @Schema(name = "BatteryImportPreviewBattery",
            requiredProperties = {"key", "name", "action", "existingPilots"})
    public record BatteryPreview(String key, String name,
            @Schema(allowableValues = {"create", "update", "noOp"}) String action,
            List<BatteryPilotResponse> existingPilots) {
    }
}
