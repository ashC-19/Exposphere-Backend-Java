package com.nasrotech.exposphere.service;

import com.nasrotech.exposphere.models.HealthStatus;

/** Reports whether the application is able to serve requests. */
public interface HealthService {

    HealthStatus currentStatus();
}
