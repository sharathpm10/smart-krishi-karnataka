package com.smartkrishi;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.smartkrishi.netreturn.DistanceService;
import com.smartkrishi.netreturn.DistanceService.GeoPoint;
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
import org.springframework.test.web.servlet.ResultActions;

/**
 * Phase 4 tests: the net-return formula (checked by hand), ranking, filters (distance and
 * price age), real data preferred over DEMO, input limits, locations and who may change them.
 * Uses crop SUNFLOWER only, so other test classes don't interfere. No OSRM is set in tests,
 * so distances are the straight-line estimate x 1.3.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class NetReturnIntegrationTest {

    private static final String HEADER =
            "price_date,market_code,crop_code,variety,min_price,max_price,modal_price,arrival_quintal\n";
    private static final GeoPoint KOLAR = new GeoPoint(13.1367, 78.1292);
    private static final GeoPoint CHIKKABALLAPUR = new GeoPoint(13.4355, 77.7315);

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    private static boolean uploaded;

    private static LocalDate daysAgo(int n) {
        return LocalDate.now(ZoneId.of("Asia/Kolkata")).minusDays(n);
    }

    private String token(String phone, String password) throws Exception {
        String body = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\":\"" + phone + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.token");
    }

    private String register(String phone, String role) throws Exception {
        String extra = role.equals("FARMER") ? "\"village\":\"Malur\"" : "\"businessName\":\"Test Traders\"";
        String body = mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content("""
                        {"fullName":"Net Tester","phone":"%s","password":"Krishi2026","role":"%s",
                         "districtId":20,"preferredLanguage":"en",%s}
                        """.formatted(phone, role, extra)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.token");
    }

    private void upload(String admin, String source, String csv) throws Exception {
        mvc.perform(multipart("/api/admin/prices/import")
                        .file(new MockMultipartFile("file", "s.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8)))
                        .param("sourceCode", source).param("sourceReference", "Net-return test data")
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.ok").value(true));
    }

    /** Sunflower prices, uploaded once for all tests in this class. */
    private synchronized void ensurePrices() throws Exception {
        if (uploaded) {
            return;
        }
        String admin = token("9000000001", "AdminPass2026");
        upload(admin, "AGMARKNET", HEADER
                + daysAgo(0) + ",KLR-APMC,SUNFLOWER,Local,4500,5500,5000,30\n"
                + daysAgo(1) + ",CBP-APMC,SUNFLOWER,Local,4800,5600,5300,20\n"
                + daysAgo(0) + ",BLR-APMC,SUNFLOWER,Local,5200,6000,5600,50\n"
                + daysAgo(10) + ",MYS-APMC,SUNFLOWER,Local,5500,7000,6500,10\n"); // too old with maxPriceAgeDays 7
        upload(admin, "DEMO", HEADER
                + daysAgo(0) + ",KLR-APMC,SUNFLOWER,Local,9000,9999,9999,1\n"); // must lose to the real price
        uploaded = true;
    }

    private long cropId() {
        return jdbc.queryForObject("select id from crops where code = 'SUNFLOWER'", Long.class);
    }

    private String request(double lat, double lng, int maxKm) {
        return """
                {"cropId":%d,"quantityQuintal":20,"originLat":%s,"originLng":%s,
                 "vehicleCapacityQuintal":15,"transportRatePerKm":22,"loadingPerQuintal":15,
                 "marketFeePercent":1,"commissionPercent":2,"otherCostsPerTrip":100,
                 "maxDistanceKm":%d,"maxPriceAgeDays":7}
                """.formatted(cropId(), lat, lng, maxKm);
    }

    private ResultActions estimate(String token, String json) throws Exception {
        return mvc.perform(post("/api/net-return/estimate").contentType(MediaType.APPLICATION_JSON).content(json)
                .header("Authorization", "Bearer " + token));
    }

    @Test
    void formulaMatchesHandCalculation_andMarketsAreRankedByNetReturn() throws Exception {
        ensurePrices();
        String farmer = register("9822200001", "FARMER");
        String body = estimate(farmer, request(KOLAR.lat(), KOLAR.lng(), 200))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.distanceMethod").value("ESTIMATE"))
                .andExpect(jsonPath("$.results.length()").value(3))       // MYS price is 10 days old
                .andExpect(jsonPath("$.skipped.noPriceRecently").value(1))
                .andExpect(jsonPath("$.anyDemo").value(false))            // real price beat the DEMO row
                .andReturn().getResponse().getContentAsString();

        // Kolar APMC: start point is the market itself, so distance and transport are 0.
        // 20 q x Rs 5000 = 100000; loading 20 x 15 = 300; fee 1% = 1000; commission 2% = 2000;
        // trips = ceil(20 / 15) = 2, other = 2 x 100 = 200; total 3500; net 96500; per quintal 4825.
        // If only the MIN price (4500): 90000 x 0.97 - 500 = 86800. MAX (5500): 110000 x 0.97 - 500 = 106200.
        Map<String, Object> klr = JsonPath.<List<Map<String, Object>>>read(body, "$.results[?(@.marketCode=='KLR-APMC')]").get(0);
        assertEquals(0.0, ((Number) klr.get("distanceKm")).doubleValue());
        assertEquals("AGMARKNET", klr.get("sourceCode"));
        assertEquals(2, klr.get("trips"));
        assertEquals(100000, ((Number) klr.get("grossValue")).intValue());
        assertEquals(0, ((Number) klr.get("transportCost")).intValue());
        assertEquals(300, ((Number) klr.get("loadingCost")).intValue());
        assertEquals(1000, ((Number) klr.get("marketFee")).intValue());
        assertEquals(2000, ((Number) klr.get("commission")).intValue());
        assertEquals(200, ((Number) klr.get("otherCosts")).intValue());
        assertEquals(3500, ((Number) klr.get("totalCosts")).intValue());
        assertEquals(96500, ((Number) klr.get("netReturn")).intValue());
        assertEquals(4825, ((Number) klr.get("netPerQuintal")).intValue());
        assertEquals(86800, ((Number) klr.get("netIfMinPrice")).intValue());
        assertEquals(106200, ((Number) klr.get("netIfMaxPrice")).intValue());
        assertEquals(0, ((Number) klr.get("differenceVsNearest")).intValue());
        assertEquals(true, klr.get("locationApproximate"));
        // the market's own location is sent too, for the map
        assertEquals(KOLAR.lat(), ((Number) klr.get("latitude")).doubleValue(), 1e-9);
        assertEquals(KOLAR.lng(), ((Number) klr.get("longitude")).doubleValue(), 1e-9);

        // Chikkaballapur APMC: transport = 2 trips x (straight line x 1.3) km x Rs 22.
        double km = DistanceService.haversineKm(KOLAR, CHIKKABALLAPUR) * 1.3;
        Map<String, Object> cbp = JsonPath.<List<Map<String, Object>>>read(body, "$.results[?(@.marketCode=='CBP-APMC')]").get(0);
        assertEquals(Math.round(2 * km * 22), ((Number) cbp.get("transportCost")).longValue());
        long expectedNet = Math.round(20 * 5300 - (2 * km * 22 + 300 + 1060 + 2120 + 200));
        assertTrue(Math.abs(expectedNet - ((Number) cbp.get("netReturn")).longValue()) <= 1);
        assertEquals(((Number) cbp.get("netReturn")).longValue() - 96500,
                ((Number) cbp.get("differenceVsNearest")).longValue());

        // Ranked from highest to lowest net return; nearest market is Kolar.
        List<Number> nets = JsonPath.read(body, "$.results[*].netReturn");
        for (int i = 1; i < nets.size(); i++) {
            assertTrue(nets.get(i - 1).longValue() >= nets.get(i).longValue());
        }
        Number nearest = JsonPath.read(body, "$.nearestMarketId");
        assertEquals(jdbc.queryForObject("select id from markets where code='KLR-APMC'", Long.class), nearest.longValue());
    }

    @Test
    void maxDistanceLeavesOutFarMarkets() throws Exception {
        ensurePrices();
        String farmer = register("9822200002", "FARMER");
        estimate(farmer, request(KOLAR.lat(), KOLAR.lng(), 75))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results.length()").value(2))      // Kolar (0 km) and Chikkaballapur (about 71 km); Bengaluru is about 79 km
                .andExpect(jsonPath("$.results[?(@.marketCode=='BLR-APMC')]").isEmpty())
                .andExpect(jsonPath("$.skipped.tooFar").value(1));
    }

    @Test
    void badInputIsRejectedWithFieldCodes_andLoginIsRequired() throws Exception {
        ensurePrices();
        String farmer = register("9822200003", "FARMER");
        estimate(farmer, request(25.0, 78.1, 200))   // north of Karnataka
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("originLat"))
                .andExpect(jsonPath("$.fieldErrors[0].code").value("OUT_OF_KARNATAKA"));
        estimate(farmer, request(KOLAR.lat(), KOLAR.lng(), 200).replace("\"quantityQuintal\":20", "\"quantityQuintal\":0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("quantityQuintal"));
        estimate(farmer, request(KOLAR.lat(), KOLAR.lng(), 200).replace("\"cropId\":" + cropId(), "\"cropId\":99999"))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("CROP_NOT_FOUND"));
        mvc.perform(post("/api/net-return/estimate").contentType(MediaType.APPLICATION_JSON)
                        .content(request(KOLAR.lat(), KOLAR.lng(), 200)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void farmerSavesOwnLocation_buyerCannot_defaultsShowIt() throws Exception {
        String farmer = register("9822200004", "FARMER");
        mvc.perform(get("/api/net-return/defaults").header("Authorization", "Bearer " + farmer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.vehicles.length()").value(3))
                .andExpect(jsonPath("$.distanceMethod").value("ESTIMATE"))
                .andExpect(jsonPath("$.savedLat").doesNotExist());
        mvc.perform(put("/api/farmer/location").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"latitude\":13.05,\"longitude\":78.01}").header("Authorization", "Bearer " + farmer))
                .andExpect(status().isOk());
        mvc.perform(get("/api/net-return/defaults").header("Authorization", "Bearer " + farmer))
                .andExpect(jsonPath("$.savedLat").value(13.05)).andExpect(jsonPath("$.savedLng").value(78.01));
        mvc.perform(put("/api/farmer/location").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"latitude\":30.0,\"longitude\":78.01}").header("Authorization", "Bearer " + farmer))
                .andExpect(status().isBadRequest());

        String buyer = register("9822200005", "BUYER");
        mvc.perform(put("/api/farmer/location").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"latitude\":13.05,\"longitude\":78.01}").header("Authorization", "Bearer " + buyer))
                .andExpect(status().isForbidden());
    }

    @Test
    void onlyAdminCorrectsMarketLocation_andItIsAudited() throws Exception {
        long market = jdbc.queryForObject("select id from markets where code='SRS-APMC'", Long.class);
        String farmer = register("9822200006", "FARMER");
        mvc.perform(put("/api/admin/markets/" + market + "/location").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"latitude\":14.62,\"longitude\":74.84}").header("Authorization", "Bearer " + farmer))
                .andExpect(status().isForbidden());
        String admin = token("9000000001", "AdminPass2026");
        mvc.perform(put("/api/admin/markets/" + market + "/location").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"latitude\":14.62,\"longitude\":74.84}").header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.note").value("VERIFIED"));
        assertEquals("VERIFIED", jdbc.queryForObject("select location_note from markets where id = ?", String.class, market));
        assertEquals(1, jdbc.queryForObject(
                "select count(*) from audit_logs where action = 'MARKET_LOCATION_CHANGED' and target_id = ?",
                Integer.class, market));
    }

    @Test
    void districtsNowCarryApproximateCentres() throws Exception {
        mvc.perform(get("/api/districts"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.code=='KLR')].centreTown").value("Kolar"))
                .andExpect(jsonPath("$[?(@.code=='KLR')].latitude").value(13.1367));
    }
}
