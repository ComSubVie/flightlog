package com.flightlog.backend.battery;

import com.flightlog.backend.common.web.ApiException;
import com.flightlog.backend.security.AccessPolicy;
import com.flightlog.backend.user.UserAccount;
import java.io.IOException;
import java.util.List;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class BatteryImportService {
    public static final long MAX_FILE_BYTES = 64L * 1024 * 1024;
    private static final String FILE_LIMIT_MESSAGE = "File must not exceed 64 MiB";
    private final BatteryImportParser parser;
    private final BatteryImportPlanner planner;
    private final BatteryImportTokenBinding tokenBinding;
    private final AccessPolicy accessPolicy;
    private final BatteryHealthRecalculator healthRecalculator;

    public BatteryImportService(BatteryImportParser parser, BatteryImportPlanner planner,
            BatteryImportTokenBinding tokenBinding, AccessPolicy accessPolicy,
            BatteryHealthRecalculator healthRecalculator) {
        this.parser = parser;
        this.planner = planner;
        this.tokenBinding = tokenBinding;
        this.accessPolicy = accessPolicy;
        this.healthRecalculator = healthRecalculator;
    }

    @Transactional(readOnly = true, isolation = Isolation.SERIALIZABLE)
    @PreAuthorize("hasAnyRole('ADMIN', 'PILOT')")
    public BatteryImportPreviewResponse preview(MultipartFile file, String format, List<Long> defaultPilotIds,
            String assignmentsRaw) {
        byte[] bytes = readFile(file);
        BatteryImportRequest request = BatteryImportPreviewQuery.createRequest(format, defaultPilotIds,
                assignmentsRaw, null);
        BatteryTransferDocument document = parser.parse(bytes, request.format());
        BatteryImportParser.validateAssignmentKeys(document, request.assignments());
        UserAccount actor = requireActor();
        var plan = planner.plan(document, request, actor);
        String token = tokenBinding.create(bytes, request, actor);
        return BatteryImportPreviewResponse.from(token, plan);
    }

    @Transactional(isolation = Isolation.SERIALIZABLE)
    @PreAuthorize("hasAnyRole('ADMIN', 'PILOT')")
    public BatteryImportResponse importBatteries(MultipartFile file, String format, List<Long> defaultPilotIds,
            String assignmentsRaw, String previewToken) {
        require(previewToken != null, "previewToken is required");
        byte[] bytes = readFile(file);
        BatteryImportRequest request = BatteryImportPreviewQuery.createRequest(format, defaultPilotIds,
                assignmentsRaw, previewToken);
        UserAccount actor = requireActor();
        boolean missingSelectedPilot = planner.hasMissingSelectedPilot(request);
        if (missingSelectedPilot) {
            tokenBinding.verify(bytes, request, actor);
        }
        BatteryTransferDocument document = parseForCommit(bytes, request);
        BatteryImportParser.validateAssignmentKeys(document, request.assignments());
        var plan = planner.plan(document, request, actor);
        if (!missingSelectedPilot) {
            tokenBinding.verify(bytes, request, actor);
        }
        planner.apply(plan);
        healthRecalculator.recalculateChangedImports(plan);
        return new BatteryImportResponse(plan.counts());
    }

    private BatteryTransferDocument parseForCommit(byte[] bytes, BatteryImportRequest request) {
        try {
            return parser.parse(bytes, request.format());
        } catch (ApiException exception) {
            if (tokenBinding.hasPreviewTokenShape(request.previewToken())) {
                tokenBinding.verify(bytes, request, requireActor());
            }
            throw exception;
        }
    }

    private byte[] readFile(MultipartFile file) {
        if (file == null || file.getSize() > MAX_FILE_BYTES) {
            throw ApiException.badRequest(FILE_LIMIT_MESSAGE);
        }
        try {
            byte[] bytes = file.getBytes();
            require(bytes.length <= MAX_FILE_BYTES, FILE_LIMIT_MESSAGE);
            return bytes;
        } catch (IOException exception) {
            throw ApiException.badRequest("Battery import file could not be read");
        }
    }

    private UserAccount requireActor() {
        UserAccount actor = accessPolicy.currentUser();
        if (actor == null) {
            throw new AccessDeniedException("Authentication is required");
        }
        return actor;
    }

    private void require(boolean valid, String message) {
        if (!valid) {
            throw ApiException.badRequest(message);
        }
    }
}
