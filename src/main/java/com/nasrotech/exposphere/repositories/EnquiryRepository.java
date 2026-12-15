package com.nasrotech.exposphere.repositories;

import com.nasrotech.exposphere.entities.Enquiry;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EnquiryRepository extends JpaRepository<Enquiry, Long> {

    boolean existsByReference(String reference);
}
