package com.flightlog.backend.savedview;

import com.flightlog.backend.common.web.ApiException;
import com.flightlog.backend.common.web.PageParameters;
import com.flightlog.backend.common.web.PageResponse;
import com.flightlog.backend.security.AccessPolicy;
import java.util.Map;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SavedViewService {
    private static final String NAME_BLANK = "Name must not be blank";
    private static final String NAME_TOO_LONG = "Name must be 80 characters or fewer";
    private static final String NOT_FOUND = "Saved view not found";
    private static final String DUPLICATE = "A saved view with this name already exists";
    private static final String PARSE_ERROR = "Request could not be parsed";
    private static final String VALIDATION_ERROR = "Request validation failed";
    private final SavedViewRepository savedViewRepository;
    private final AccessPolicy accessPolicy;

    public SavedViewService(SavedViewRepository savedViewRepository, AccessPolicy accessPolicy) {
        this.savedViewRepository = savedViewRepository;
        this.accessPolicy = accessPolicy;
    }

    @Transactional(readOnly = true)
    @PreAuthorize("isAuthenticated()")
    public PageResponse<SavedViewResponse> list(String kind, int page, int size) {
        Pageable pageable = PageParameters.pageable(page, size);
        SavedViewKind filter = parseKind(kind);
        Long userId = accessPolicy.currentUser().getId();
        var results = savedViewRepository.searchForUser(userId, filter, pageable);
        return PageResponse.from(results, this::response);
    }

    @Transactional
    @PreAuthorize("isAuthenticated()")
    public SavedViewResponse create(SavedViewRequest request) {
        if (request.kind() == null) {
            throw ApiException.badRequest(VALIDATION_ERROR, "kind", "must not be null");
        }
        String name = normalizeName(request.name());
        Map<String, String> filters = SavedViewFilters.normalize(request.kind(), request.filters());
        Long userId = accessPolicy.currentUser().getId();
        if (savedViewRepository.countDuplicateName(userId, request.kind(), name) > 0) {
            throw ApiException.conflict(DUPLICATE);
        }
        SavedView saved = savedViewRepository.save(new SavedView(userId, request.kind(), name,
                SavedViewFilters.serialize(filters)));
        return response(saved);
    }

    @Transactional
    @PreAuthorize("isAuthenticated()")
    public void delete(Long id) {
        Long userId = accessPolicy.currentUser().getId();
        SavedView savedView = savedViewRepository.findById(id)
                .filter(view -> view.getUserId().equals(userId))
                .orElseThrow(() -> ApiException.notFound(NOT_FOUND));
        savedViewRepository.delete(savedView);
    }

    private static SavedViewKind parseKind(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return SavedViewKind.valueOf(raw);
        } catch (IllegalArgumentException exception) {
            throw ApiException.badRequest(PARSE_ERROR);
        }
    }

    private static String normalizeName(String raw) {
        if (raw == null || raw.isBlank()) {
            throw ApiException.badRequest(NAME_BLANK, "name", NAME_BLANK);
        }
        String trimmed = raw.trim();
        if (trimmed.length() > SavedViewFilters.NAME_MAX_LENGTH) {
            throw ApiException.badRequest(NAME_TOO_LONG, "name", NAME_TOO_LONG);
        }
        return trimmed;
    }

    private SavedViewResponse response(SavedView savedView) {
        return new SavedViewResponse(savedView.getId(), savedView.getKind(), savedView.getName(),
                SavedViewFilters.deserialize(savedView.getFilters()));
    }
}
