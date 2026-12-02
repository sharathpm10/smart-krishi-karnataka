package com.smartkrishi.admin;

import com.smartkrishi.audit.AuditLog;
import com.smartkrishi.audit.AuditLogRepository;
import com.smartkrishi.audit.AuditService;
import com.smartkrishi.notify.NotificationService;
import com.smartkrishi.auth.AuthDtos.UserDto;
import com.smartkrishi.auth.CurrentUser;
import com.smartkrishi.auth.UserMapper;
import com.smartkrishi.common.ApiException;
import com.smartkrishi.user.Role;
import com.smartkrishi.user.User;
import com.smartkrishi.user.UserRepository;
import com.smartkrishi.user.UserStatus;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Admin-only endpoints. SecurityConfig restricts /api/admin/** to the ADMIN role. */
@RestController
@RequestMapping("/api/admin")
public class AdminController {

    public record Summary(Map<Role, Long> usersByRole, long pendingVerification, long suspended, long failedLoginsTotal) {
    }

    public record StatusChangeRequest(
            @NotNull(message = "REQUIRED") UserStatus status,
            @Size(max = 255, message = "TOO_LONG") String note) {
    }

    public record AuditEntry(Long id, Long userId, String action, String targetType, Long targetId,
                             String details, String ipAddress, Instant createdAt) {
        static AuditEntry from(AuditLog a) {
            return new AuditEntry(a.getId(), a.getUserId(), a.getAction(), a.getTargetType(), a.getTargetId(),
                    a.getDetails(), a.getIpAddress(), a.getCreatedAt());
        }
    }

    private final UserRepository users;
    private final AuditLogRepository auditLogs;
    private final AuditService audit;
    private final NotificationService notifications;

    public AdminController(UserRepository users, AuditLogRepository auditLogs, AuditService audit,
                           NotificationService notifications) {
        this.notifications = notifications;
        this.users = users;
        this.auditLogs = auditLogs;
        this.audit = audit;
    }

    @GetMapping("/summary")
    public Summary summary() {
        Map<Role, Long> byRole = new EnumMap<>(Role.class);
        for (Role r : Role.values()) {
            byRole.put(r, users.countByRole(r));
        }
        return new Summary(byRole, users.countByStatus(UserStatus.PENDING_VERIFICATION),
                users.countByStatus(UserStatus.SUSPENDED), auditLogs.countByAction(AuditService.LOGIN_FAILED));
    }

    @GetMapping("/users")
    @Transactional(readOnly = true)
    public List<UserDto> listUsers(@RequestParam(required = false) Role role,
                                   @RequestParam(required = false) UserStatus status) {
        return users.search(role, status).stream().map(UserMapper::toDto).toList();
    }

    /** Verify (ACTIVE), reject, suspend or re-activate a Farmer, Buyer or Transport account. */
    @PatchMapping("/users/{id}/status")
    @Transactional
    public UserDto changeStatus(@PathVariable Long id, @Valid @RequestBody StatusChangeRequest req, HttpServletRequest http) {
        User target = users.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "User not found"));
        if (target.getRole() == Role.ADMIN) {
            throw new ApiException(HttpStatus.FORBIDDEN, "CANNOT_CHANGE_ADMIN", "Admin accounts cannot be changed here");
        }
        if (req.status() == UserStatus.PENDING_VERIFICATION) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "STATUS_NOT_ALLOWED", "Choose ACTIVE, SUSPENDED or REJECTED");
        }
        UserStatus old = target.getStatus();
        target.changeStatus(req.status(), req.note() == null || req.note().isBlank() ? null : req.note().trim());
        audit.log(CurrentUser.id(), AuditService.USER_STATUS_CHANGED, "USER", target.getId(),
                old + " -> " + req.status(), http);
        if (old != req.status() && req.status() == UserStatus.ACTIVE) {
            // suspended or rejected users cannot log in, so only "you are verified" is worth telling
            notifications.notify(target.getId(), NotificationService.ACCOUNT_ACTIVE, NotificationService.Details.none());
        }
        return UserMapper.toDto(target);
    }

    @GetMapping("/audit-logs")
    public List<AuditEntry> recentAuditLogs() {
        return auditLogs.findTop50ByOrderByCreatedAtDesc().stream().map(AuditEntry::from).toList();
    }
}
