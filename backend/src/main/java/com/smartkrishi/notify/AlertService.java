package com.smartkrishi.notify;

import com.smartkrishi.common.ApiException;
import com.smartkrishi.notify.NotificationService.Details;
import java.math.BigDecimal;
import java.sql.Date;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Price alerts: "tell me when the modal price of ragi at Mandya APMC goes above Rs 3,800".
 * They are checked every time the admin uploads prices. Only prices from the last
 * {@value #RECENT_DAYS} days count, so uploading old history does not fire alerts.
 * An alert fires at most once for each price day.
 */
@Service
public class AlertService {

    public static final int MAX_ALERTS_PER_USER = 10;
    public static final int RECENT_DAYS = 3;
    static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");

    public record AlertRequest(long cropId, Long marketId, String direction, BigDecimal thresholdPrice) {
    }

    public record AlertDto(long id, long cropId, String cropNameEn, String cropNameKn, Long marketId,
                           String marketNameEn, String marketNameKn, String direction, BigDecimal thresholdPrice,
                           String lastTriggeredOn, String createdAt) {
    }

    private final JdbcTemplate jdbc;
    private final NotificationService notifications;

    public AlertService(JdbcTemplate jdbc, NotificationService notifications) {
        this.jdbc = jdbc;
        this.notifications = notifications;
    }

    @Transactional(readOnly = true)
    public List<AlertDto> mine(long userId) {
        return jdbc.query("""
                SELECT a.*, c.name_en AS crop_en, c.name_kn AS crop_kn, m.name_en AS market_en, m.name_kn AS market_kn
                FROM price_alerts a
                JOIN crops c ON c.id = a.crop_id
                LEFT JOIN markets m ON m.id = a.market_id
                WHERE a.user_id = ? AND a.active = TRUE
                ORDER BY a.id DESC
                """, (rs, i) -> {
            long m = rs.getLong("market_id");
            Long marketId = rs.wasNull() ? null : m;
            Date last = rs.getDate("last_triggered_on");
            return new AlertDto(rs.getLong("id"), rs.getLong("crop_id"), rs.getString("crop_en"),
                    rs.getString("crop_kn"), marketId, rs.getString("market_en"), rs.getString("market_kn"),
                    rs.getString("direction"), rs.getBigDecimal("threshold_price"),
                    last == null ? null : last.toLocalDate().toString(),
                    rs.getTimestamp("created_at").toInstant().toString());
        }, userId);
    }

    @Transactional
    public AlertDto create(long userId, AlertRequest req) {
        if (!"ABOVE".equals(req.direction()) && !"BELOW".equals(req.direction())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "DIRECTION_INVALID", "Choose ABOVE or BELOW");
        }
        if (req.thresholdPrice() == null || req.thresholdPrice().signum() <= 0
                || req.thresholdPrice().compareTo(BigDecimal.valueOf(1_000_000)) > 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PRICE_INVALID", "Enter a price between 1 and 10,00,000");
        }
        if (count("SELECT COUNT(*) FROM crops WHERE id = ?", req.cropId()) == 0) {
            throw new ApiException(HttpStatus.NOT_FOUND, "CROP_NOT_FOUND", "Crop not found");
        }
        if (req.marketId() != null && count("SELECT COUNT(*) FROM markets WHERE id = ?", req.marketId()) == 0) {
            throw new ApiException(HttpStatus.NOT_FOUND, "MARKET_NOT_FOUND", "Market not found");
        }
        if (count("SELECT COUNT(*) FROM price_alerts WHERE user_id = ? AND active = TRUE", userId) >= MAX_ALERTS_PER_USER) {
            throw new ApiException(HttpStatus.CONFLICT, "TOO_MANY_ALERTS",
                    "You can have up to " + MAX_ALERTS_PER_USER + " alerts; delete one first");
        }
        jdbc.update("""
                INSERT INTO price_alerts (user_id, crop_id, market_id, direction, threshold_price) VALUES (?, ?, ?, ?, ?)
                """, userId, req.cropId(), req.marketId(), req.direction(), req.thresholdPrice());
        return mine(userId).get(0);
    }

    /** Only the owner can delete; another user's alert id gives "not found". */
    @Transactional
    public void delete(long userId, long alertId) {
        int n = jdbc.update("UPDATE price_alerts SET active = FALSE WHERE id = ? AND user_id = ? AND active = TRUE",
                alertId, userId);
        if (n == 0) {
            throw new ApiException(HttpStatus.NOT_FOUND, "ALERT_NOT_FOUND", "Alert not found");
        }
    }

    /**
     * Called after a price upload. For each active alert, looks at the prices of this upload for
     * its crop (and market), from the last few days, and fires on the newest price day that crosses
     * the line (the highest price for ABOVE, the lowest for BELOW). Returns how many alerts fired.
     */
    @Transactional
    public int checkBatch(long batchId) {
        LocalDate since = LocalDate.now(INDIA).minusDays(RECENT_DAYS);
        List<Map<String, Object>> alerts = jdbc.queryForList("""
                SELECT DISTINCT a.id, a.user_id, a.crop_id, a.market_id, a.direction, a.threshold_price,
                       a.last_triggered_on
                FROM price_alerts a
                JOIN daily_prices p ON p.crop_id = a.crop_id AND p.batch_id = ?
                JOIN users u ON u.id = a.user_id
                WHERE a.active = TRUE AND u.status IN ('ACTIVE', 'PENDING_VERIFICATION')
                """, batchId);
        int fired = 0;
        for (Map<String, Object> a : alerts) {
            boolean above = "ABOVE".equals(a.get("direction"));
            String sql = """
                    SELECT p.price_date, p.market_id, p.modal_price, s.is_demo
                    FROM daily_prices p JOIN price_sources s ON s.id = p.source_id
                    WHERE p.batch_id = ? AND p.crop_id = ? AND p.price_date >= ?
                      AND p.modal_price %s ?
                    """.formatted(above ? ">" : "<")
                    + (a.get("market_id") == null ? "" : " AND p.market_id = " + ((Number) a.get("market_id")).longValue())
                    + " ORDER BY p.price_date DESC, p.modal_price " + (above ? "DESC" : "ASC") + " LIMIT 1";
            List<Map<String, Object>> hit = jdbc.queryForList(sql, batchId, a.get("crop_id"), Date.valueOf(since),
                    a.get("threshold_price"));
            if (hit.isEmpty()) {
                continue;
            }
            Map<String, Object> h = hit.get(0);
            LocalDate day = ((Date) h.get("price_date")).toLocalDate();
            Object last = a.get("last_triggered_on");
            if (last != null && !((Date) last).toLocalDate().isBefore(day)) {
                continue;   // already told the user about this day (or a newer one)
            }
            long alertId = ((Number) a.get("id")).longValue();
            jdbc.update("UPDATE price_alerts SET last_triggered_on = ? WHERE id = ?", Date.valueOf(day), alertId);
            notifications.notify(((Number) a.get("user_id")).longValue(), NotificationService.PRICE_ALERT,
                    new Details(((Number) a.get("crop_id")).longValue(), ((Number) h.get("market_id")).longValue(),
                            (BigDecimal) h.get("modal_price"), null, alertId, Boolean.TRUE.equals(h.get("is_demo"))));
            fired++;
        }
        return fired;
    }

    private long count(String sql, Object... args) {
        Long c = jdbc.queryForObject(sql, Long.class, args);
        return c == null ? 0 : c;
    }
}
