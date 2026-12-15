package com.nasrotech.exposphere.repositories;

import com.nasrotech.exposphere.entities.Enquiry;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EnquiryRepository extends JpaRepository<Enquiry, Long> {

    boolean existsByReference(String reference);

    Optional<Enquiry> findByIdempotencyKey(UUID idempotencyKey);
}
