package com.nasrotech.exposphere.repositories;

import com.nasrotech.exposphere.entities.EnquiryHistoryEntry;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EnquiryHistoryRepository extends JpaRepository<EnquiryHistoryEntry, Long> {

    List<EnquiryHistoryEntry> findByEnquiryIdOrderByOccurredAtDescIdDesc(Long enquiryId);
}
