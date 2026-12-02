package com.smartkrishi;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/** Phase 7: notifications, price alerts, analytics and CSV reports. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AlertsAnalyticsReportsIntegrationTest {

    private static final LocalDate TODAY = LocalDate.now(ZoneId.of("Asia/Kolkata"));

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    // ------------------------------------------------------------ helpers

    private String register(String phone, String name, String role, boolean activate) throws Exception {
        String extra = role.equals("FARMER") ? "\"village\":\"Hosur\"" : "\"businessName\":\"Alert Traders\"";
        String body = mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content("""
                        {"fullName":"%s","phone":"%s","password":"Krishi2026","role":"%s",
                         "districtId":%d,"preferredLanguage":"en",%s}
                        """.formatted(name, phone, role, districtId("KLR"), extra)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        if (activate) {
            jdbc.update("UPDATE users SET status = 'ACTIVE' WHERE phone = ?", phone);
        }
        return JsonPath.read(body, "$.token");
    }

    private String admin() throws Exception {
        return JsonPath.read(mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"phone\":\"9000000001\",\"password\":\"AdminPass2026\"}")).andReturn().getResponse()
                .getContentAsString(), "$.token");
    }

    private long districtId(String code) {
        return jdbc.queryForObject("SELECT id FROM districts WHERE code = ?", Long.class, code);
    }

    private long id(String table, String code) {
        return jdbc.queryForObject("SELECT id FROM " + table + " WHERE code = ?", Long.class, code);
    }

    private static String bearer(String token) {
        return "Bearer " + token;
    }

    /** A complete deal: listing, offer, counter by the farmer, accept by the buyer. Returns the order id. */
    private long deal(String farmer, String buyer, String crop, int qty, int price) throws Exception {
        String listing = mvc.perform(post("/api/farmer/listings").header("Authorization", bearer(farmer))
                        .contentType(MediaType.APPLICATION_JSON).content("""
                        {"cropId":%d,"qualityGrade":"A","quantityQuintal":%d,"availableFrom":"%s","village":"Hosur"}
                        """.formatted(id("crops", crop), qty, TODAY)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String offer = mvc.perform(post("/api/buyer/listings/" + JsonPath.read(listing, "$.id") + "/offers")
                        .header("Authorization", bearer(buyer)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"pricePerQuintal\":%d,\"quantityQuintal\":%d}".formatted(price - 100, qty)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        Object offerId = JsonPath.read(offer, "$.id");
        mvc.perform(post("/api/offers/" + offerId + "/counter").header("Authorization", bearer(farmer))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"pricePerQuintal\":%d,\"quantityQuintal\":%d}".formatted(price, qty)))
                .andExpect(status().isOk());
        mvc.perform(post("/api/offers/" + offerId + "/accept").header("Authorization", bearer(buyer)))
                .andExpect(status().isOk());
        return jdbc.queryForObject("SELECT id FROM orders WHERE offer_id = ?", Long.class, offerId);
    }

    private void upload(String admin, String csvRows) throws Exception {
        String csv = "price_date,market_code,crop_code,variety,min_price,max_price,modal_price,arrival_quintal\n" + csvRows;
        mvc.perform(multipart("/api/admin/prices/import")
                        .file(new MockMultipartFile("file", "a.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8)))
                        .param("sourceCode", "KSAMB").param("sourceReference", "Alert test data")
                        .header("Authorization", bearer(admin)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.ok").value(true));
    }

    private List<Map<String, Object>> notifications(String token) throws Exception {
        String body = mvc.perform(get("/api/notifications").header("Authorization", bearer(token)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.items");
    }

    // ------------------------------------------------------------ tests

    @Test
    void eachDealStepNotifiesTheOtherSide_andOnlyTheOwnerCanReadIt() throws Exception {
        String farmer = register("9755500101", "Notify Farmer", "FARMER", true);
        String buyer = register("9755500102", "Notify Buyer", "BUYER", true);
        long orderId = deal(farmer, buyer, "ONION", 12, 1800);

        List<Map<String, Object>> f = notifications(farmer);
        List<Map<String, Object>> b = notifications(buyer);
        // newest first: farmer heard "offer received" then "accepted"; buyer heard "countered"
        assertEquals(List.of("OFFER_ACCEPTED", "OFFER_RECEIVED"), f.stream().map(n -> n.get("type")).toList());
        assertEquals(List.of("OFFER_COUNTERED"), b.stream().map(n -> n.get("type")).toList());
        Map<String, Object> accepted = f.get(0);
        assertEquals("Onion", accepted.get("cropNameEn"));
        assertEquals(1800.0, ((Number) accepted.get("price")).doubleValue());
        assertEquals(12.0, ((Number) accepted.get("quantity")).doubleValue());
        assertEquals(orderId, ((Number) accepted.get("refId")).longValue());
        assertEquals(1700.0, ((Number) f.get(1).get("price")).doubleValue());   // the buyer's first offer

        mvc.perform(get("/api/notifications/unread-count").header("Authorization", bearer(farmer)))
                .andExpect(jsonPath("$.unread").value(2));
        // the buyer cannot mark the farmer's notification as read
        mvc.perform(post("/api/notifications/" + accepted.get("id") + "/read").header("Authorization", bearer(buyer)))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/notifications/" + accepted.get("id") + "/read").header("Authorization", bearer(farmer)))
                .andExpect(status().isNoContent());
        mvc.perform(post("/api/notifications/read-all").header("Authorization", bearer(farmer)))
                .andExpect(jsonPath("$.marked").value(1));
        mvc.perform(get("/api/notifications/unread-count").header("Authorization", bearer(farmer)))
                .andExpect(jsonPath("$.unread").value(0));

        // cancelling tells the other side; the admin verifying an account tells that user
        mvc.perform(post("/api/orders/" + orderId + "/cancel").header("Authorization", bearer(buyer))
                .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"test\"}")).andExpect(status().isOk());
        assertEquals("ORDER_CANCELLED", notifications(farmer).get(0).get("type"));

        String pending = register("9755500103", "Pending Buyer", "BUYER", false);
        long pendingId = jdbc.queryForObject("SELECT id FROM users WHERE phone = '9755500103'", Long.class);
        mvc.perform(patch("/api/admin/users/" + pendingId + "/status").header("Authorization", bearer(admin()))
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"ACTIVE\"}")).andExpect(status().isOk());
        assertEquals("ACCOUNT_ACTIVE", notifications(pending).get(0).get("type"));
    }

    @Test
    void priceAlertsFireOncePerPriceDay_onlyForRecentPrices_andOnlyForTheirMarket() throws Exception {
        String farmer = register("9755500201", "Alert Farmer", "FARMER", true);
        String other = register("9755500202", "Other Farmer", "FARMER", true);
        String admin = admin();
        long tomato = id("crops", "JOWAR");
        String kolarAlert = mvc.perform(post("/api/alerts").header("Authorization", bearer(farmer))
                        .contentType(MediaType.APPLICATION_JSON).content("""
                        {"cropId":%d,"marketId":%d,"direction":"ABOVE","thresholdPrice":2900}
                        """.formatted(tomato, id("markets", "KLR-APMC"))))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.marketNameEn").value("Kolar APMC"))
                .andReturn().getResponse().getContentAsString();
        mvc.perform(post("/api/alerts").header("Authorization", bearer(farmer)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"cropId\":%d,\"direction\":\"BELOW\",\"thresholdPrice\":300}".formatted(tomato)))
                .andExpect(status().isCreated());

        // 1. old prices (10 days ago) above the line do not fire
        upload(admin, TODAY.minusDays(10) + ",KLR-APMC,JOWAR,Alert old,3000,3400,3200,5\n");
        assertTrue(notifications(farmer).isEmpty());
        // 2. another market above the line does not fire the Kolar alert
        upload(admin, TODAY + ",MYS-APMC,JOWAR,Alert mys,3000,3400,3300,5\n");
        assertTrue(notifications(farmer).isEmpty());
        // 3. Kolar today above the line fires, with the price and the alert's line
        upload(admin, TODAY + ",KLR-APMC,JOWAR,Alert one,2800,3200,3000,5\n");
        List<Map<String, Object>> n = notifications(farmer);
        assertEquals(1, n.size());
        assertEquals("PRICE_ALERT", n.get(0).get("type"));
        assertEquals("Kolar APMC", n.get(0).get("marketNameEn"));
        assertEquals(3000.0, ((Number) n.get(0).get("price")).doubleValue());
        assertEquals("ABOVE", n.get(0).get("alertDirection"));
        assertEquals(2900.0, ((Number) n.get(0).get("alertThreshold")).doubleValue());
        assertEquals(false, n.get(0).get("demo"));
        // 4. another upload for the same day does not fire again
        upload(admin, TODAY + ",KLR-APMC,JOWAR,Alert two,2900,3300,3100,5\n");
        assertEquals(1, notifications(farmer).size());
        // the "any market, below 300" alert never fired
        assertTrue(notifications(farmer).stream().noneMatch(x -> "BELOW".equals(x.get("alertDirection"))));

        // owners only; limits and bad input
        Object alertId = JsonPath.read(kolarAlert, "$.id");
        mvc.perform(delete("/api/alerts/" + alertId).header("Authorization", bearer(other))).andExpect(status().isNotFound());
        mvc.perform(delete("/api/alerts/" + alertId).header("Authorization", bearer(farmer))).andExpect(status().isNoContent());
        mvc.perform(get("/api/alerts").header("Authorization", bearer(farmer))).andExpect(jsonPath("$.length()").value(1));
        mvc.perform(post("/api/alerts").header("Authorization", bearer(farmer)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"cropId\":%d,\"direction\":\"SIDEWAYS\",\"thresholdPrice\":300}".formatted(tomato)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("DIRECTION_INVALID"));
        for (int i = 0; i < 9; i++) {
            mvc.perform(post("/api/alerts").header("Authorization", bearer(farmer)).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"cropId\":%d,\"direction\":\"ABOVE\",\"thresholdPrice\":%d}".formatted(tomato, 5000 + i)))
                    .andExpect(status().isCreated());
        }
        mvc.perform(post("/api/alerts").header("Authorization", bearer(farmer)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"cropId\":%d,\"direction\":\"ABOVE\",\"thresholdPrice\":9999}".formatted(tomato)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("TOO_MANY_ALERTS"));
    }

    @Test
    void analyticsAddUpTheDeals_andEachRoleSeesOnlyItsOwn() throws Exception {
        String farmer = register("9755500301", "Stats Farmer", "FARMER", true);
        String buyer = register("9755500302", "Stats Buyer", "BUYER", true);
        String admin = admin();
        upload(admin, TODAY.minusDays(1) + ",KLR-APMC,GREENGRAM,Stats,3000,3400,3200,5\n"
                + TODAY.minusDays(1) + ",MDY-APMC,GREENGRAM,Stats,3200,3600,3400,5\n");
        deal(farmer, buyer, "GREENGRAM", 10, 3500);
        deal(farmer, buyer, "GREENGRAM", 20, 3200);

        String body = mvc.perform(get("/api/farmer/analytics?days=30").header("Authorization", bearer(farmer)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.orders.byStatus.CONFIRMED").value(2))
                .andExpect(jsonPath("$.orders.value").value(99000))         // 10 x 3500 + 20 x 3200
                .andExpect(jsonPath("$.orders.quantity").value(30.0))
                .andReturn().getResponse().getContentAsString();
        Map<String, Object> ragi = JsonPath.<List<Map<String, Object>>>read(body, "$.byCrop").get(0);
        assertEquals("Green gram", ragi.get("cropNameEn"));
        assertEquals(3300.0, ((Number) ragi.get("avgPrice")).doubleValue());        // 99000 / 30
        assertEquals(3300.0, ((Number) ragi.get("marketAvgPrice")).doubleValue());  // (3200 + 3400) / 2
        assertEquals("REAL", ragi.get("marketPriceBasis"));
        assertEquals(0.0, ((Number) ragi.get("diffPercent")).doubleValue());
        List<Map<String, Object>> daily = JsonPath.read(body, "$.daily");
        assertEquals(30, daily.size());
        assertEquals(2, ((Number) daily.get(29).get("orders")).intValue());

        mvc.perform(get("/api/buyer/analytics?days=30").header("Authorization", bearer(buyer)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.orders.value").value(99000));
        mvc.perform(get("/api/admin/analytics?days=30").header("Authorization", bearer(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.users.byRole.ADMIN").value(1))
                .andExpect(jsonPath("$.trade.avgStepsToDeal").isNumber())
                .andExpect(jsonPath("$.prices.realRows").isNumber());
        mvc.perform(get("/api/buyer/analytics").header("Authorization", bearer(farmer))).andExpect(status().isForbidden());
        mvc.perform(get("/api/transport/analytics").header("Authorization", bearer(farmer))).andExpect(status().isForbidden());
        String body2 = mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content("""
                {"fullName":"Stats Truck","phone":"9755500303","password":"Truck2026x","role":"TRANSPORTER",
                 "districtId":20,"preferredLanguage":"en","drivingLicenseNumber":"KA0520210012345"}
                """)).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        mvc.perform(get("/api/transport/analytics").header("Authorization", bearer(JsonPath.read(body2, "$.token"))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.vehicles").value(0))
                .andExpect(jsonPath("$.deliveredFareTotal").value(0));
        mvc.perform(get("/api/admin/analytics").header("Authorization", bearer(buyer))).andExpect(status().isForbidden());
    }

    @Test
    void csvReportsAreDownloads_withoutPhones_andWithFormulaTextDefused() throws Exception {
        String farmer = register("9755500401", "=HYPERLINK(\\\"http://evil\\\")", "FARMER", true);
        String buyer = register("9755500402", "Report Buyer", "BUYER", true);
        String otherFarmer = register("9755500403", "Other Report Farmer", "FARMER", true);
        long mine = deal(farmer, buyer, "MAIZE", 5, 2100);
        long notMine = deal(otherFarmer, buyer, "MAIZE", 6, 2150);
        String admin = admin();

        String all = mvc.perform(get("/api/admin/reports/orders.csv?days=7").header("Authorization", bearer(admin)))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.startsWith("attachment;")))
                .andExpect(header().string("Content-Type", org.hamcrest.Matchers.startsWith("text/csv")))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertTrue(all.startsWith("﻿order_id,"), "header row with BOM");
        assertTrue(all.contains("\"'=HYPERLINK(\"\"http://evil\"\")\""), "formula is turned into text: " + all);
        assertFalse(all.contains("9755500401"), "no phone numbers in reports");
        assertTrue(all.contains("\r\n" + mine + ",") && all.contains("\r\n" + notMine + ","));

        String own = mvc.perform(get("/api/farmer/reports/orders.csv").header("Authorization", bearer(farmer)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertTrue(own.contains("\r\n" + mine + ","));
        assertFalse(own.contains("\r\n" + notMine + ","), "a farmer sees only their own orders");

        String users = mvc.perform(get("/api/admin/reports/users.csv").header("Authorization", bearer(admin)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertFalse(users.contains("9755500402") || users.contains("$2a$"), "no phones or password hashes");
        mvc.perform(get("/api/admin/reports/prices.csv").header("Authorization", bearer(admin)))
                .andExpect(status().isOk());
        mvc.perform(get("/api/admin/reports/users.csv").header("Authorization", bearer(farmer)))
                .andExpect(status().isForbidden());
    }
}
