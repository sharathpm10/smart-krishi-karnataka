package com.smartkrishi.trade;

import com.smartkrishi.audit.AuditService;
import com.smartkrishi.common.ApiException;
import com.smartkrishi.trade.TradeDtos.CreateListingRequest;
import com.smartkrishi.trade.TradeDtos.ListingDto;
import jakarta.servlet.http.HttpServletRequest;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Crop listings: a farmer offers a quantity of a crop for sale; buyers browse open listings. */
@Service
public class ListingService {

    private static final String SELECT = """
            SELECT l.*, c.name_en AS crop_en, c.name_kn AS crop_kn, d.name_en AS district_en,
                   d.name_kn AS district_kn, u.full_name AS farmer_name
            FROM crop_listings l
            JOIN crops c ON c.id = l.crop_id
            JOIN districts d ON d.id = l.district_id
            JOIN users u ON u.id = l.farmer_id
            """;

    private final JdbcTemplate jdbc;
    private final Me me;
    private final AuditService audit;

    public ListingService(JdbcTemplate jdbc, Me me, AuditService audit) {
        this.jdbc = jdbc;
        this.me = me;
        this.audit = audit;
    }

    @Transactional
    public ListingDto create(CreateListingRequest req, HttpServletRequest http) {
        Me.User farmer = me.load().requireActive();
        if (farmer.districtId() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "DISTRICT_REQUIRED", "Set your district in your profile first");
        }
        Integer crops = jdbc.queryForObject("SELECT COUNT(*) FROM crops WHERE id = ? AND active = TRUE",
                Integer.class, req.cropId());
        if (crops == null || crops == 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "CROP_NOT_FOUND", "Crop not found");
        }
        if ((req.pickupLat() == null) != (req.pickupLng() == null)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PICKUP_INCOMPLETE", "Give both latitude and longitude, or neither");
        }

        // Pickup point: what the farmer gave -> saved farm location -> district centre town.
        double[] pickup = req.pickupLat() != null ? new double[] {req.pickupLat(), req.pickupLng()} : savedPickup(farmer);

        GeneratedKeyHolder keys = new GeneratedKeyHolder();
        jdbc.update(con -> {
            PreparedStatement ps = con.prepareStatement("""
                    INSERT INTO crop_listings (farmer_id, crop_id, variety, quality_grade, quantity_quintal,
                        remaining_quintal, asking_price, available_from, village, district_id, pickup_lat,
                        pickup_lng, notes)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, new String[] {"id"});
            ps.setLong(1, farmer.id());
            ps.setLong(2, req.cropId());
            ps.setString(3, blankToNull(req.variety()));
            ps.setString(4, req.qualityGrade());
            ps.setBigDecimal(5, req.quantityQuintal());
            ps.setBigDecimal(6, req.quantityQuintal());
            ps.setBigDecimal(7, req.askingPrice());
            ps.setObject(8, req.availableFrom());
            ps.setString(9, req.village().trim());
            ps.setLong(10, farmer.districtId());
            ps.setDouble(11, pickup[0]);
            ps.setDouble(12, pickup[1]);
            ps.setString(13, blankToNull(req.notes()));
            return ps;
        }, keys);
        long id = keys.getKey().longValue();
        audit.log(farmer.id(), AuditService.LISTING_CREATED, "LISTING", id,
                req.quantityQuintal() + " q of crop " + req.cropId(), http);
        return findForFarmer(farmer.id()).stream().filter(l -> l.id() == id).findFirst().orElseThrow();
    }

    private double[] savedPickup(Me.User farmer) {
        List<Map<String, Object>> saved = jdbc.queryForList(
                "SELECT latitude, longitude FROM farmer_profiles WHERE user_id = ? AND latitude IS NOT NULL",
                farmer.id());
        if (saved.isEmpty()) {
            saved = jdbc.queryForList(
                    "SELECT latitude, longitude FROM districts WHERE id = ? AND latitude IS NOT NULL",
                    farmer.districtId());
        }
        if (saved.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "LOCATION_REQUIRED",
                    "Save your farm location on the Net return page first");
        }
        return new double[] {((Number) saved.get(0).get("latitude")).doubleValue(),
                ((Number) saved.get(0).get("longitude")).doubleValue()};
    }

    public List<ListingDto> findForFarmer(long farmerId) {
        return jdbc.query(SELECT + """
                WHERE l.farmer_id = ?
                ORDER BY CASE l.status WHEN 'OPEN' THEN 0 ELSE 1 END, l.created_at DESC, l.id DESC
                """, (rs, n) -> map(rs, openOffers(rs.getLong("id")), null), farmerId);
    }

    @Transactional(readOnly = true)
    public List<ListingDto> mine() {
        return findForFarmer(me.load().id());
    }

    /** Buyers see OPEN listings that still have quantity left. */
    @Transactional(readOnly = true)
    public List<ListingDto> browse(Long cropId, Long districtId) {
        long buyerId = me.load().id();
        StringBuilder sql = new StringBuilder(SELECT).append(" WHERE l.status = 'OPEN' AND l.remaining_quintal > 0");
        List<Object> args = new ArrayList<>();
        if (cropId != null) {
            sql.append(" AND l.crop_id = ?");
            args.add(cropId);
        }
        if (districtId != null) {
            sql.append(" AND l.district_id = ?");
            args.add(districtId);
        }
        sql.append(" ORDER BY l.created_at DESC, l.id DESC LIMIT 200");
        return jdbc.query(sql.toString(), (rs, n) -> map(rs, 0, myOpenOffer(rs.getLong("id"), buyerId)), args.toArray());
    }

    @Transactional
    public ListingDto withdraw(long listingId, HttpServletRequest http) {
        Me.User farmer = me.load();
        Map<String, Object> row = lockOwnListing(listingId, farmer.id());
        if (!"OPEN".equals(row.get("status"))) {
            throw new ApiException(HttpStatus.CONFLICT, "LISTING_NOT_OPEN", "This listing is not open");
        }
        jdbc.update("UPDATE crop_listings SET status = 'WITHDRAWN', updated_at = CURRENT_TIMESTAMP WHERE id = ?",
                listingId);
        OfferService.closeOpenOffers(jdbc, listingId, null, "Listing withdrawn by the farmer");
        audit.log(farmer.id(), AuditService.LISTING_WITHDRAWN, "LISTING", listingId, null, http);
        return findForFarmer(farmer.id()).stream().filter(l -> l.id() == listingId).findFirst().orElseThrow();
    }

    private Map<String, Object> lockOwnListing(long listingId, long farmerId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT * FROM crop_listings WHERE id = ? AND farmer_id = ? FOR UPDATE", listingId, farmerId);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "LISTING_NOT_FOUND", "Listing not found");
        }
        return rows.get(0);
    }

    private int openOffers(long listingId) {
        Integer n = jdbc.queryForObject("SELECT COUNT(*) FROM offers WHERE listing_id = ? AND status = 'OPEN'",
                Integer.class, listingId);
        return n == null ? 0 : n;
    }

    private Long myOpenOffer(long listingId, long buyerId) {
        List<Long> ids = jdbc.queryForList(
                "SELECT id FROM offers WHERE listing_id = ? AND buyer_id = ? AND status = 'OPEN'",
                Long.class, listingId, buyerId);
        return ids.isEmpty() ? null : ids.get(0);
    }

    private static ListingDto map(ResultSet rs, int openOffers, Long myOpenOfferId) throws SQLException {
        return new ListingDto(rs.getLong("id"), rs.getLong("crop_id"), rs.getString("crop_en"), rs.getString("crop_kn"),
                rs.getString("variety"), rs.getString("quality_grade"), rs.getBigDecimal("quantity_quintal"),
                rs.getBigDecimal("remaining_quintal"), rs.getBigDecimal("asking_price"),
                rs.getObject("available_from", java.time.LocalDate.class), rs.getString("village"),
                rs.getString("district_en"), rs.getString("district_kn"), rs.getString("notes"),
                rs.getString("status"), rs.getString("farmer_name"), rs.getTimestamp("created_at").toInstant(),
                openOffers, myOpenOfferId);
    }

    static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
