package com.smartkrishi.analytics;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Map;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Analytics and CSV reports. Admin URLs are protected by the /api/admin/** rule; the "my" URLs
 * use /api/farmer/** or /api/buyer/**, so the URL rules allow only that role.
 */
@RestController
public class AnalyticsController {

    private final AnalyticsService analytics;
    private final ReportService reports;

    public AnalyticsController(AnalyticsService analytics, ReportService reports) {
        this.analytics = analytics;
        this.reports = reports;
    }

    @GetMapping("/api/admin/analytics")
    public Map<String, Object> admin(@RequestParam(defaultValue = "30") int days) {
        return analytics.admin(clamp(days));
    }

    @GetMapping({"/api/farmer/analytics", "/api/buyer/analytics"})
    public Map<String, Object> mine(@RequestParam(defaultValue = "90") int days) {
        return analytics.mine(clamp(days));
    }

    @GetMapping("/api/transport/analytics")
    public Map<String, Object> transporter(@RequestParam(defaultValue = "90") int days) {
        return analytics.transporter(clamp(days));
    }

    @GetMapping("/api/admin/reports/orders.csv")
    public ResponseEntity<byte[]> adminOrders(@RequestParam(defaultValue = "30") int days) {
        return csv("orders-last-" + clamp(days) + "-days", reports.allOrders(clamp(days)));
    }

    @GetMapping("/api/admin/reports/prices.csv")
    public ResponseEntity<byte[]> adminPrices(@RequestParam(defaultValue = "30") int days) {
        return csv("prices-last-" + clamp(days) + "-days", reports.prices(clamp(days)));
    }

    @GetMapping("/api/admin/reports/users.csv")
    public ResponseEntity<byte[]> adminUsers() {
        return csv("users", reports.users());
    }

    @GetMapping({"/api/farmer/reports/orders.csv", "/api/buyer/reports/orders.csv"})
    public ResponseEntity<byte[]> myOrders(@RequestParam(defaultValue = "365") int days) {
        return csv("my-orders-last-" + clamp(days) + "-days", reports.myOrders(clamp(days)));
    }

    static int clamp(int days) {
        return Math.max(1, Math.min(days, 365));
    }

    private static ResponseEntity<byte[]> csv(String name, String body) {
        String file = "smart-krishi-" + name + "-" + LocalDate.now(AnalyticsService.INDIA) + ".csv";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + file + "\"")
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(body.getBytes(StandardCharsets.UTF_8));
    }
}
