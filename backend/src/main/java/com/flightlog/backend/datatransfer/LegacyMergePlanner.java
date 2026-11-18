package com.flightlog.backend.datatransfer;

import com.flightlog.backend.dev.DevSeedData;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
public class LegacyMergePlanner {
    private final LegacyMergeValidator validator;
    private final LegacyMergeCountsCalculator countsCalculator;
    private final LegacyMergeApplier applier;
    private final LegacyBackupReplacementService replacementService;

    public LegacyMergePlanner(LegacyMergeValidator validator, LegacyMergeCountsCalculator countsCalculator,
            LegacyMergeApplier applier, LegacyBackupReplacementService replacementService) {
        this.validator = validator;
        this.countsCalculator = countsCalculator;
        this.applier = applier;
        this.replacementService = replacementService;
    }

    public Map<String, LegacyMergeCounts> count(DevSeedData data, LegacyMergeState.Snapshot state) {
        validator.validate(data, state);
        return countsCalculator.plan(data, state).counts();
    }

    public LegacyMergeImportResponse apply(DevSeedData data, LegacyMergeState.Snapshot state) {
        validator.validate(data, state);
        LegacyMergePlan plan = countsCalculator.plan(data, state);
        boolean reauthenticate = applier.apply(data, LegacyMergeRows.from(state), plan);
        return new LegacyMergeImportResponse(plan.counts(), reauthenticate);
    }

    LegacyMergePreviewResponse previewReplacement(DevSeedData data, byte[] originalBytes) {
        return replacementService.preview(data, originalBytes);
    }

    LegacyMergeImportResponse importReplacement(DevSeedData data, byte[] originalBytes,
            String previewToken, Boolean confirmReplace) {
        return replacementService.importFile(data, originalBytes, previewToken, confirmReplace);
    }
}
