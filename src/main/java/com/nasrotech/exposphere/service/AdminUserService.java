package com.nasrotech.exposphere.service;

import com.nasrotech.exposphere.models.AdminUserCreate;
import com.nasrotech.exposphere.models.AdminUserUpdate;
import com.nasrotech.exposphere.models.AdminUserView;
import com.nasrotech.exposphere.models.CreatedUser;
import com.nasrotech.exposphere.models.TemporaryPassword;
import java.util.List;

/** Staff accounts, managed by an ADMIN (4.2, Q-4.1-4). At least one active ADMIN always remains. */
public interface AdminUserService {

    List<AdminUserView> list();

    CreatedUser create(AdminUserCreate request);

    AdminUserView update(Long actorId, Long userId, AdminUserUpdate request);

    TemporaryPassword resetPassword(Long actorId, Long userId);
}
