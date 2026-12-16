package com.nasrotech.exposphere.security;

import com.nasrotech.exposphere.entities.AdminUser;
import com.nasrotech.exposphere.enums.AdminRole;
import com.nasrotech.exposphere.enums.AuditAction;
import com.nasrotech.exposphere.repositories.AdminUserRepository;
import com.nasrotech.exposphere.service.AuditService;
import java.io.PrintStream;
import java.time.Clock;
import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * One-off command that creates a staff account, typically the first ADMIN (Q-4.1-4). The password is typed into the
 * terminal (not shown) or, for scripted test accounts, read from standard input; never from a file or an argument.
 * <pre>java -jar exposphere-backend.jar create-admin --email=... --name="..." [--role=ADMIN|STAFF] [--password-stdin]</pre>
 */
@Component
public class CreateAdminCommand {

    public static final String NAME = "create-admin";
    static final String ACTOR = "system:create-admin";
    static final String USAGE = "Usage: create-admin --email=<address> --name=\"<display name>\" "
            + "[--role=ADMIN|STAFF] [--password-stdin]";
    private static final String EMAIL = "^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$";

    private final AdminUserRepository users;
    private final PasswordEncoder encoder;
    private final PasswordPolicy policy;
    private final AuditService audit;
    private final Clock clock;

    public CreateAdminCommand(AdminUserRepository users, PasswordEncoder encoder, PasswordPolicy policy,
            AuditService audit, Clock clock) {
        this.users = users;
        this.encoder = encoder;
        this.policy = policy;
        this.audit = audit;
        this.clock = clock;
    }

    /** Returns the process exit code: 0 created, 1 refused. */
    public int run(String[] args, PasswordInput input, PrintStream out) {
        String email = option(args, "email").map(v -> v.trim().toLowerCase(Locale.ROOT)).orElse(null);
        String name = option(args, "name").map(String::trim).orElse(null);
        String roleText = option(args, "role").orElse("ADMIN").trim().toUpperCase(Locale.ROOT);

        if (email == null || email.length() > 254 || !email.matches(EMAIL)) {
            return fail(out, "Give a valid email address with --email=.", true);
        }
        if (name == null || name.isEmpty() || name.length() > 100) {
            return fail(out, "Give a display name (1 to 100 characters) with --name=.", true);
        }
        AdminRole role;
        try {
            role = AdminRole.valueOf(roleText);
        } catch (IllegalArgumentException e) {
            return fail(out, "--role must be ADMIN or STAFF.", true);
        }
        if (users.findByEmailIgnoreCase(email).isPresent()) {
            return fail(out, "An account with this email already exists.", false);
        }

        char[] password;
        try {
            password = input.read("Password for the new account (not shown): ");
        } catch (IllegalStateException e) {
            return fail(out, e.getMessage(), false);
        }
        if (password == null) {
            return fail(out, "No password could be read. Run this command in a terminal, or pass --password-stdin.",
                    false);
        }
        try {
            String text = new String(password);
            Optional<String> problem = policy.problem(text, email);
            if (problem.isPresent()) {
                return fail(out, problem.get(), false);
            }
            AdminUser user = new AdminUser();
            user.setEmail(email);
            user.setDisplayName(name);
            user.setRole(role);
            user.setPasswordHash(encoder.encode(text));
            user.setPasswordChangedAt(clock.instant());
            user.setCreatedBy(ACTOR);
            users.saveAndFlush(user);
            audit.recordAs(null, ACTOR, AuditAction.USER_CREATED, "USER", String.valueOf(user.getId()),
                    "role " + role.name());
            out.println("Created " + role.name() + " account for " + email + " (id " + user.getId()
                    + "). Sign in at the admin app.");
            return 0;
        } finally {
            Arrays.fill(password, '\0');
        }
    }

    private static int fail(PrintStream out, String message, boolean usage) {
        out.println("Error: " + message);
        if (usage) {
            out.println(USAGE);
        }
        return 1;
    }

    private static Optional<String> option(String[] args, String name) {
        String prefix = "--" + name + "=";
        return Arrays.stream(args).filter(a -> a.startsWith(prefix)).map(a -> a.substring(prefix.length()))
                .findFirst();
    }
}
