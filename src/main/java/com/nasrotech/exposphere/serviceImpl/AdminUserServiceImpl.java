package com.nasrotech.exposphere.serviceImpl;

import com.nasrotech.exposphere.entities.AdminUser;
import com.nasrotech.exposphere.enums.AdminRole;
import com.nasrotech.exposphere.enums.AuditAction;
import com.nasrotech.exposphere.enums.ErrorCode;
import com.nasrotech.exposphere.exceptions.BusinessException;
import com.nasrotech.exposphere.exceptions.ConflictException;
import com.nasrotech.exposphere.exceptions.FieldValidationException;
import com.nasrotech.exposphere.exceptions.ResourceNotFoundException;
import com.nasrotech.exposphere.models.AdminUserCreate;
import com.nasrotech.exposphere.models.AdminUserUpdate;
import com.nasrotech.exposphere.models.AdminUserView;
import com.nasrotech.exposphere.models.CreatedUser;
import com.nasrotech.exposphere.models.TemporaryPassword;
import com.nasrotech.exposphere.repositories.AdminUserRepository;
import com.nasrotech.exposphere.security.TemporaryPasswords;
import com.nasrotech.exposphere.service.AdminUserService;
import com.nasrotech.exposphere.service.AuditService;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Staff accounts (4.2). Temporary passwords are returned once and never stored in plain text or logged. Open
 * sessions pick up role and enabled changes on their next request (AdminSessionFilter, 4.1).
 */
@Service
@RequiredArgsConstructor
public class AdminUserServiceImpl implements AdminUserService {

    private static final Logger log = LoggerFactory.getLogger(AdminUserServiceImpl.class);
    private static final String EMAIL = "^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$";
    private static final String TARGET = "ADMIN_USER";

    private final AdminUserRepository users;
    private final PasswordEncoder encoder;
    private final AuditService audit;

    @Override
    @Transactional(readOnly = true)
    public List<AdminUserView> list() {
        return users.findAllByOrderByDisplayNameAscIdAsc().stream().map(AdminUserView::of).toList();
    }

    @Override
    @Transactional
    public CreatedUser create(AdminUserCreate request) {
        Map<String, String> errors = new LinkedHashMap<>();
        String email = request == null || request.email() == null ? ""
                : request.email().strip().toLowerCase(Locale.ROOT);
        if (email.length() > 254 || !email.matches(EMAIL)) {
            errors.put("email", "Enter a valid email address.");
        }
        String name = request == null ? null : name(request.displayName(), errors);
        AdminRole role = role(request == null ? null : request.role(), true, errors);
        if (!errors.isEmpty()) {
            throw new FieldValidationException(errors);
        }
        if (users.existsByEmailIgnoreCase(email)) {
            throw new ConflictException(ErrorCode.DUPLICATE_RESOURCE, "An account with this email already exists.");
        }
        String temporary = TemporaryPasswords.generate();
        AdminUser user = new AdminUser();
        user.setEmail(email);
        user.setDisplayName(name);
        user.setRole(role);
        user.setPasswordHash(encoder.encode(temporary));
        user.setMustChangePassword(true);
        users.saveAndFlush(user);
        audit.record(AuditAction.USER_CREATED, TARGET, String.valueOf(user.getId()), "role " + role);
        log.info("Account created (user {}, {})", user.getId(), role);
        return new CreatedUser(AdminUserView.of(user), temporary);
    }

    @Override
    @Transactional
    public AdminUserView update(Long actorId, Long userId, AdminUserUpdate request) {
        Map<String, String> errors = new LinkedHashMap<>();
        if (request == null || request.version() == null) {
            errors.put("version", "Reload the list and try again.");
        }
        String name = request == null || request.displayName() == null ? null : name(request.displayName(), errors);
        AdminRole role = role(request == null ? null : request.role(), false, errors);
        if (!errors.isEmpty()) {
            throw new FieldValidationException(errors);
        }
        AdminUser user = users.findById(userId).orElseThrow(() -> new ResourceNotFoundException("User not found"));
        if (user.getVersion() != request.version()) {
            throw new ConflictException(ErrorCode.CONCURRENT_CHANGE,
                    "Someone else changed this account. Reload the list and try again.");
        }
        boolean disabling = Boolean.FALSE.equals(request.enabled()) && user.isEnabled();
        boolean demoting = role != null && role != AdminRole.ADMIN && user.getRole() == AdminRole.ADMIN;
        if ((disabling || demoting) && user.getId().equals(actorId)) {
            throw new BusinessException(ErrorCode.BUSINESS_RULE, "You cannot disable or demote your own account.");
        }
        if ((disabling || demoting) && user.getRole() == AdminRole.ADMIN && user.isEnabled()
                && users.countByRoleAndEnabledTrue(AdminRole.ADMIN) <= 1) {
            throw new BusinessException(ErrorCode.BUSINESS_RULE, "At least one active ADMIN must remain.");
        }
        String ref = String.valueOf(user.getId());
        if (name != null && !name.equals(user.getDisplayName())) {
            user.setDisplayName(name);
            audit.record(AuditAction.USER_UPDATED, TARGET, ref, "display name");
        }
        if (role != null && role != user.getRole()) {
            audit.record(AuditAction.USER_ROLE_CHANGED, TARGET, ref, user.getRole() + " -> " + role);
            user.setRole(role);
        }
        if (request.enabled() != null && request.enabled() != user.isEnabled()) {
            user.setEnabled(request.enabled());
            if (request.enabled()) {
                user.setFailedAttempts(0);
                user.setLockedUntil(null);
            }
            audit.record(request.enabled() ? AuditAction.USER_ENABLED : AuditAction.USER_DISABLED, TARGET, ref, null);
        }
        users.saveAndFlush(user);
        log.info("Account updated (user {})", user.getId());
        return AdminUserView.of(user);
    }

    @Override
    @Transactional
    public TemporaryPassword resetPassword(Long actorId, Long userId) {
        AdminUser user = users.findById(userId).orElseThrow(() -> new ResourceNotFoundException("User not found"));
        if (user.getId().equals(actorId)) {
            throw new BusinessException(ErrorCode.BUSINESS_RULE,
                    "Use Change password to change your own password.");
        }
        String temporary = TemporaryPasswords.generate();
        user.setPasswordHash(encoder.encode(temporary));
        user.setMustChangePassword(true);
        user.setFailedAttempts(0);
        user.setLockedUntil(null);
        users.saveAndFlush(user);
        audit.record(AuditAction.USER_PASSWORD_RESET, TARGET, String.valueOf(user.getId()), null);
        log.info("Temporary password issued (user {})", user.getId());
        return new TemporaryPassword(temporary);
    }

    private static String name(String value, Map<String, String> errors) {
        String name = value == null ? "" : value.strip();
        if (name.isEmpty() || name.length() > 100) {
            errors.put("displayName", "Enter a name of up to 100 characters.");
            return null;
        }
        return name;
    }

    private static AdminRole role(String value, boolean required, Map<String, String> errors) {
        if (value == null) {
            if (required) {
                errors.put("role", "Choose ADMIN or STAFF.");
            }
            return null;
        }
        try {
            return AdminRole.valueOf(value);
        } catch (IllegalArgumentException e) {
            errors.put("role", "Choose ADMIN or STAFF.");
            return null;
        }
    }
}
