package com.smartkrishi.notify;

import com.smartkrishi.auth.CurrentUser;
import com.smartkrishi.notify.AlertService.AlertDto;
import com.smartkrishi.notify.AlertService.AlertRequest;
import com.smartkrishi.notify.NotificationService.NotificationList;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Any logged-in user: their own notifications and price alerts. */
@RestController
@RequestMapping("/api")
public class NotificationController {

    private final NotificationService notifications;
    private final AlertService alerts;

    public NotificationController(NotificationService notifications, AlertService alerts) {
        this.notifications = notifications;
        this.alerts = alerts;
    }

    @GetMapping("/notifications")
    public NotificationList list(@RequestParam(defaultValue = "30") int limit) {
        return notifications.list(CurrentUser.id(), limit);
    }

    @GetMapping("/notifications/unread-count")
    public Map<String, Long> unread() {
        return Map.of("unread", notifications.unreadCount(CurrentUser.id()));
    }

    @PostMapping("/notifications/{id}/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void read(@PathVariable long id) {
        notifications.markRead(CurrentUser.id(), id);
    }

    @PostMapping("/notifications/read-all")
    public Map<String, Integer> readAll() {
        return Map.of("marked", notifications.markAllRead(CurrentUser.id()));
    }

    @GetMapping("/alerts")
    public List<AlertDto> myAlerts() {
        return alerts.mine(CurrentUser.id());
    }

    @PostMapping("/alerts")
    @ResponseStatus(HttpStatus.CREATED)
    public AlertDto create(@RequestBody AlertRequest req) {
        return alerts.create(CurrentUser.id(), req);
    }

    @DeleteMapping("/alerts/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable long id) {
        alerts.delete(CurrentUser.id(), id);
    }
}
