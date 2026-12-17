package com.nasrotech.exposphere.service;

import com.nasrotech.exposphere.models.ContentModels.AdminProjectSummary;
import com.nasrotech.exposphere.models.ContentModels.AdminProjectView;
import com.nasrotech.exposphere.models.ContentModels.PreviewLink;
import com.nasrotech.exposphere.models.ContentModels.ProjectInput;
import java.util.List;
import org.springframework.data.domain.Page;

/** Projects for staff (5.2): working copy, approval workflow, live version, order and preview links. */
public interface ProjectService {

    Page<AdminProjectSummary> list(String status, String category, Boolean featured, String query, int page, int size);

    AdminProjectView get(Long id);

    AdminProjectView create(ProjectInput input);

    AdminProjectView update(Long id, ProjectInput input);

    AdminProjectView act(Long id, String action, Long version);

    void delete(Long id);

    void reorder(List<Long> ids);

    PreviewLink previewLink(Long id);
}
