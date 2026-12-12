package com.nasrotech.exposphere.serviceImpl;

import org.springframework.stereotype.Service;

import com.nasrotech.exposphere.models.HealthStatus;
import com.nasrotech.exposphere.service.HealthService;

/**
 * The application is UP whenever it can answer this call.
 * Database status is added in sub-module 1.3, once PostgreSQL is connected.
 */
@Service
public class HealthServiceImpl implements HealthService {

    @Override
    public HealthStatus currentStatus() {
        return new HealthStatus(HealthStatus.UP);
    }
}
