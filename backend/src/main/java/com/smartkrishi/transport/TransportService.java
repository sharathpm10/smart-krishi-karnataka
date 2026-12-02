package com.smartkrishi.transport;

import com.smartkrishi.audit.AuditService;
import com.smartkrishi.notify.NotificationService;
import com.smartkrishi.notify.NotificationService.Details;
import com.smartkrishi.common.ApiException;
import com.smartkrishi.netreturn.DistanceService;
import com.smartkrishi.netreturn.DistanceService.DistanceResult;
import com.smartkrishi.netreturn.DistanceService.GeoPoint;
import com.smartkrishi.netreturn.NetReturnController;
import com.smartkrishi.netreturn.NetReturnDtos.VehiclePreset;
import com.smartkrishi.trade.Me;
import com.smartkrishi.trade.OrderService;
import com.smartkrishi.transport.TransportDtos.TransportDto;
import com.smartkrishi.transport.TransportDtos.TransportRequestBody;
import com.smartkrishi.transport.TransportDtos.VehicleDto;
import com.smartkrishi.transport.TransportDtos.VehicleRequest;
import jakarta.servlet.http.HttpServletRequest;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Transport for an order.
 *
 * FARE FORMULA (fixed when the request is made, shown to everyone):
 *   trips = ceil(quantity / capacity of the chosen vehicle type)
 *   fare  = trips x distance (km, one way) x rate per km
 * The distance comes from OSRM if it is set up, otherwise the straight-line estimate x 1.3;
 * the method is saved with the request.
 */
@Service
public class TransportService {

    /** Indian registration like KA05AB1234 or KA051234 (spaces and dashes are removed first). */
    private static final java.util.regex.Pattern REGISTRATION =
            java.util.regex.Pattern.compile("^[A-Z]{2}[0-9]{1,2}[A-Z]{0,3}[0-9]{1,4}$");

    private static final String SELECT = """
            SELECT t.*, c.name_en AS crop_en, c.name_kn AS crop_kn, d.name_en AS district_en,
                   d.name_kn AS district_kn, f.full_name AS farmer_name, f.phone AS farmer_phone,
                   b.full_name AS buyer_name, b.phone AS buyer_phone, v.registration_number
            FROM transport_requests t
            JOIN orders o ON o.id = t.order_id
            JOIN crop_listings l ON l.id = o.listing_id
            JOIN crops c ON c.id = o.crop_id
            JOIN districts d ON d.id = l.district_id
            JOIN users f ON f.id = o.farmer_id
            JOIN users b ON b.id = o.buyer_id
            LEFT JOIN vehicles v ON v.id = t.vehicle_id
            """;

    private final JdbcTemplate jdbc;
    private final Me me;
    private final OrderService orders;
    private final DistanceService distances;
    private final AuditService audit;
    private final NotificationService notifications;

    public TransportService(JdbcTemplate jdbc, Me me, OrderService orders, DistanceService distances,
                            AuditService audit, NotificationService notifications) {
        this.jdbc = jdbc;
        this.me = me;
        this.orders = orders;
        this.distances = distances;
        this.audit = audit;
        this.notifications = notifications;
    }

    // ================================================================ farmer / buyer side

