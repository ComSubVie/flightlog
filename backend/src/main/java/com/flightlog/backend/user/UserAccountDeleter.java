package com.flightlog.backend.user;

import com.flightlog.backend.audit.AuditService;
import com.flightlog.backend.common.engagement.EntityType;
import com.flightlog.backend.common.web.ApiException;
import com.flightlog.backend.pilot.PilotRepository;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class UserAccountDeleter {
    private final UserAccountRepository userRepository;
    private final AuditService auditService;
    private final PilotRepository pilotRepository;
    private final UserHistoryRetainer historyRetainer;

    UserAccountDeleter(UserAccountRepository userRepository, AuditService auditService,
            PilotRepository pilotRepository, UserHistoryRetainer historyRetainer) {
        this.userRepository = userRepository;
        this.auditService = auditService;
        this.pilotRepository = pilotRepository;
        this.historyRetainer = historyRetainer;
    }

    @Transactional
    void delete(Long id) {
        UserAccount user = userRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("User not found"));
        requireNotLastAdministrator(user);
        String transferKey = user.getTransferKey();
        pilotRepository.findManagedByManagerId(user.getId()).forEach(pilot ->
                pilot.getManagers().removeIf(manager -> manager.getId().equals(user.getId())));
        historyRetainer.retain(user);
        userRepository.delete(user);
        auditService.recordRetained(EntityType.USER, id, "USER_DELETED", "Account deleted", transferKey);
    }

    private void requireNotLastAdministrator(UserAccount user) {
        if (user.getRole() != UserRole.ADMIN) {
            return;
        }
        List<UserAccount> admins = userRepository.findAllAdminsForUpdate();
        if (admins.size() <= 1) {
            throw ApiException.conflict("The last administrator cannot be deleted");
        }
    }
}
