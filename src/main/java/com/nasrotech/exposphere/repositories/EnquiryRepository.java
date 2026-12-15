package com.nasrotech.exposphere.repositories;

import com.nasrotech.exposphere.entities.Enquiry;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface EnquiryRepository extends JpaRepository<Enquiry, Long> {

    boolean existsByReference(String reference);

    Optional<Enquiry> findByIdempotencyKey(UUID idempotencyKey);

    /** Records that the internal notification email was sent (3.4). Bookkeeping only: modified_on is left for staff edits. */
    @Transactional
    @Modifying
    @Query("update Enquiry e set e.notifiedAt = :at where e.id = :id")
    int markNotified(@Param("id") Long id, @Param("at") Instant at);

    /** Records that the acknowledgement email was sent (3.4). */
    @Transactional
    @Modifying
    @Query("update Enquiry e set e.acknowledgedAt = :at where e.id = :id")
    int markAcknowledged(@Param("id") Long id, @Param("at") Instant at);
}