    @Transactional
    public long request(long orderId, TransportRequestBody req, HttpServletRequest http) {
        Me.User user = me.load().requireActive();
        Map<String, Object> order = orders.lockOwnOrder(orderId, user);
        if (!"CONFIRMED".equals(order.get("status"))) {
            throw new ApiException(HttpStatus.CONFLICT, "INVALID_STATE", "Transport can be requested only for a confirmed order");
        }
        Integer active = jdbc.queryForObject("""
                SELECT COUNT(*) FROM transport_requests WHERE order_id = ? AND status IN ('OPEN', 'ACCEPTED', 'PICKED_UP')
                """, Integer.class, orderId);
        if (active != null && active > 0) {
            throw new ApiException(HttpStatus.CONFLICT, "TRANSPORT_EXISTS",
                    "This order already has a transport request; cancel it first to make a new one");
        }

        Map<String, Object> pickup = jdbc.queryForMap("""
                SELECT l.pickup_lat, l.pickup_lng, l.village, d.name_en AS district_en
                FROM crop_listings l JOIN districts d ON d.id = l.district_id WHERE l.id = ?
                """, order.get("listing_id"));
        GeoPoint from = new GeoPoint(num(pickup.get("pickup_lat")), num(pickup.get("pickup_lng")));
        String pickupLabel = pickup.get("village") + ", " + pickup.get("district_en");

        GeoPoint to;
        String dropLabel;
        if (req.dropMarketId() != null) {
            List<Map<String, Object>> m = jdbc.queryForList(
                    "SELECT name_en, latitude, longitude FROM markets WHERE id = ? AND latitude IS NOT NULL",
                    req.dropMarketId());
            if (m.isEmpty()) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "MARKET_NOT_FOUND", "Market not found or has no location");
            }
            to = new GeoPoint(num(m.get(0).get("latitude")), num(m.get(0).get("longitude")));
            dropLabel = (String) m.get(0).get("name_en");
        } else if (req.dropLat() != null && req.dropLng() != null && req.dropLabel() != null
                && !req.dropLabel().isBlank()) {
            to = new GeoPoint(req.dropLat(), req.dropLng());
            dropLabel = req.dropLabel().trim();
        } else {
            throw new ApiException(HttpStatus.BAD_REQUEST, "DROP_REQUIRED",
                    "Choose a market, or give the drop point's latitude, longitude and name");
        }

        VehiclePreset preset = preset(req.vehicleType());
        BigDecimal qty = (BigDecimal) order.get("quantity_quintal");
        int trips = qty.divide(BigDecimal.valueOf(preset.capacityQuintal()), 0, RoundingMode.CEILING).intValue();
        DistanceResult dr = distances.distances(from, List.of(to));
        Double km = dr.km().get(0);
        if (km == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "NO_ROUTE", "No road route was found to that point");
        }
        BigDecimal distanceKm = BigDecimal.valueOf(km).setScale(1, RoundingMode.HALF_UP);
        BigDecimal fare = distanceKm.multiply(req.ratePerKm()).multiply(BigDecimal.valueOf(trips))
                .setScale(2, RoundingMode.HALF_UP);

        GeneratedKeyHolder keys = new GeneratedKeyHolder();
        jdbc.update(con -> {
            PreparedStatement ps = con.prepareStatement("""
                    INSERT INTO transport_requests (order_id, requested_by, pickup_lat, pickup_lng, pickup_label,
                        drop_lat, drop_lng, drop_label, quantity_quintal, vehicle_type, trips, distance_km,
                        distance_method, rate_per_km, fare)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, new String[] {"id"});
            ps.setLong(1, orderId);
            ps.setLong(2, user.id());
            ps.setDouble(3, from.lat());
            ps.setDouble(4, from.lng());
            ps.setString(5, pickupLabel);
            ps.setDouble(6, to.lat());
            ps.setDouble(7, to.lng());
            ps.setString(8, dropLabel);
            ps.setBigDecimal(9, qty);
            ps.setString(10, req.vehicleType());
            ps.setInt(11, trips);
            ps.setBigDecimal(12, distanceKm);
            ps.setString(13, dr.method());
            ps.setBigDecimal(14, req.ratePerKm());
            ps.setBigDecimal(15, fare);
            return ps;
        }, keys);
        long id = keys.getKey().longValue();
        audit.log(user.id(), AuditService.TRANSPORT_REQUESTED, "TRANSPORT", id,
                trips + " x " + distanceKm + " km x Rs " + req.ratePerKm() + " = Rs " + fare, http);
        return id;
    }

    /** The farmer or buyer of the order cancels a trip that has not been picked up yet. */
    @Transactional
    public void cancel(long requestId, HttpServletRequest http) {
        Me.User user = me.load();
        Map<String, Object> t = lockRequest(requestId);
        orders.lockOwnOrder(((Number) t.get("order_id")).longValue(), user);   // 404 if not theirs
        if (!List.of("OPEN", "ACCEPTED").contains((String) t.get("status"))) {
            throw new ApiException(HttpStatus.CONFLICT, "INVALID_STATE", "This trip can no longer be cancelled");
        }
        jdbc.update("UPDATE transport_requests SET status = 'CANCELLED', updated_at = CURRENT_TIMESTAMP WHERE id = ?",
                requestId);
        audit.log(user.id(), AuditService.TRANSPORT_CANCELLED, "TRANSPORT", requestId, null, http);
    }

    // ================================================================ transporter side

    @Transactional(readOnly = true)
    public List<VehicleDto> myVehicles() {
        return jdbc.query("SELECT * FROM vehicles WHERE transporter_id = ? ORDER BY id",
                (rs, n) -> vehicle(rs), me.load().id());
    }

    @Transactional
    public VehicleDto addVehicle(VehicleRequest req, HttpServletRequest http) {
        Me.User user = me.load();
        String reg = req.registrationNumber().toUpperCase(Locale.ROOT).replaceAll("[\\s-]", "");
        if (!REGISTRATION.matcher(reg).matches() || reg.length() > 15) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_REGISTRATION",
                    "Registration number should look like KA05AB1234");
        }
        GeneratedKeyHolder keys = new GeneratedKeyHolder();
        try {
            jdbc.update(con -> {
                PreparedStatement ps = con.prepareStatement("""
                        INSERT INTO vehicles (transporter_id, vehicle_type, registration_number, capacity_quintal)
                        VALUES (?, ?, ?, ?)
                        """, new String[] {"id"});
                ps.setLong(1, user.id());
                ps.setString(2, req.vehicleType());
                ps.setString(3, reg);
                ps.setBigDecimal(4, req.capacityQuintal());
                return ps;
            }, keys);
        } catch (DuplicateKeyException e) {
            throw new ApiException(HttpStatus.CONFLICT, "REGISTRATION_EXISTS", "This vehicle is already registered");
        }
        long id = keys.getKey().longValue();
        audit.log(user.id(), AuditService.VEHICLE_ADDED, "VEHICLE", id, reg, http);
        return jdbc.queryForObject("SELECT * FROM vehicles WHERE id = ?", (rs, n) -> vehicle(rs), id);
    }

    /** OPEN requests, for verified transporters only. No phones and no exact points before accepting. */
    @Transactional(readOnly = true)
    public List<TransportDto> openRequests() {
        me.load().requireActive();
        return jdbc.query(SELECT + " WHERE t.status = 'OPEN' ORDER BY t.created_at DESC, t.id DESC LIMIT 200",
                (rs, n) -> map(rs, false));
    }

    /**
     * Accept with one of my vehicles. The UPDATE only succeeds while the request is still OPEN,
     * so if two transporters press Accept at the same moment, exactly one wins.
     */
    @Transactional
    public TransportDto accept(long requestId, long vehicleId, HttpServletRequest http) {
        Me.User user = me.load().requireActive();
        List<Map<String, Object>> v = jdbc.queryForList(
                "SELECT * FROM vehicles WHERE id = ? AND transporter_id = ? AND active = TRUE", vehicleId, user.id());
        if (v.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "VEHICLE_NOT_FOUND", "Vehicle not found");
        }
        Map<String, Object> t = lockRequest(requestId);
        BigDecimal capacity = (BigDecimal) v.get(0).get("capacity_quintal");
        BigDecimal canCarry = capacity.multiply(BigDecimal.valueOf(((Number) t.get("trips")).intValue()));
        if (canCarry.compareTo((BigDecimal) t.get("quantity_quintal")) < 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VEHICLE_TOO_SMALL",
                    "This vehicle cannot carry " + t.get("quantity_quintal") + " quintal in " + t.get("trips") + " trip(s)");
        }
        int updated = jdbc.update("""
                UPDATE transport_requests SET status = 'ACCEPTED', transporter_id = ?, vehicle_id = ?,
                    updated_at = CURRENT_TIMESTAMP
                WHERE id = ? AND status = 'OPEN'
                """, user.id(), vehicleId, requestId);
        if (updated == 0) {
            throw new ApiException(HttpStatus.CONFLICT, "TRANSPORT_TAKEN", "This trip is no longer available");
        }
        audit.log(user.id(), AuditService.TRANSPORT_ACCEPTED, "TRANSPORT", requestId, "vehicle " + vehicleId, http);
        tellBothSides(t, NotificationService.TRANSPORT_ACCEPTED);
        return job(requestId, user.id());
    }

    @Transactional(readOnly = true)
    public List<TransportDto> myJobs() {
        return jdbc.query(SELECT + """
                 WHERE t.transporter_id = ?
                 ORDER BY CASE t.status WHEN 'ACCEPTED' THEN 0 WHEN 'PICKED_UP' THEN 0 ELSE 1 END,
                          t.updated_at DESC, t.id DESC LIMIT 200
                """, (rs, n) -> map(rs, true), me.load().id());
    }

    @Transactional
    public TransportDto advance(long requestId, String to, HttpServletRequest http) {
        Me.User user = me.load();
        Map<String, Object> t = lockRequest(requestId);
        if (t.get("transporter_id") == null || ((Number) t.get("transporter_id")).longValue() != user.id()) {
            throw notFound();
        }
        String from = "PICKED_UP".equals(to) ? "ACCEPTED" : "PICKED_UP";
        if (!from.equals(t.get("status"))) {
            throw new ApiException(HttpStatus.CONFLICT, "INVALID_STATE", "This trip is " + t.get("status"));
        }
        jdbc.update("UPDATE transport_requests SET status = ?, updated_at = CURRENT_TIMESTAMP WHERE id = ?",
                to, requestId);
        audit.log(user.id(), AuditService.TRANSPORT_STATUS_CHANGED, "TRANSPORT", requestId, from + " -> " + to, http);
        tellBothSides(t, "PICKED_UP".equals(to) ? NotificationService.TRANSPORT_PICKED_UP
                : NotificationService.TRANSPORT_DELIVERED);
        return job(requestId, user.id());
    }

    // ================================================================ helpers

    public static VehiclePreset preset(String type) {
        return NetReturnController.VEHICLES.stream().filter(p -> p.code().equals(type)).findFirst()
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "INVALID_VEHICLE_TYPE", "Unknown vehicle type"));
    }

    private TransportDto job(long requestId, long transporterId) {
        return jdbc.query(SELECT + " WHERE t.id = ? AND t.transporter_id = ?", (rs, n) -> map(rs, true),
                requestId, transporterId).get(0);
    }

    /** The farmer and the buyer of the order both hear about their trip. */
    private void tellBothSides(Map<String, Object> request, String type) {
        long orderId = ((Number) request.get("order_id")).longValue();
        Map<String, Object> o = jdbc.queryForMap("SELECT farmer_id, buyer_id, crop_id FROM orders WHERE id = ?", orderId);
        Details d = Details.deal(((Number) o.get("crop_id")).longValue(), null,
                (BigDecimal) request.get("quantity_quintal"), orderId);
        notifications.notify(((Number) o.get("farmer_id")).longValue(), type, d);
        notifications.notify(((Number) o.get("buyer_id")).longValue(), type, d);
    }

    private Map<String, Object> lockRequest(long id) {
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT * FROM transport_requests WHERE id = ? FOR UPDATE", id);
        if (rows.isEmpty()) {
            throw notFound();
        }
        return rows.get(0);
    }

    private static ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "TRANSPORT_NOT_FOUND", "Transport request not found");
    }

    private static double num(Object o) {
        return ((Number) o).doubleValue();
    }

    private static VehicleDto vehicle(ResultSet rs) throws SQLException {
        return new VehicleDto(rs.getLong("id"), rs.getString("vehicle_type"), rs.getString("registration_number"),
                rs.getBigDecimal("capacity_quintal"), rs.getBoolean("active"));
    }

    private static TransportDto map(ResultSet rs, boolean full) throws SQLException {
        double pLat = rs.getDouble("pickup_lat");
        double pLng = rs.getDouble("pickup_lng");
        double dLat = rs.getDouble("drop_lat");
        double dLng = rs.getDouble("drop_lng");
        String directions = full ? String.format(Locale.ROOT,
                "https://www.openstreetmap.org/directions?engine=fossgis_osrm_car&route=%.5f%%2C%.5f%%3B%.5f%%2C%.5f",
                pLat, pLng, dLat, dLng) : null;
        return new TransportDto(rs.getLong("id"), rs.getLong("order_id"), rs.getString("status"),
                rs.getString("crop_en"), rs.getString("crop_kn"), rs.getBigDecimal("quantity_quintal"),
                rs.getString("vehicle_type"), rs.getInt("trips"), rs.getBigDecimal("distance_km"),
                rs.getString("distance_method"), rs.getBigDecimal("rate_per_km"), rs.getBigDecimal("fare"),
                rs.getString("pickup_label"), rs.getString("district_en"), rs.getString("district_kn"),
                rs.getString("drop_label"), rs.getTimestamp("created_at").toInstant(),
                full ? pLat : null, full ? pLng : null, full ? dLat : null, full ? dLng : null,
                full ? rs.getString("farmer_name") : null, full ? rs.getString("farmer_phone") : null,
                full ? rs.getString("buyer_name") : null, full ? rs.getString("buyer_phone") : null,
                full ? rs.getString("registration_number") : null, directions);
    }
}
