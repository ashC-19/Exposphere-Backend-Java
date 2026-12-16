package com.nasrotech.exposphere.serviceImpl;

import com.nasrotech.exposphere.config.CorrelationIdFilter;
import com.nasrotech.exposphere.entities.AuditLogEntry;
import com.nasrotech.exposphere.enums.AuditAction;
import com.nasrotech.exposphere.repositories.AuditLogRepository;
import com.nasrotech.exposphere.security.AdminPrincipal;
import com.nasrotech.exposphere.service.AuditService;
import java.time.Clock;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AuditServiceImpl implements AuditService {

    private final AuditLogRepository repository;
    private final Clock clock;

    @Override
    public void record(AuditAction action, String targetType, String targetRef, String detail) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof AdminPrincipal principal) {
            recordAs(principal.id(), principal.email(), action, targetType, targetRef, detail);
        } else {
            recordAs(null, "system", action, targetType, targetRef, detail);
        }
    }

    @Override
    public void recordAs(Long actorUserId, String actorLabel, AuditAction action, String targetType,
            String targetRef, String detail) {
        AuditLogEntry entry = new AuditLogEntry();
        entry.setOccurredAt(clock.instant());
        entry.setActorUserId(actorUserId);
        entry.setActorLabel(actorLabel);
        entry.setAction(action);
        entry.setTargetType(targetType);
        entry.setTargetRef(targetRef);
        entry.setDetail(detail);
        entry.setCorrelationId(CorrelationIdFilter.currentId());
        repository.save(entry);
    }
}
