package com.smartkrishi;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Buyer matching (rule-based, no ML service needed) and the clear error when the ML
 * service is not running (in tests it points to a closed port).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class MatchAndMlDownIntegrationTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    private String register(String phone, String role, int district) throws Exception {
        String extra = role.equals("FARMER") ? "\"village\":\"Hosur\"" : "\"businessName\":\"Match Traders\"";
        String body = mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content("""
                        {"fullName":"Match %s","phone":"%s","password":"Krishi2026","role":"%s",
                         "districtId":%d,"preferredLanguage":"en",%s}
                        """.formatted(role, phone, role, district, extra)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        jdbc.update("UPDATE users SET status = 'ACTIVE' WHERE phone = ?", phone);
        return JsonPath.read(body, "$.token");
    }

    private long listing(String farmer, String crop, double qty) throws Exception {
        long cropId = jdbc.queryForObject("SELECT id FROM crops WHERE code = ?", Long.class, crop);
        String body = mvc.perform(post("/api/farmer/listings").header("Authorization", "Bearer " + farmer)
                        .contentType(MediaType.APPLICATION_JSON).content("""
                        {"cropId":%d,"qualityGrade":"B","quantityQuintal":%s,"availableFrom":"%s","village":"Hosur"}
                        """.formatted(cropId, qty, LocalDate.now())))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    private long districtId(String code) {
        return jdbc.queryForObject("SELECT id FROM districts WHERE code = ?", Long.class, code);
    }

    @Test
    void matchesFavourCropsTheBuyerBuys_andNearbyListings_withReasons() throws Exception {
        int kolar = (int) districtId("KLR");
        String buyer = register("9744400101", "BUYER", kolar);
        String nearFarmer = register("9744400102", "FARMER", kolar);
        String farFarmer = register("9744400103", "FARMER", (int) districtId("BDR"));   // Bidar, far north

        // history: the buyer bought cotton once
        long first = listing(nearFarmer, "COTTON", 20);
        String offer = mvc.perform(post("/api/buyer/listings/" + first + "/offers").header("Authorization", "Bearer " + buyer)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"pricePerQuintal\":7000,\"quantityQuintal\":20}"))
                .andReturn().getResponse().getContentAsString();
        mvc.perform(post("/api/offers/" + JsonPath.read(offer, "$.id") + "/accept").header("Authorization", "Bearer " + nearFarmer))
                .andExpect(status().isOk());

        long nearCotton = listing(nearFarmer, "COTTON", 30);
        long farCotton = listing(farFarmer, "COTTON", 30);
        long nearOther = listing(nearFarmer, "ARECANUT", 30);

        String body = mvc.perform(get("/api/buyer/matches").header("Authorization", "Bearer " + buyer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasHistory").value(true))
                .andExpect(jsonPath("$.locationKnown").value(true))
                .andReturn().getResponse().getContentAsString();
        List<Number> ids = JsonPath.read(body, "$.matches[*].listingId");
        List<Long> order = ids.stream().map(Number::longValue).filter(id -> List.of(nearCotton, farCotton, nearOther).contains(id)).toList();
        assertEquals(List.of(nearCotton, farCotton, nearOther), order);

        Map<String, Object> top = JsonPath.<List<Map<String, Object>>>read(body, "$.matches[?(@.listingId==" + nearCotton + ")]").get(0);
        List<String> codes = JsonPath.read(top, "$.reasons[*].code");
        assertTrue(codes.containsAll(List.of("CROP_YOU_BUY", "DISTANCE", "OPEN_TO_OFFERS", "ENOUGH_QUANTITY")), codes.toString());
        // 100% of history is cotton = 40, same district = about 30, open to offers = 10, 30 q >= usual 20 q = 10
        assertTrue(((Number) top.get("score")).intValue() >= 85);

        mvc.perform(get("/api/buyer/matches").header("Authorization", "Bearer " + nearFarmer)).andExpect(status().isForbidden());
    }

    private org.springframework.test.web.servlet.ResultActions chat(String token, String message) throws Exception {
        return mvc.perform(post("/api/assistant/chat").header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"message\":\"" + message + "\"}"));
    }

    @Test
    void assistantFindsIntentCropAndDistrict_inEnglishAndKannada_andUsesOnlyAppData() throws Exception {
        String token = register("9744400105", "FARMER", 20);
        String admin = JsonPath.read(mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"phone\":\"9000000001\",\"password\":\"AdminPass2026\"}")).andReturn().getResponse()
                .getContentAsString(), "$.token");
        String csv = "price_date,market_code,crop_code,variety,min_price,max_price,modal_price,arrival_quintal\n"
                + LocalDate.now(java.time.ZoneId.of("Asia/Kolkata")) + ",HSN-APMC,COTTON,Long,6000,7000,6600,5\n";
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart("/api/admin/prices/import")
                        .file(new org.springframework.mock.web.MockMultipartFile("file", "c.csv", "text/csv",
                                csv.getBytes(java.nio.charset.StandardCharsets.UTF_8)))
                        .param("sourceCode", "KSAMB").param("sourceReference", "Assistant test data")
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk());

        chat(token, "What is the cotton price in Hassan today?").andExpect(status().isOk())
                .andExpect(jsonPath("$.intent").value("PRICE"))
                .andExpect(jsonPath("$.crop.nameEn").value("Cotton"))
                .andExpect(jsonPath("$.district.nameEn").value("Hassan"))
                .andExpect(jsonPath("$.prices[0].modalPrice").value(6600.0))
                .andExpect(jsonPath("$.prices[0].sourceCode").value("KSAMB"));
        chat(token, "ಹತ್ತಿ ಬೆಲೆ ಎಷ್ಟು").andExpect(status().isOk())
                .andExpect(jsonPath("$.intent").value("PRICE"))
                .andExpect(jsonPath("$.crop.nameEn").value("Cotton"));
        chat(token, "Will the cotton price go up next week?").andExpect(status().isOk())
                .andExpect(jsonPath("$.intent").value("FORECAST"))
                .andExpect(jsonPath("$.mlDown").value(true));          // ML is not running in tests
        chat(token, "price please").andExpect(jsonPath("$.intent").value("PRICE")).andExpect(jsonPath("$.needCrop").value(true));
        chat(token, "Where should I sell my tomato?").andExpect(jsonPath("$.intent").value("WHERE_TO_SELL"));
        chat(token, "any offers for me").andExpect(jsonPath("$.intent").value("MY_OFFERS"))
                .andExpect(jsonPath("$.waitingForYou").value(0));
        chat(token, "hello").andExpect(jsonPath("$.intent").value("HELP"));
        chat(token, " ").andExpect(status().isBadRequest());
    }

    @Test
    void forecastSaysClearlyWhenTheMlServiceIsDown() throws Exception {
        String farmer = register("9744400104", "FARMER", 20);
        mvc.perform(get("/api/forecast").param("cropId", "1").param("marketId", "1").header("Authorization", "Bearer " + farmer))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("ML_UNAVAILABLE"));
        mvc.perform(get("/api/forecast").param("cropId", "99999").param("marketId", "1").header("Authorization", "Bearer " + farmer))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("CROP_NOT_FOUND"));
    }
}
