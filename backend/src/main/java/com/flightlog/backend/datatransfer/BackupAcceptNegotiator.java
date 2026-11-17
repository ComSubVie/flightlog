package com.flightlog.backend.datatransfer;

import java.util.List;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;

@Component
class BackupAcceptNegotiator {
    boolean acceptsJson(String acceptHeader) {
        if (acceptHeader == null || acceptHeader.isBlank()) {
            return true;
        }
        try {
            return acceptsJson(MediaType.parseMediaTypes(acceptHeader));
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }

    private boolean acceptsJson(List<MediaType> acceptedTypes) {
        int bestSpecificity = -1;
        double bestQuality = -1;
        for (MediaType accepted : acceptedTypes) {
            if (!accepted.isCompatibleWith(MediaType.APPLICATION_JSON)) {
                continue;
            }
            if (isPreferred(accepted, bestSpecificity, bestQuality)) {
                bestSpecificity = specificity(accepted);
                bestQuality = accepted.getQualityValue();
            }
        }
        return bestSpecificity >= 0 && bestQuality > 0;
    }

    private boolean isPreferred(MediaType accepted, int bestSpecificity, double bestQuality) {
        int specificity = specificity(accepted);
        return specificity > bestSpecificity
                || specificity == bestSpecificity && accepted.getQualityValue() > bestQuality;
    }

    private int specificity(MediaType mediaType) {
        return (mediaType.isWildcardType() ? 0 : 1) + (mediaType.isWildcardSubtype() ? 0 : 1);
    }
}
