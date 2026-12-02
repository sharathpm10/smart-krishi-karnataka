package com.smartkrishi.trade;

import com.smartkrishi.audit.AuditService;
import com.smartkrishi.notify.NotificationService;
import com.smartkrishi.notify.NotificationService.Details;
import com.smartkrishi.common.ApiException;
import com.smartkrishi.trade.TradeDtos.OfferDto;
import com.smartkrishi.trade.TradeDtos.OfferEvent;
import com.smartkrishi.trade.TradeDtos.OfferRequest;
import jakarta.servlet.http.HttpServletRequest;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Negotiation between a buyer and a farmer on one listing.
 *
 * TURN RULE: whoever moved last (last_action_by) must wait. The other side can accept,
 * counter (new price/quantity) or reject. The buyer can withdraw at any time while it is open.
 * ACCEPT creates an order and reduces the listing's remaining quantity, inside one
 * transaction with the listing row locked, so two accepts can never sell the same quintals twice.
 */
@Service
public class OfferService {

    private static final String SELECT = """
            SELECT o.*, l.farmer_id, l.variety, l.quality_grade, l.village, l.remaining_quintal,
                   l.asking_price, l.status AS listing_status, c.name_en AS crop_en, c.name_kn AS crop_kn,
                   d.name_en AS district_en, d.name_kn AS district_kn, f.full_name AS farmer_name,
                   b.full_name AS buyer_name, bp.business_name, ord.id AS order_id
            FROM offers o
            JOIN crop_listings l ON l.id = o.listing_id
            JOIN crops c ON c.id = l.crop_id
            JOIN districts d ON d.id = l.district_id
            JOIN users f ON f.id = l.farmer_id
            JOIN users b ON b.id = o.buyer_id
            LEFT JOIN buyer_profiles bp ON bp.user_id = o.buyer_id
            LEFT JOIN orders ord ON ord.offer_id = o.id
            """;

    private final JdbcTemplate jdbc;
    private final Me me;
    private final AuditService audit;
    private final NotificationService notifications;

    public OfferService(JdbcTemplate jdbc, Me me, AuditService audit, NotificationService notifications) {
        this.notifications = notifications;
        this.jdbc = jdbc;
        this.me = me;
        this.audit = audit;
    }

    // ---------------------------------------------------------------- create

    @Transactional
    public OfferDto create(long listingId, OfferRequest req, HttpServletRequest http) {
        Me.User buyer = me.load().requireActive();
        Map<String, Object> listing = lockListing(listingId);
        requireOpen(listing);
        requireQuantity(listing, req.quantityQuintal());
        Integer existing = jdbc.queryForObject(
                "SELECT COUNT(*) FROM offers WHERE listing_id = ? AND buyer_id = ? AND status = 'OPEN'",
                Integer.class, listingId, buyer.id());
        if (existing != null && existing > 0) {
            throw new ApiException(HttpStatus.CONFLICT, "OFFER_ALREADY_EXISTS",
                    "You already have an open offer on this listing; answer or withdraw it");
        }
        GeneratedKeyHolder keys = new GeneratedKeyHolder();
        jdbc.update(con -> {
            PreparedStatement ps = con.prepareStatement("""
                    INSERT INTO offers (listing_id, buyer_id, price_per_quintal, quantity_quintal, last_action_by)
                    VALUES (?, ?, ?, ?, 'BUYER')
                    """, new String[] {"id"});
            ps.setLong(1, listingId);
            ps.setLong(2, buyer.id());
            ps.setBigDecimal(3, req.pricePerQuintal());
            ps.setBigDecimal(4, req.quantityQuintal());
            return ps;
        }, keys);
        long offerId = keys.getKey().longValue();
        event(offerId, "BUYER", "OFFER", req.pricePerQuintal(), req.quantityQuintal(), req.message());
        audit.log(buyer.id(), AuditService.OFFER_MADE, "OFFER", offerId,
                req.quantityQuintal() + " q at Rs " + req.pricePerQuintal() + " on listing " + listingId, http);
        notifications.notify(((Number) listing.get("farmer_id")).longValue(), NotificationService.OFFER_RECEIVED,
                Details.deal(cropOf(listing), req.pricePerQuintal(), req.quantityQuintal(), offerId));
        return get(offerId, buyer);
    }

    // ---------------------------------------------------------------- read

