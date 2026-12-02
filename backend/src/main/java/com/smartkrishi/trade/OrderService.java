package com.smartkrishi.trade;

import com.smartkrishi.audit.AuditService;
import com.smartkrishi.notify.NotificationService;
import com.smartkrishi.notify.NotificationService.Details;
import com.smartkrishi.common.ApiException;
import com.smartkrishi.trade.TradeDtos.OrderDto;
import com.smartkrishi.trade.TradeDtos.TransportSummary;
import jakarta.servlet.http.HttpServletRequest;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Orders are created when an offer is accepted. Both sides then see each other's phone number.
 * No money moves through the app: the order is a record of the agreed deal.
 */
@Service
public class OrderService {

    private static final String SELECT = """
            SELECT o.*, l.variety, l.quality_grade, l.village, c.name_en AS crop_en, c.name_kn AS crop_kn,
                   d.name_en AS district_en, d.name_kn AS district_kn,
                   f.full_name AS farmer_name, f.phone AS farmer_phone,
                   b.full_name AS buyer_name, b.phone AS buyer_phone, bp.business_name
            FROM orders o
            JOIN crop_listings l ON l.id = o.listing_id
            JOIN crops c ON c.id = o.crop_id
            JOIN districts d ON d.id = l.district_id
            JOIN users f ON f.id = o.farmer_id
            JOIN users b ON b.id = o.buyer_id
            LEFT JOIN buyer_profiles bp ON bp.user_id = o.buyer_id
            """;

    /** Transport states that still "hold" the order (a new request is not allowed while one exists). */
    public static final List<String> ACTIVE_TRANSPORT = List.of("OPEN", "ACCEPTED", "PICKED_UP");

    private final JdbcTemplate jdbc;
    private final Me me;
    private final AuditService audit;
    private final NotificationService notifications;

    public OrderService(JdbcTemplate jdbc, Me me, AuditService audit, NotificationService notifications) {
        this.notifications = notifications;
        this.jdbc = jdbc;
        this.me = me;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public List<OrderDto> mine() {
        Me.User user = me.load();
        String column = requireTraderColumn(user);
        return jdbc.query(SELECT + " WHERE o." + column + " = ?"
                        + " ORDER BY CASE o.status WHEN 'CONFIRMED' THEN 0 ELSE 1 END, o.created_at DESC, o.id DESC LIMIT 200",
                (rs, n) -> map(rs, user), user.id());
    }

    @Transactional(readOnly = true)
    public OrderDto get(long orderId) {
        Me.User user = me.load();
        return getFor(orderId, user);
    }

    private OrderDto getFor(long orderId, Me.User user) {
        String column = requireTraderColumn(user);
        List<OrderDto> rows = jdbc.query(SELECT + " WHERE o.id = ? AND o." + column + " = ?",
                (rs, n) -> map(rs, user), orderId, user.id());
        if (rows.isEmpty()) {
            throw notFound();
        }
        return rows.get(0);
    }

    /**
     * Either side may cancel until the crop is picked up. The quantity goes back to the listing
     * (a SOLD listing re-opens) and an open or accepted transport request is cancelled too.
     */
    @Transactional
    public OrderDto cancel(long orderId, String reason, HttpServletRequest http) {
        Me.User user = me.load();
        Map<String, Object> order = lockOwnOrder(orderId, user);
        if (!"CONFIRMED".equals(order.get("status"))) {
            throw new ApiException(HttpStatus.CONFLICT, "ORDER_NOT_CANCELLABLE", "Only a confirmed order can be cancelled");
        }
        Integer moving = jdbc.queryForObject("""
                SELECT COUNT(*) FROM transport_requests WHERE order_id = ? AND status IN ('PICKED_UP', 'DELIVERED')
                """, Integer.class, orderId);
        if (moving != null && moving > 0) {
            throw new ApiException(HttpStatus.CONFLICT, "ORDER_NOT_CANCELLABLE",
                    "The crop has already been picked up, so the order cannot be cancelled");
        }
        long listingId = ((Number) order.get("listing_id")).longValue();
        jdbc.queryForList("SELECT id FROM crop_listings WHERE id = ? FOR UPDATE", listingId);
        jdbc.update("""
                UPDATE crop_listings
                SET remaining_quintal = remaining_quintal + ?,
                    status = CASE status WHEN 'SOLD' THEN 'OPEN' ELSE status END,
                    updated_at = CURRENT_TIMESTAMP
                WHERE id = ?
                """, order.get("quantity_quintal"), listingId);
        jdbc.update("""
                UPDATE transport_requests SET status = 'CANCELLED', updated_at = CURRENT_TIMESTAMP
                WHERE order_id = ? AND status IN ('OPEN', 'ACCEPTED')
                """, orderId);
        String why = ListingService.blankToNull(reason);
        String by = user.isFarmer() ? "Cancelled by the farmer" : "Cancelled by the buyer";
        jdbc.update("""
                UPDATE orders SET status = 'CANCELLED', cancel_reason = ?, updated_at = CURRENT_TIMESTAMP WHERE id = ?
                """, why == null ? by : by + ": " + why, orderId);
        audit.log(user.id(), AuditService.ORDER_CANCELLED, "ORDER", orderId, why, http);
        long other = ((Number) order.get(user.isFarmer() ? "buyer_id" : "farmer_id")).longValue();
        notifications.notify(other, NotificationService.ORDER_CANCELLED, Details.deal(
                ((Number) order.get("crop_id")).longValue(), null, (BigDecimal) order.get("quantity_quintal"), orderId));
        return getFor(orderId, user);
    }

    /** The BUYER confirms that the crop arrived. A trip still in progress is marked delivered too. */
    @Transactional
    public OrderDto markDelivered(long orderId, HttpServletRequest http) {
        Me.User user = me.load();
        Map<String, Object> order = lockOwnOrder(orderId, user);
        if (!user.isBuyer()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", "Only the buyer confirms delivery");
        }
        if (!"CONFIRMED".equals(order.get("status"))) {
            throw new ApiException(HttpStatus.CONFLICT, "INVALID_STATE", "This order is not waiting for delivery");
        }
        jdbc.update("UPDATE orders SET status = 'DELIVERED', updated_at = CURRENT_TIMESTAMP WHERE id = ?", orderId);
        jdbc.update("""
                UPDATE transport_requests SET status = 'DELIVERED', updated_at = CURRENT_TIMESTAMP
                WHERE order_id = ? AND status IN ('ACCEPTED', 'PICKED_UP')
                """, orderId);
        jdbc.update("""
                UPDATE transport_requests SET status = 'CANCELLED', updated_at = CURRENT_TIMESTAMP
                WHERE order_id = ? AND status = 'OPEN'
                """, orderId);
        audit.log(user.id(), AuditService.ORDER_DELIVERED, "ORDER", orderId, null, http);
        notifications.notify(((Number) order.get("farmer_id")).longValue(), NotificationService.ORDER_DELIVERED,
                Details.deal(((Number) order.get("crop_id")).longValue(), null,
                        (BigDecimal) order.get("quantity_quintal"), orderId));
        return getFor(orderId, user);
    }

    /** The order row, locked, if the user is its farmer or buyer. */
    public Map<String, Object> lockOwnOrder(long orderId, Me.User user) {
        String column = requireTraderColumn(user);
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT * FROM orders WHERE id = ? AND " + column + " = ? FOR UPDATE", orderId, user.id());
        if (rows.isEmpty()) {
            throw notFound();
        }
        return rows.get(0);
    }

    private static String requireTraderColumn(Me.User user) {
        if (user.isFarmer()) {
            return "farmer_id";
        }
        if (user.isBuyer()) {
            return "buyer_id";
        }
        throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", "Only farmers and buyers have orders");
    }

    private static ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND", "Order not found");
    }

