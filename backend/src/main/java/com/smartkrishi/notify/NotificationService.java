package com.smartkrishi.notify;

import com.smartkrishi.common.ApiException;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * In-app notifications ("You have a new offer", "Price alert", ...).
 * They are saved in the SAME transaction as the action that caused them: if the action fails,
 * no notification is left behind. Nothing is sent by SMS or e-mail.
 */
@Service
public class NotificationService {

    public static final String OFFER_RECEIVED = "OFFER_RECEIVED";
    public static final String OFFER_COUNTERED = "OFFER_COUNTERED";
    public static final String OFFER_ACCEPTED = "OFFER_ACCEPTED";
    public static final String OFFER_REJECTED = "OFFER_REJECTED";
    public static final String OFFER_WITHDRAWN = "OFFER_WITHDRAWN";
    public static final String ORDER_CANCELLED = "ORDER_CANCELLED";
    public static final String ORDER_DELIVERED = "ORDER_DELIVERED";
    public static final String TRANSPORT_ACCEPTED = "TRANSPORT_ACCEPTED";
    public static final String TRANSPORT_PICKED_UP = "TRANSPORT_PICKED_UP";
    public static final String TRANSPORT_DELIVERED = "TRANSPORT_DELIVERED";
    public static final String ACCOUNT_ACTIVE = "ACCOUNT_ACTIVE";
    public static final String PRICE_ALERT = "PRICE_ALERT";

    /** What the frontend needs to write the message in English or Kannada. */
    public record NotificationDto(long id, String type, String cropNameEn, String cropNameKn, String marketNameEn,
                                  String marketNameKn, BigDecimal price, BigDecimal quantity, Long refId, boolean demo,
                                  String alertDirection, BigDecimal alertThreshold, boolean read, String createdAt) {
    }

    public record NotificationList(long unread, List<NotificationDto> items) {
    }

    /** Optional details of a notification. */
    public record Details(Long cropId, Long marketId, BigDecimal price, BigDecimal quantity, Long refId, boolean demo) {

        public static Details none() {
            return new Details(null, null, null, null, null, false);
        }

        public static Details deal(Long cropId, BigDecimal price, BigDecimal quantity, Long refId) {
            return new Details(cropId, null, price, quantity, refId, false);
        }
    }

    private static final int KEEP_PER_USER = 200;

    private final JdbcTemplate jdbc;

    public NotificationService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional
    public void notify(long userId, String type, Details d) {
        jdbc.update("""
                INSERT INTO notifications (user_id, type, crop_id, market_id, price, quantity, ref_id, is_demo)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """, userId, type, d.cropId(), d.marketId(), d.price(), d.quantity(), d.refId(), d.demo());
    }

    @Transactional(readOnly = true)
    public NotificationList list(long userId, int limit) {
        int n = Math.max(1, Math.min(limit, 100));
        List<NotificationDto> items = jdbc.query("""
                SELECT n.*, c.name_en AS crop_en, c.name_kn AS crop_kn, m.name_en AS market_en, m.name_kn AS market_kn,
                       a.direction, a.threshold_price
                FROM notifications n
                LEFT JOIN crops c ON c.id = n.crop_id
                LEFT JOIN markets m ON m.id = n.market_id
                LEFT JOIN price_alerts a ON n.type = 'PRICE_ALERT' AND a.id = n.ref_id
                WHERE n.user_id = ?
                ORDER BY n.id DESC
                LIMIT ?
                """, (rs, i) -> {
            long ref = rs.getLong("ref_id");
            Long refId = rs.wasNull() ? null : ref;
            Timestamp created = rs.getTimestamp("created_at");
            return new NotificationDto(rs.getLong("id"), rs.getString("type"), rs.getString("crop_en"),
                    rs.getString("crop_kn"), rs.getString("market_en"), rs.getString("market_kn"),
                    rs.getBigDecimal("price"), rs.getBigDecimal("quantity"), refId, rs.getBoolean("is_demo"),
                    rs.getString("direction"), rs.getBigDecimal("threshold_price"),
                    rs.getTimestamp("read_at") != null, created.toInstant().toString());
        }, userId, n);
        return new NotificationList(unreadCount(userId), items);
    }

    @Transactional(readOnly = true)
    public long unreadCount(long userId) {
        Long c = jdbc.queryForObject("SELECT COUNT(*) FROM notifications WHERE user_id = ? AND read_at IS NULL",
                Long.class, userId);
        return c == null ? 0 : c;
    }

    /** Only the owner can mark a notification read; another user's id gives "not found". */
    @Transactional
    public void markRead(long userId, long id) {
        int updated = jdbc.update("""
                UPDATE notifications SET read_at = COALESCE(read_at, CURRENT_TIMESTAMP) WHERE id = ? AND user_id = ?
                """, id, userId);
        if (updated == 0) {
            throw new ApiException(HttpStatus.NOT_FOUND, "NOTIFICATION_NOT_FOUND", "Notification not found");
        }
    }

    @Transactional
    public int markAllRead(long userId) {
        int updated = jdbc.update(
                "UPDATE notifications SET read_at = CURRENT_TIMESTAMP WHERE user_id = ? AND read_at IS NULL", userId);
        // keep the table small: only the newest notifications of each user are kept
        List<Map<String, Object>> cut = jdbc.queryForList(
                "SELECT id FROM notifications WHERE user_id = ? ORDER BY id DESC LIMIT 1 OFFSET " + KEEP_PER_USER, userId);
        if (!cut.isEmpty()) {
            jdbc.update("DELETE FROM notifications WHERE user_id = ? AND id <= ?", userId, cut.get(0).get("id"));
        }
        return updated;
    }
}
