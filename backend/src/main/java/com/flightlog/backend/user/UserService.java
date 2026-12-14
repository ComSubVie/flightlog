package com.flightlog.backend.user;

import com.flightlog.backend.audit.AuditService;
import com.flightlog.backend.common.engagement.EntityType;
import com.flightlog.backend.common.web.ApiException;
import com.flightlog.backend.common.web.PageParameters;
import com.flightlog.backend.common.web.PageResponse;
import com.flightlog.backend.security.AccessPolicy;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserService {
    private final UserAccountRepository userRepository;
    private final AccessPolicy accessPolicy;
    private final AuditService auditService;
    private final UserAccountUpdater accountUpdater;
    private final UserAccountDeleter accountDeleter;

    public UserService(UserAccountRepository userRepository, AccessPolicy accessPolicy, AuditService auditService,
            UserAccountUpdater accountUpdater, UserAccountDeleter accountDeleter) {
        this.userRepository = userRepository;
        this.accessPolicy = accessPolicy;
        this.auditService = auditService;
        this.accountUpdater = accountUpdater;
        this.accountDeleter = accountDeleter;
    }

    @Transactional(readOnly = true)
    @PreAuthorize("hasRole('ADMIN')")
    public PageResponse<UserResponse> list(int page, int size) {
        Pageable pageable = PageParameters.pageable(page, size);
        return PageResponse.from(userRepository.findAll(pageable), UserResponse::from);
    }

    @Transactional
    @PreAuthorize("hasRole('ADMIN')")
    public UserResponse changeRole(Long id, RoleChangeRequest request) {
        UserAccount user = userRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("User not found"));
        UserAccount actor = accessPolicy.currentUser();
        if (user.getRole() == UserRole.ADMIN && request.role() != UserRole.ADMIN
                && userRepository.countByRole(UserRole.ADMIN) == 1 && actor.getId().equals(user.getId())) {
            throw ApiException.conflict("The last administrator cannot demote themselves");
        }
        UserRole previousRole = user.getRole();
        user.setRole(request.role());
        user.invalidateSessions();
        auditService.record(EntityType.USER, id, "ROLE_CHANGED", previousRole + " to " + request.role());
        return UserResponse.from(user);
    }

    @Transactional
    @PreAuthorize("hasRole('ADMIN')")
    public UserResponse update(Long id, UserUpdateRequest request) {
        return accountUpdater.update(id, request);
    }

    @Transactional
    @PreAuthorize("hasRole('ADMIN')")
    public void delete(Long id) {
        accountDeleter.delete(id);
    }
}