    private OrderDto map(ResultSet rs, Me.User user) throws SQLException {
        long id = rs.getLong("id");
        boolean farmer = user.isFarmer();
        return new OrderDto(id, rs.getLong("listing_id"), rs.getString("crop_en"), rs.getString("crop_kn"),
                rs.getString("variety"), rs.getString("quality_grade"), rs.getBigDecimal("quantity_quintal"),
                rs.getBigDecimal("price_per_quintal"), rs.getBigDecimal("total_amount"), rs.getString("status"),
                rs.getString("cancel_reason"), rs.getString("village"), rs.getString("district_en"),
                rs.getString("district_kn"),
                farmer ? "BUYER" : "FARMER",
                farmer ? rs.getString("buyer_name") : rs.getString("farmer_name"),
                farmer ? rs.getString("buyer_phone") : rs.getString("farmer_phone"),
                farmer ? rs.getString("business_name") : null,
                rs.getTimestamp("created_at").toInstant(), transport(id));
    }

    /** The latest transport request for the order (active ones first), or null. */
    private TransportSummary transport(long orderId) {
        List<TransportSummary> rows = jdbc.query("""
                SELECT t.*, u.full_name AS transporter_name, u.phone AS transporter_phone,
                       v.registration_number
                FROM transport_requests t
                LEFT JOIN users u ON u.id = t.transporter_id
                LEFT JOIN vehicles v ON v.id = t.vehicle_id
                WHERE t.order_id = ?
                ORDER BY CASE t.status WHEN 'CANCELLED' THEN 1 ELSE 0 END, t.id DESC
                """, (rs, n) -> new TransportSummary(rs.getLong("id"), rs.getString("status"),
                rs.getString("vehicle_type"), rs.getInt("trips"), rs.getBigDecimal("distance_km"),
                rs.getString("distance_method"), rs.getBigDecimal("rate_per_km"), rs.getBigDecimal("fare"),
                rs.getString("drop_label"), rs.getString("transporter_name"), rs.getString("transporter_phone"),
                rs.getString("registration_number")), orderId);
        return rows.isEmpty() ? null : rows.get(0);
    }
}
