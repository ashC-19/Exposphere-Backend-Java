package com.nasrotech.exposphere.repositories;

import com.nasrotech.exposphere.entities.EnquiryNote;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EnquiryNoteRepository extends JpaRepository<EnquiryNote, Long> {

    List<EnquiryNote> findByEnquiryIdOrderByCreatedOnDescIdDesc(Long enquiryId);
}