    /** Buyer: my offers. Farmer: offers on my listings. Open ones first. */
    @Transactional(readOnly = true)
    public List<OfferDto> mine() {
        Me.User user = me.load();
        String where;
        if (user.isBuyer()) {
            where = " WHERE o.buyer_id = ?";
        } else if (user.isFarmer()) {
            where = " WHERE l.farmer_id = ?";
        } else {
            throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", "Only farmers and buyers have offers");
        }
        return jdbc.query(SELECT + where
                        + " ORDER BY CASE o.status WHEN 'OPEN' THEN 0 ELSE 1 END, o.updated_at DESC, o.id DESC LIMIT 200",
                (rs, n) -> map(rs, user), user.id());
    }

    private OfferDto get(long offerId, Me.User user) {
        return jdbc.query(SELECT + " WHERE o.id = ?", (rs, n) -> map(rs, user), offerId).get(0);
    }

    // ---------------------------------------------------------------- moves

    @Transactional
    public OfferDto counter(long offerId, OfferRequest req, HttpServletRequest http) {
        Me.User user = me.load().requireActive();
        Map<String, Object> listing = lockListing(listingIdOf(offerId));
        Map<String, Object> offer = lockOffer(offerId);
        String side = sideOf(offer, listing, user);
        requireOfferOpen(offer);
        requireTurn(offer, side);
        requireOpen(listing);
        requireQuantity(listing, req.quantityQuintal());
        jdbc.update("""
                UPDATE offers SET price_per_quintal = ?, quantity_quintal = ?, last_action_by = ?,
                    updated_at = CURRENT_TIMESTAMP WHERE id = ?
                """, req.pricePerQuintal(), req.quantityQuintal(), side, offerId);
        event(offerId, side, "COUNTER", req.pricePerQuintal(), req.quantityQuintal(), req.message());
        audit.log(user.id(), AuditService.OFFER_COUNTERED, "OFFER", offerId,
                req.quantityQuintal() + " q at Rs " + req.pricePerQuintal(), http);
        notifications.notify(otherSide(offer, listing, side), NotificationService.OFFER_COUNTERED,
                Details.deal(cropOf(listing), req.pricePerQuintal(), req.quantityQuintal(), offerId));
        return get(offerId, user);
    }

    @Transactional
    public OfferDto accept(long offerId, HttpServletRequest http) {
        Me.User user = me.load().requireActive();
        long listingId = listingIdOf(offerId);
        Map<String, Object> listing = lockListing(listingId);     // lock order: listing, then offer
        Map<String, Object> offer = lockOffer(offerId);
        String side = sideOf(offer, listing, user);
        requireOfferOpen(offer);
        requireTurn(offer, side);
        requireOpen(listing);
        BigDecimal qty = (BigDecimal) offer.get("quantity_quintal");
        BigDecimal price = (BigDecimal) offer.get("price_per_quintal");
        requireQuantity(listing, qty);

        long buyerId = ((Number) offer.get("buyer_id")).longValue();
        long farmerId = ((Number) listing.get("farmer_id")).longValue();
        String buyerStatus = jdbc.queryForObject("SELECT status FROM users WHERE id = ?", String.class, buyerId);
        String farmerStatus = jdbc.queryForObject("SELECT status FROM users WHERE id = ?", String.class, farmerId);
        if (!"ACTIVE".equals(buyerStatus) || !"ACTIVE".equals(farmerStatus)) {
            throw new ApiException(HttpStatus.CONFLICT, "COUNTERPART_NOT_ACTIVE",
                    "The other side's account is not active, so the deal cannot be made");
        }

        BigDecimal total = qty.multiply(price).setScale(2, RoundingMode.HALF_UP);
        GeneratedKeyHolder keys = new GeneratedKeyHolder();
        jdbc.update(con -> {
            PreparedStatement ps = con.prepareStatement("""
                    INSERT INTO orders (listing_id, offer_id, farmer_id, buyer_id, crop_id, quantity_quintal,
                        price_per_quintal, total_amount)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                    """, new String[] {"id"});
            ps.setLong(1, listingId);
            ps.setLong(2, offerId);
            ps.setLong(3, farmerId);
            ps.setLong(4, buyerId);
            ps.setLong(5, ((Number) listing.get("crop_id")).longValue());
            ps.setBigDecimal(6, qty);
            ps.setBigDecimal(7, price);
            ps.setBigDecimal(8, total);
            return ps;
        }, keys);
        long orderId = keys.getKey().longValue();

        jdbc.update("UPDATE offers SET status = 'ACCEPTED', updated_at = CURRENT_TIMESTAMP WHERE id = ?", offerId);
        event(offerId, side, "ACCEPT", price, qty, null);

        BigDecimal remaining = ((BigDecimal) listing.get("remaining_quintal")).subtract(qty);
        boolean soldOut = remaining.signum() <= 0;
        jdbc.update("""
                UPDATE crop_listings SET remaining_quintal = ?, status = ?, updated_at = CURRENT_TIMESTAMP
                WHERE id = ?
                """, soldOut ? BigDecimal.ZERO : remaining, soldOut ? "SOLD" : "OPEN", listingId);
        if (soldOut) {
            closeOpenOffers(jdbc, listingId, offerId, "Listing sold out");
        }
        audit.log(user.id(), AuditService.OFFER_ACCEPTED, "ORDER", orderId,
                "offer " + offerId + ": " + qty + " q at Rs " + price + " = Rs " + total, http);
        notifications.notify(otherSide(offer, listing, side), NotificationService.OFFER_ACCEPTED,
                Details.deal(cropOf(listing), price, qty, orderId));
        return get(offerId, user);
    }

