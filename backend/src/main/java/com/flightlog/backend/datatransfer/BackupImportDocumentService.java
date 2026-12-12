package com.flightlog.backend.datatransfer;

import com.flightlog.backend.common.web.ApiException;
import java.io.IOException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class BackupImportDocumentService {
    private static final long MAX_FILE_BYTES = 64L * 1024 * 1024;
    private final BackupImportDocumentWorkflow workflow;

    public BackupImportDocumentService(BackupImportDocumentWorkflow workflow) {
        this.workflow = workflow;
    }

    @Transactional(readOnly = true, isolation = Isolation.SERIALIZABLE)
    @PreAuthorize("hasRole('ADMIN')")
    public BackupMergePreviewResponse preview(MultipartFile file, String mode) {
        requireMode(mode);
        return workflow.preview(readFile(file), mode);
    }

    @Transactional
    @PreAuthorize("hasRole('ADMIN')")
    public BackupMergeImportResponse importDocument(MultipartFile file, String mode, String previewToken,
            Boolean confirmReplace) {
        requireMode(mode);
        return workflow.importDocument(readFile(file), mode, previewToken, Boolean.TRUE.equals(confirmReplace));
    }

    private void requireMode(String mode) {
        if (!"merge".equals(mode) && !"replace".equals(mode)) {
            throw ApiException.badRequest("Mode must be merge or replace");
        }
    }

    private byte[] readFile(MultipartFile file) {
        if (file == null || file.getSize() > MAX_FILE_BYTES) {
            throw ApiException.badRequest("File must not exceed 64 MiB");
        }
        try {
            byte[] bytes = file.getBytes();
            if (bytes.length > MAX_FILE_BYTES) {
                throw ApiException.badRequest("File must not exceed 64 MiB");
            }
            return bytes;
        } catch (IOException exception) {
            throw ApiException.badRequest("Backup file could not be read");
        }
    }
}
