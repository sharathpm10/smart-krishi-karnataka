package com.smartkrishi.admin;

import com.smartkrishi.audit.AuditService;
import com.smartkrishi.config.SecurityProperties;
import com.smartkrishi.user.Role;
import com.smartkrishi.user.User;
import com.smartkrishi.user.UserRepository;
import com.smartkrishi.user.UserStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Creates the FIRST admin account at startup, from ADMIN_PHONE and ADMIN_PASSWORD in .env.
 * There is no built-in default admin password: if these are not set, no admin is created.
 * If the phone already exists, nothing is changed.
 */
@Component
public class AdminBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrap.class);

    private final SecurityProperties props;
    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final AuditService audit;

    public AdminBootstrap(SecurityProperties props, UserRepository users, PasswordEncoder passwordEncoder, AuditService audit) {
        this.props = props;
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.audit = audit;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        String phone = props.adminPhone();
        String password = props.adminPassword();
        if (phone == null || phone.isBlank() || password == null || password.isBlank()) {
            log.info("ADMIN_PHONE / ADMIN_PASSWORD not set: no admin account created at startup.");
            return;
        }
        if (!phone.matches("^[6-9][0-9]{9}$")) {
            log.warn("ADMIN_PHONE must be a 10-digit Indian mobile number. Admin not created.");
            return;
        }
        if (password.length() < 10) {
            log.warn("ADMIN_PASSWORD must be at least 10 characters. Admin not created.");
            return;
        }
        if (users.existsByPhone(phone)) {
            return;
        }
        String name = props.adminName() == null || props.adminName().isBlank() ? "Administrator" : props.adminName();
        User admin = users.save(new User(name, phone, null, passwordEncoder.encode(password),
                Role.ADMIN, UserStatus.ACTIVE, "en", null));
        audit.log(admin.getId(), AuditService.ADMIN_CREATED, "USER", admin.getId(), "created from .env at startup", null);
        log.info("Admin account created for phone ending {}.", phone.substring(8));
    }
}