    @Transactional
    public OfferDto reject(long offerId, HttpServletRequest http) {
        Me.User user = me.load();
        Map<String, Object> listing = lockListing(listingIdOf(offerId));
        Map<String, Object> offer = lockOffer(offerId);
        String side = sideOf(offer, listing, user);
        requireOfferOpen(offer);
        requireTurn(offer, side);
        jdbc.update("UPDATE offers SET status = 'REJECTED', last_action_by = ?, updated_at = CURRENT_TIMESTAMP WHERE id = ?",
                side, offerId);
        event(offerId, side, "REJECT", null, null, null);
        audit.log(user.id(), AuditService.OFFER_REJECTED, "OFFER", offerId, null, http);
        notifications.notify(otherSide(offer, listing, side), NotificationService.OFFER_REJECTED,
                Details.deal(cropOf(listing), null, null, offerId));
        return get(offerId, user);
    }

    @Transactional
    public OfferDto withdraw(long offerId, HttpServletRequest http) {
        Me.User user = me.load();
        Map<String, Object> listing = lockListing(listingIdOf(offerId));
        Map<String, Object> offer = lockOffer(offerId);
        String side = sideOf(offer, listing, user);
        if (!"BUYER".equals(side)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", "Only the buyer can withdraw an offer");
        }
        requireOfferOpen(offer);
        jdbc.update("UPDATE offers SET status = 'WITHDRAWN', last_action_by = 'BUYER', updated_at = CURRENT_TIMESTAMP WHERE id = ?",
                offerId);
        event(offerId, "BUYER", "WITHDRAW", null, null, null);
        audit.log(user.id(), AuditService.OFFER_WITHDRAWN, "OFFER", offerId, null, http);
        notifications.notify(otherSide(offer, listing, side), NotificationService.OFFER_WITHDRAWN,
                Details.deal(cropOf(listing), null, null, offerId));
        return get(offerId, user);
    }

    // ---------------------------------------------------------------- helpers

    /** Closes every OPEN offer on a listing (except one), e.g. when it is sold out or withdrawn. */
    static void closeOpenOffers(JdbcTemplate jdbc, long listingId, Long exceptOfferId, String reason) {
        List<Long> ids = jdbc.queryForList("SELECT id FROM offers WHERE listing_id = ? AND status = 'OPEN'",
                Long.class, listingId);
        for (Long id : ids) {
            if (id.equals(exceptOfferId)) {
                continue;
            }
            jdbc.update("UPDATE offers SET status = 'CLOSED', updated_at = CURRENT_TIMESTAMP WHERE id = ?", id);
            jdbc.update("INSERT INTO offer_events (offer_id, actor, action, message) VALUES (?, 'SYSTEM', 'CLOSE', ?)",
                    id, reason);
        }
    }

    private void event(long offerId, String actor, String action, BigDecimal price, BigDecimal qty, String message) {
        jdbc.update("""
                INSERT INTO offer_events (offer_id, actor, action, price_per_quintal, quantity_quintal, message)
                VALUES (?, ?, ?, ?, ?, ?)
                """, offerId, actor, action, price, qty, ListingService.blankToNull(message));
    }

    private long listingIdOf(long offerId) {
        List<Long> ids = jdbc.queryForList("SELECT listing_id FROM offers WHERE id = ?", Long.class, offerId);
        if (ids.isEmpty()) {
            throw notFound();
        }
        return ids.get(0);
    }

