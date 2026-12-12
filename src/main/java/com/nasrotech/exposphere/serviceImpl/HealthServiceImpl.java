package com.nasrotech.exposphere.serviceImpl;

import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import com.nasrotech.exposphere.models.HealthStatus;
import com.nasrotech.exposphere.service.HealthService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * The application is UP when it can answer this call and the database answers {@code SELECT 1}
 * (query timeout 2 s, connection timeout 5 s, see application.properties).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class HealthServiceImpl implements HealthService {

    private final JdbcTemplate jdbcTemplate;

    @Override
    public HealthStatus currentStatus() {
        try {
            jdbcTemplate.queryForObject("SELECT 1", Integer.class);
            return new HealthStatus(HealthStatus.UP, HealthStatus.UP);
        } catch (DataAccessException ex) {
            // Only the exception type is logged: driver messages can contain host names and user names.
            log.warn("Database health check failed: {}", ex.getClass().getSimpleName());
            return new HealthStatus(HealthStatus.DOWN, HealthStatus.DOWN);
        }
    }
}
