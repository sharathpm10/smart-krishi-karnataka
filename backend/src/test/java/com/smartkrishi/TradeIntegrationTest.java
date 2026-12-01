package com.smartkrishi;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.smartkrishi.netreturn.DistanceService;
import com.smartkrishi.netreturn.DistanceService.GeoPoint;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/**
 * Phase 5 tests: listings, turn-based negotiation, orders (no overselling, cancel gives the
 * quantity back), transport requests (fare formula, one transporter wins), and who may do what.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TradeIntegrationTest {

    private static final AtomicLong PHONE = new AtomicLong(9733300000L);

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    // ------------------------------------------------------------ helpers

    private record Account(String token, String phone, long id) {
    }

    /** District 20 for everyone; buyers and transporters are made ACTIVE unless pending = true. */
    private Account register(String role, boolean pending) throws Exception {
        String phone = String.valueOf(PHONE.incrementAndGet());
        String extra = switch (role) {
            case "FARMER" -> "\"village\":\"Malur\"";
            case "BUYER" -> "\"businessName\":\"Kolar Traders\"";
            default -> "\"drivingLicenseNumber\":\"KA0520200001234\"";
        };
        String body = mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content("""
                        {"fullName":"%s Tester","phone":"%s","password":"Krishi2026","role":"%s",
                         "districtId":20,"preferredLanguage":"en",%s}
                        """.formatted(role, phone, role, extra)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long id = jdbc.queryForObject("SELECT id FROM users WHERE phone = ?", Long.class, phone);
        if (!pending) {
            jdbc.update("UPDATE users SET status = 'ACTIVE' WHERE id = ?", id);
        }
        return new Account(JsonPath.read(body, "$.token"), phone, id);
    }

    private Account register(String role) throws Exception {
        return register(role, false);
    }

    private void activate(Account a) {
        jdbc.update("UPDATE users SET status = 'ACTIVE' WHERE id = ?", a.id());
    }

    private ResultActions call(String method, String url, Account who, String json) throws Exception {
        var req = method.equals("GET") ? get(url) : post(url);
        if (json != null) {
            req = req.contentType(MediaType.APPLICATION_JSON).content(json);
        }
        return mvc.perform(req.header("Authorization", "Bearer " + who.token()));
    }

    private long cropId(String code) {
        return jdbc.queryForObject("SELECT id FROM crops WHERE code = ?", Long.class, code);
    }

    private long listing(Account farmer, double qty) throws Exception {
        String body = call("POST", "/api/farmer/listings", farmer, """
                {"cropId":%d,"variety":"Hybrid","qualityGrade":"A","quantityQuintal":%s,"askingPrice":2400,
                 "availableFrom":"%s","village":"Malur","notes":"Fresh"}
                """.formatted(cropId("TOMATO"), qty, LocalDate.now()))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    private long offer(Account buyer, long listingId, double price, double qty) throws Exception {
        String body = call("POST", "/api/buyer/listings/" + listingId + "/offers", buyer,
                "{\"pricePerQuintal\":%s,\"quantityQuintal\":%s,\"message\":\"Can collect tomorrow\"}".formatted(price, qty))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    private String terms(double price, double qty) {
        return "{\"pricePerQuintal\":%s,\"quantityQuintal\":%s}".formatted(price, qty);
    }

    private long orderOf(long offerId) {
        return jdbc.queryForObject("SELECT id FROM orders WHERE offer_id = ?", Long.class, offerId);
    }

    private BigDecimal remaining(long listingId) {
        return jdbc.queryForObject("SELECT remaining_quintal FROM crop_listings WHERE id = ?", BigDecimal.class, listingId);
    }

    // ------------------------------------------------------------ tests

    @Test
    void negotiationFollowsTurns_andAcceptCreatesOrderWithContacts() throws Exception {
        Account farmer = register("FARMER");
        Account buyer = register("BUYER", true);
        long listingId = listing(farmer, 50);

        // Pickup defaulted to the district centre (no farm location saved).
        Double lat = jdbc.queryForObject("SELECT pickup_lat FROM crop_listings WHERE id = ?", Double.class, listingId);
        assertEquals(jdbc.queryForObject("SELECT latitude FROM districts WHERE id = 20", Double.class), lat, 0.0001);

        // A buyer still waiting for verification cannot make offers.
        call("POST", "/api/buyer/listings/" + listingId + "/offers", buyer, terms(2000, 30))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ACCOUNT_NOT_VERIFIED"));
        activate(buyer);

        call("GET", "/api/buyer/listings?cropId=" + cropId("TOMATO"), buyer, null).andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id==" + listingId + ")].remainingQuintal").value(50.0));

        long offerId = offer(buyer, listingId, 2000, 30);
        call("POST", "/api/buyer/listings/" + listingId + "/offers", buyer, terms(2100, 30))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("OFFER_ALREADY_EXISTS"));
        call("POST", "/api/offers/" + offerId + "/counter", buyer, terms(2100, 30))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("NOT_YOUR_TURN"));

        // Farmer sees it is their turn and counters.
        call("GET", "/api/offers", farmer, null).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(offerId)).andExpect(jsonPath("$[0].myTurn").value(true))
                .andExpect(jsonPath("$[0].buyerBusiness").value("Kolar Traders"));
        call("POST", "/api/offers/" + offerId + "/counter", farmer, terms(2200, 30))
                .andExpect(status().isOk()).andExpect(jsonPath("$.myTurn").value(false))
                .andExpect(jsonPath("$.totalAmount").value(66000.0));
        call("POST", "/api/offers/" + offerId + "/accept", farmer, null)
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("NOT_YOUR_TURN"));

        // Buyer accepts the counter.
        String accepted = call("POST", "/api/offers/" + offerId + "/accept", buyer, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACCEPTED"))
                .andExpect(jsonPath("$.orderId").isNumber())
                .andReturn().getResponse().getContentAsString();
        assertEquals(List.of("OFFER", "COUNTER", "ACCEPT"), JsonPath.read(accepted, "$.events[*].action"));
        assertEquals(0, new BigDecimal("20").compareTo(remaining(listingId)));

        long orderId = orderOf(offerId);
        call("GET", "/api/orders/" + orderId, buyer, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalAmount").value(66000.0))
                .andExpect(jsonPath("$.counterpartRole").value("FARMER"))
                .andExpect(jsonPath("$.counterpartPhone").value(farmer.phone()));
        call("GET", "/api/orders", farmer, null).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].counterpartPhone").value(buyer.phone()))
                .andExpect(jsonPath("$[0].counterpartBusiness").value("Kolar Traders"));
        assertEquals(1, jdbc.queryForObject(
                "SELECT COUNT(*) FROM audit_logs WHERE action = 'OFFER_ACCEPTED' AND target_id = ?", Integer.class, orderId));
    }

    @Test
    void cannotSellMoreThanListed_andSoldOutClosesOtherOffers() throws Exception {
        Account farmer = register("FARMER");
        Account a = register("BUYER");
        Account b = register("BUYER");
        Account c = register("BUYER");
        long listingId = listing(farmer, 10);

        call("POST", "/api/buyer/listings/" + listingId + "/offers", a, terms(2000, 11))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("QUANTITY_TOO_HIGH"));
        long offerA = offer(a, listingId, 2000, 8);
        long offerB = offer(b, listingId, 2100, 5);
        long offerC = offer(c, listingId, 1500, 1);

        call("POST", "/api/offers/" + offerA + "/accept", farmer, null).andExpect(status().isOk());
        assertEquals(0, new BigDecimal("2").compareTo(remaining(listingId)));
        // Only 2 q left: B's 5 q cannot be accepted ...
        call("POST", "/api/offers/" + offerB + "/accept", farmer, null)
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("QUANTITY_TOO_HIGH"));
        // ... so the farmer counters with 2 q and B accepts: the listing is SOLD.
        call("POST", "/api/offers/" + offerB + "/counter", farmer, terms(2100, 2)).andExpect(status().isOk());
        call("POST", "/api/offers/" + offerB + "/accept", b, null).andExpect(status().isOk());
        assertEquals(0, BigDecimal.ZERO.compareTo(remaining(listingId)));
        assertEquals("SOLD", jdbc.queryForObject("SELECT status FROM crop_listings WHERE id = ?", String.class, listingId));
        assertEquals("CLOSED", jdbc.queryForObject("SELECT status FROM offers WHERE id = ?", String.class, offerC));

        call("GET", "/api/buyer/listings", c, null).andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id==" + listingId + ")]").isEmpty());
        call("POST", "/api/buyer/listings/" + listingId + "/offers", c, terms(2000, 1))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("LISTING_NOT_OPEN"));
        assertEquals(new BigDecimal("2.00"), jdbc.queryForObject(
                "SELECT SUM(quantity_quintal) - 8 FROM orders WHERE listing_id = ?", BigDecimal.class, listingId)
                .setScale(2, RoundingMode.HALF_UP));
    }

    @Test
    void cancellingAnOrderGivesTheQuantityBack_andWithdrawClosesOffers() throws Exception {
        Account farmer = register("FARMER");
        Account buyer = register("BUYER");
        Account other = register("BUYER");
        long listingId = listing(farmer, 5);
        long offerId = offer(buyer, listingId, 2500, 5);
        call("POST", "/api/offers/" + offerId + "/accept", farmer, null).andExpect(status().isOk());
        assertEquals("SOLD", jdbc.queryForObject("SELECT status FROM crop_listings WHERE id = ?", String.class, listingId));

        long orderId = orderOf(offerId);
        call("POST", "/api/orders/" + orderId + "/cancel", other, "{\"reason\":\"x\"}")
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("ORDER_NOT_FOUND"));
        call("POST", "/api/orders/" + orderId + "/cancel", farmer, "{\"reason\":\"Rain damaged the crop\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.cancelReason").value("Cancelled by the farmer: Rain damaged the crop"));
        assertEquals("OPEN", jdbc.queryForObject("SELECT status FROM crop_listings WHERE id = ?", String.class, listingId));
        assertEquals(0, new BigDecimal("5").compareTo(remaining(listingId)));
        call("POST", "/api/orders/" + orderId + "/cancel", buyer, null)
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ORDER_NOT_CANCELLABLE"));

        long otherOffer = offer(other, listingId, 2300, 2);
        call("POST", "/api/offers/" + otherOffer + "/withdraw", farmer, null)
                .andExpect(status().isForbidden());
        call("POST", "/api/farmer/listings/" + listingId + "/withdraw", farmer, null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("WITHDRAWN"))
                .andExpect(jsonPath("$.openOffers").value(0));
        assertEquals("CLOSED", jdbc.queryForObject("SELECT status FROM offers WHERE id = ?", String.class, otherOffer));
    }

    @Test
    void transportFareIsFixedByFormula_andOnlyOneTransporterGetsTheTrip() throws Exception {
        Account farmer = register("FARMER");
        Account buyer = register("BUYER");
        long listingId = listing(farmer, 50);
        long offerId = offer(buyer, listingId, 2000, 50);
        call("POST", "/api/offers/" + offerId + "/accept", farmer, null).andExpect(status().isOk());
        long orderId = orderOf(offerId);
        long kolarApmc = jdbc.queryForObject("SELECT id FROM markets WHERE code = 'KLR-APMC'", Long.class);

        call("POST", "/api/orders/" + orderId + "/transport", buyer, "{\"vehicleType\":\"MINI_TRUCK\",\"ratePerKm\":30}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("DROP_REQUIRED"));
        String body = call("POST", "/api/orders/" + orderId + "/transport", buyer,
                "{\"vehicleType\":\"MINI_TRUCK\",\"ratePerKm\":30,\"dropMarketId\":" + kolarApmc + "}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.transport.status").value("OPEN"))
                .andExpect(jsonPath("$.transport.trips").value(2))              // ceil(50 / 40)
                .andExpect(jsonPath("$.transport.distanceMethod").value("ESTIMATE"))
                .andReturn().getResponse().getContentAsString();

        // fare = trips x km x rate, with km = straight line x 1.3, rounded to 0.1 km
        GeoPoint pickup = new GeoPoint(
                jdbc.queryForObject("SELECT latitude FROM districts WHERE id = 20", Double.class),
                jdbc.queryForObject("SELECT longitude FROM districts WHERE id = 20", Double.class));
        GeoPoint drop = new GeoPoint(13.1367, 78.1292);
        BigDecimal km = BigDecimal.valueOf(DistanceService.haversineKm(pickup, drop) * 1.3).setScale(1, RoundingMode.HALF_UP);
        double expectedFare = km.multiply(BigDecimal.valueOf(60)).doubleValue();
        assertEquals(km.doubleValue(), ((Number) JsonPath.read(body, "$.transport.distanceKm")).doubleValue(), 0.001);
        assertEquals(expectedFare, ((Number) JsonPath.read(body, "$.transport.fare")).doubleValue(), 0.001);
        long requestId = ((Number) JsonPath.read(body, "$.transport.id")).longValue();

        call("POST", "/api/orders/" + orderId + "/transport", farmer,
                "{\"vehicleType\":\"TRUCK\",\"ratePerKm\":40,\"dropMarketId\":" + kolarApmc + "}")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("TRANSPORT_EXISTS"));

        // Transporters: pending ones see nothing; vehicles are validated and unique.
        Account t1 = register("TRANSPORTER", true);
        Account t2 = register("TRANSPORTER");
        call("GET", "/api/transport/requests/open", t1, null)
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ACCOUNT_NOT_VERIFIED"));
        activate(t1);
        call("POST", "/api/transport/vehicles", t1,
                "{\"vehicleType\":\"MINI_TRUCK\",\"registrationNumber\":\"HELLO\",\"capacityQuintal\":40}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_REGISTRATION"));
        String small = call("POST", "/api/transport/vehicles", t1,
                "{\"vehicleType\":\"PICKUP\",\"registrationNumber\":\"ka-05 ab 1234\",\"capacityQuintal\":15}")
                .andExpect(status().isCreated()).andExpect(jsonPath("$.registrationNumber").value("KA05AB1234"))
                .andReturn().getResponse().getContentAsString();
        call("POST", "/api/transport/vehicles", t2,
                "{\"vehicleType\":\"PICKUP\",\"registrationNumber\":\"KA05AB1234\",\"capacityQuintal\":15}")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("REGISTRATION_EXISTS"));
        String big = call("POST", "/api/transport/vehicles", t1,
                "{\"vehicleType\":\"MINI_TRUCK\",\"registrationNumber\":\"KA07C4321\",\"capacityQuintal\":40}")
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String t2Vehicle = call("POST", "/api/transport/vehicles", t2,
                "{\"vehicleType\":\"TRUCK\",\"registrationNumber\":\"KA01MN9999\",\"capacityQuintal\":90}")
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();

        // Open list: no phone numbers or exact points before accepting.
        String open = call("GET", "/api/transport/requests/open", t1, null).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        java.util.Map<String, Object> seen =
                JsonPath.<List<java.util.Map<String, Object>>>read(open, "$[?(@.id==" + requestId + ")]").get(0);
        assertEquals(expectedFare, ((Number) seen.get("fare")).doubleValue(), 0.001);
        assertEquals(null, seen.get("farmerPhone"));
        assertEquals(null, seen.get("buyerPhone"));
        assertEquals(null, seen.get("pickupLat"));

        // 2 trips x 15 q = 30 q < 50 q: too small.
        call("POST", "/api/transport/requests/" + requestId + "/accept", t1,
                "{\"vehicleId\":" + JsonPath.read(small, "$.id") + "}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VEHICLE_TOO_SMALL"));
        call("POST", "/api/transport/requests/" + requestId + "/accept", t1,
                "{\"vehicleId\":" + JsonPath.read(big, "$.id") + "}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ACCEPTED"))
                .andExpect(jsonPath("$.farmerPhone").value(farmer.phone()))
                .andExpect(jsonPath("$.buyerPhone").value(buyer.phone()))
                .andExpect(jsonPath("$.directionsUrl").value(org.hamcrest.Matchers.startsWith("https://www.openstreetmap.org/directions")));
        call("POST", "/api/transport/requests/" + requestId + "/accept", t2,
                "{\"vehicleId\":" + JsonPath.read(t2Vehicle, "$.id") + "}")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("TRANSPORT_TAKEN"));

        // The order now shows the transporter; after pickup it can't be cancelled.
        call("GET", "/api/orders/" + orderId, farmer, null)
                .andExpect(jsonPath("$.transport.status").value("ACCEPTED"))
                .andExpect(jsonPath("$.transport.vehicleRegistration").value("KA07C4321"))
                .andExpect(jsonPath("$.transport.transporterPhone").value(t1.phone()));
        call("POST", "/api/transport/jobs/" + requestId + "/delivered", t1, null)
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("INVALID_STATE"));
        call("POST", "/api/transport/jobs/" + requestId + "/picked-up", t2, null)
                .andExpect(status().isNotFound());
        call("POST", "/api/transport/jobs/" + requestId + "/picked-up", t1, null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PICKED_UP"));
        call("POST", "/api/orders/" + orderId + "/cancel", buyer, null)
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ORDER_NOT_CANCELLABLE"));
        call("POST", "/api/transport/jobs/" + requestId + "/delivered", t1, null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("DELIVERED"));
        call("POST", "/api/orders/" + orderId + "/delivered", farmer, null).andExpect(status().isForbidden());
        call("POST", "/api/orders/" + orderId + "/delivered", buyer, null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("DELIVERED"));
        call("GET", "/api/transport/jobs", t1, null).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(requestId));
    }

    @Test
    void rolesAreEnforced_andInputIsValidated() throws Exception {
        Account farmer = register("FARMER");
        Account stranger = register("FARMER");
        Account buyer = register("BUYER");
        Account transporter = register("TRANSPORTER");
        long listingId = listing(farmer, 10);
        long offerId = offer(buyer, listingId, 2000, 5);

        call("POST", "/api/farmer/listings", buyer, "{}").andExpect(status().isForbidden());
        call("GET", "/api/buyer/listings", farmer, null).andExpect(status().isForbidden());
        call("GET", "/api/transport/vehicles", buyer, null).andExpect(status().isForbidden());
        call("GET", "/api/orders", transporter, null).andExpect(status().isForbidden());
        call("POST", "/api/offers/" + offerId + "/accept", stranger, null)
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("OFFER_NOT_FOUND"));
        call("POST", "/api/farmer/listings/" + listingId + "/withdraw", stranger, null)
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("LISTING_NOT_FOUND"));
        mvc.perform(get("/api/offers")).andExpect(status().isUnauthorized());

        call("POST", "/api/farmer/listings", farmer, """
                {"cropId":%d,"qualityGrade":"Z","quantityQuintal":0,"availableFrom":"%s","village":" "}
                """.formatted(cropId("TOMATO"), LocalDate.now()))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors.length()").value(3));

        // A buyer suspended after making an offer cannot get the deal accepted.
        jdbc.update("UPDATE users SET status = 'SUSPENDED' WHERE id = ?", buyer.id());
        call("POST", "/api/offers/" + offerId + "/accept", farmer, null)
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("COUNTERPART_NOT_ACTIVE"));
        call("POST", "/api/offers/" + offerId + "/reject", farmer, null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("REJECTED"));
        assertTrue(jdbc.queryForObject("SELECT COUNT(*) FROM orders WHERE offer_id = ?", Integer.class, offerId) == 0);
    }
}