    private static long cropOf(Map<String, Object> listing) {
        return ((Number) listing.get("crop_id")).longValue();
    }

    /** The user who must hear about a move made by {@code side}. */
    private static long otherSide(Map<String, Object> offer, Map<String, Object> listing, String side) {
        return "BUYER".equals(side) ? ((Number) listing.get("farmer_id")).longValue()
                : ((Number) offer.get("buyer_id")).longValue();
    }

    private Map<String, Object> lockListing(long listingId) {
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT * FROM crop_listings WHERE id = ? FOR UPDATE",
                listingId);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "LISTING_NOT_FOUND", "Listing not found");
        }
        return rows.get(0);
    }

    private Map<String, Object> lockOffer(long offerId) {
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT * FROM offers WHERE id = ? FOR UPDATE", offerId);
        if (rows.isEmpty()) {
            throw notFound();
        }
        return rows.get(0);
    }

    /** BUYER or FARMER; anyone else gets "not found" (we don't reveal other people's offers). */
    private static String sideOf(Map<String, Object> offer, Map<String, Object> listing, Me.User user) {
        if (user.isBuyer() && ((Number) offer.get("buyer_id")).longValue() == user.id()) {
            return "BUYER";
        }
        if (user.isFarmer() && ((Number) listing.get("farmer_id")).longValue() == user.id()) {
            return "FARMER";
        }
        throw notFound();
    }

    private static void requireOpen(Map<String, Object> listing) {
        if (!"OPEN".equals(listing.get("status")) || ((BigDecimal) listing.get("remaining_quintal")).signum() <= 0) {
            throw new ApiException(HttpStatus.CONFLICT, "LISTING_NOT_OPEN", "This listing is no longer open");
        }
    }

    private static void requireQuantity(Map<String, Object> listing, BigDecimal qty) {
        if (qty.compareTo((BigDecimal) listing.get("remaining_quintal")) > 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "QUANTITY_TOO_HIGH",
                    "Only " + listing.get("remaining_quintal") + " quintal is left on this listing");
        }
    }

    private static void requireOfferOpen(Map<String, Object> offer) {
        if (!"OPEN".equals(offer.get("status"))) {
            throw new ApiException(HttpStatus.CONFLICT, "OFFER_NOT_OPEN", "This offer is already closed");
        }
    }

    private static void requireTurn(Map<String, Object> offer, String side) {
        if (side.equals(offer.get("last_action_by"))) {
            throw new ApiException(HttpStatus.CONFLICT, "NOT_YOUR_TURN", "Wait for the other side to answer");
        }
    }

    private static ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "OFFER_NOT_FOUND", "Offer not found");
    }

    private OfferDto map(ResultSet rs, Me.User user) throws SQLException {
        long id = rs.getLong("id");
        String side = user.isBuyer() ? "BUYER" : "FARMER";
        String status = rs.getString("status");
        String last = rs.getString("last_action_by");
        BigDecimal price = rs.getBigDecimal("price_per_quintal");
        BigDecimal qty = rs.getBigDecimal("quantity_quintal");
        long orderId = rs.getLong("order_id");
        Long order = rs.wasNull() ? null : orderId;
        List<OfferEvent> events = jdbc.query("""
                SELECT actor, action, price_per_quintal, quantity_quintal, message, created_at
                FROM offer_events WHERE offer_id = ? ORDER BY id
                """, (e, n) -> new OfferEvent(e.getString("actor"), e.getString("action"),
                e.getBigDecimal("price_per_quintal"), e.getBigDecimal("quantity_quintal"), e.getString("message"),
                e.getTimestamp("created_at").toInstant()), id);
        return new OfferDto(id, rs.getLong("listing_id"), rs.getString("crop_en"), rs.getString("crop_kn"),
                rs.getString("variety"), rs.getString("quality_grade"), rs.getString("village"),
                rs.getString("district_en"), rs.getString("district_kn"), rs.getBigDecimal("remaining_quintal"),
                rs.getBigDecimal("asking_price"), rs.getString("listing_status"), rs.getString("farmer_name"),
                rs.getString("buyer_name"), rs.getString("business_name"), price, qty,
                price.multiply(qty).setScale(2, RoundingMode.HALF_UP), last, status,
                "OPEN".equals(status) && !side.equals(last), order, rs.getTimestamp("updated_at").toInstant(), events);
    }
}
