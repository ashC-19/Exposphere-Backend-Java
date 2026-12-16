package com.nasrotech.exposphere.repositories;

import com.nasrotech.exposphere.entities.AdminUser;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AdminUserRepository extends JpaRepository<AdminUser, Long> {

    /** Emails are unique ignoring case (index on lower(email)). */
    Optional<AdminUser> findByEmailIgnoreCase(String email);
}
