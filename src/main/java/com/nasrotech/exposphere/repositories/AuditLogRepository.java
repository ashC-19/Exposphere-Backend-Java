package com.nasrotech.exposphere.repositories;

import com.nasrotech.exposphere.entities.AuditLogEntry;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AuditLogRepository extends JpaRepository<AuditLogEntry, Long> {
}
