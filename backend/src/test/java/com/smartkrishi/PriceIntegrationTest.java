package com.smartkrishi;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneId;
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
 * Phase 3 tests: crops and markets lists, admin CSV upload (all-or-nothing, duplicates,
 * undo), latest prices with DEMO label and freshness, price history, and who may do what.
 * Each test uses its own crop so tests don't affect each other.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PriceIntegrationTest {

    private static final String HEADER =
            "price_date,market_code,crop_code,variety,min_price,max_price,modal_price,arrival_quintal\n";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    // ---------- helpers ----------

    private static LocalDate daysAgo(int n) {
        return LocalDate.now(ZoneId.of("Asia/Kolkata")).minusDays(n);
    }

    private String token(String phone, String password) throws Exception {
        String body = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\":\"" + phone + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.token");
    }

    private String adminToken() throws Exception {
        return token("9000000001", "AdminPass2026");
    }

    private String farmerToken(String phone) throws Exception {
        String body = mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content("""
                        {"fullName":"Price Tester","phone":"%s","password":"Krishi2026","role":"FARMER",
                         "districtId":20,"preferredLanguage":"en","village":"Malur"}
                        """.formatted(phone)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.token");
    }

    private ResultActions upload(String token, String csv, String source, String fileName) throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", fileName, "text/csv",
                csv.getBytes(StandardCharsets.UTF_8));
        return mvc.perform(multipart("/api/admin/prices/import").file(file)
                .param("sourceCode", source).param("sourceReference", "Test upload for automated tests")
                .header("Authorization", "Bearer " + token));
    }

    private long cropId(String code) {
        return jdbc.queryForObject("select id from crops where code = ?", Long.class, code);
    }

    private long marketId(String code) {
        return jdbc.queryForObject("select id from markets where code = ?", Long.class, code);
    }

    // ---------- tests ----------

    @Test
    void cropsAndMarketsAreListedForLoggedInUsers_andNeedLogin() throws Exception {
        String farmer = farmerToken("9811100001");
        mvc.perform(get("/api/crops").header("Authorization", "Bearer " + farmer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(75))   // 19 from V3 + 13 from V8 + 43 from V9
                .andExpect(jsonPath("$[?(@.code=='TOMATO')].nameKn").value("ಟೊಮೆಟೊ"));
        mvc.perform(get("/api/markets").param("districtId", "20").header("Authorization", "Bearer " + farmer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(5))    // Kolar (V3), Bangarpet (V8), Mulbagal, Malur, Srinivaspur (V9)
                .andExpect(jsonPath("$[?(@.code=='KLR-APMC')].districtNameEn").value("Kolar"))
                .andExpect(jsonPath("$[?(@.code=='BNP-APMC')].districtNameEn").value("Kolar"));
        mvc.perform(get("/api/crops")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/prices/latest").param("cropId", "1")).andExpect(status().isUnauthorized());
    }

    @Test
    void adminUploadsDemoCsv_farmerSeesLatestWithDemoLabelAndFreshness() throws Exception {
        String admin = adminToken();
        String csv = HEADER
                + daysAgo(1) + ",KLR-APMC,TOMATO,Local,800,1400,1100,520\n"
                + daysAgo(0) + ",KLR-APMC,TOMATO,Local,900,1500,1200,610\n"
                + daysAgo(0) + ",CBP-APMC,tomato,,700,1300,1000,\n"          // blank variety -> Other, lower-case code ok
                + daysAgo(10) + ",MYS-APMC,TOMATO,Hybrid,\"1,000\",1600,1300,90\n"; // old price, Excel-style "1,000"
        upload(admin, csv, "DEMO", "tomato-demo.csv")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ok").value(true))
                .andExpect(jsonPath("$.rowsTotal").value(4))
                .andExpect(jsonPath("$.rowsImported").value(4))
                .andExpect(jsonPath("$.rowsDuplicate").value(0));

        String farmer = farmerToken("9811100002");
        mvc.perform(get("/api/prices/latest").param("cropId", String.valueOf(cropId("TOMATO")))
                        .header("Authorization", "Bearer " + farmer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cropNameKn").value("ಟೊಮೆಟೊ"))
                .andExpect(jsonPath("$.rows.length()").value(3))          // one latest row per market
                .andExpect(jsonPath("$.rows[0].marketCode").value("MYS-APMC")) // highest modal first
                .andExpect(jsonPath("$.rows[0].stale").value(true))
                .andExpect(jsonPath("$.rows[0].daysOld").value(10))
                .andExpect(jsonPath("$.rows[1].marketCode").value("KLR-APMC"))
                .andExpect(jsonPath("$.rows[1].modalPrice").value(1200))
                .andExpect(jsonPath("$.rows[1].stale").value(false))
                .andExpect(jsonPath("$.rows[1].demo").value(true))
                .andExpect(jsonPath("$.rows[1].sourceCode").value("DEMO"))
                .andExpect(jsonPath("$.rows[2].variety").value("Other"));

        // district filter: only Kolar district markets
        mvc.perform(get("/api/prices/latest").param("cropId", String.valueOf(cropId("TOMATO")))
                        .param("districtId", "20").header("Authorization", "Bearer " + farmer))
                .andExpect(jsonPath("$.rows.length()").value(1))
                .andExpect(jsonPath("$.rows[0].marketCode").value("KLR-APMC"));

        // history: oldest first
        mvc.perform(get("/api/prices/history").param("cropId", String.valueOf(cropId("TOMATO")))
                        .param("marketId", String.valueOf(marketId("KLR-APMC")))
                        .header("Authorization", "Bearer " + farmer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.days").value(30))
                .andExpect(jsonPath("$.points.length()").value(2))
                .andExpect(jsonPath("$.points[0].modalPrice").value(1100))
                .andExpect(jsonPath("$.points[1].modalPrice").value(1200));

        // price map: every market with a location, latest price or null, approximate locations marked
        mvc.perform(get("/api/prices/map").param("cropId", String.valueOf(cropId("TOMATO")))
                        .header("Authorization", "Bearer " + farmer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.markets.length()").value(68))    // 20 (V3) + 11 (V8) + 37 (V9)
                .andExpect(jsonPath("$.marketsWithoutLocation").value(0))
                .andExpect(jsonPath("$.markets[?(@.marketCode=='KLR-APMC')].price.modalPrice").value(1200.0))
                .andExpect(jsonPath("$.markets[?(@.marketCode=='KLR-APMC')].price.demo").value(true))
                .andExpect(jsonPath("$.markets[?(@.marketCode=='MYS-APMC')].price.stale").value(true))
                .andExpect(jsonPath("$.markets[?(@.marketCode=='YLP-APMC')].price").value(org.hamcrest.Matchers.contains((Object) null)))
                .andExpect(jsonPath("$.markets[?(@.marketCode=='YLP-APMC')].locationApproximate").value(true))
                .andExpect(jsonPath("$.markets[?(@.marketCode=='YLP-APMC')].latitude").value(14.962));
        mvc.perform(get("/api/prices/map").param("cropId", "999999").header("Authorization", "Bearer " + farmer))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/prices/map").param("cropId", "1")).andExpect(status().isUnauthorized());
    }

    @Test
    void csvWithAnyBadLineSavesNothing_andListsEveryProblem() throws Exception {
        String admin = adminToken();
        String csv = HEADER
                + daysAgo(0) + ",KLR-APMC,ONION,Local,1500,2200,1800,100\n"   // fine
                + "31-02-2026,KLR-APMC,ONION,Local,1500,2200,1800,100\n"      // impossible date
                + daysAgo(-2) + ",KLR-APMC,ONION,Local,1500,2200,1800,100\n"  // future date
                + daysAgo(0) + ",NOPE-APMC,MANGO,Local,1500,2200,1800,100\n"  // unknown market and crop
                + daysAgo(0) + ",MDY-APMC,ONION,Local,1500,1200,1800,100\n"   // max below modal
                + daysAgo(0) + ",MDY-APMC,ONION,Local,abc,2200,1800,100\n"    // not a number
                + daysAgo(0) + ",MDY-APMC,ONION\n"                            // missing columns
                + daysAgo(0) + ",KLR-APMC,ONION,local,1500,2200,1800,100\n";  // same as line 2
        upload(admin, csv, "DEMO", "bad.csv")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ok").value(false))
                .andExpect(jsonPath("$.batchId").doesNotExist())
                .andExpect(jsonPath("$.errors[0].line").value(3))
                .andExpect(jsonPath("$.errors[0].code").value("DATE_INVALID"))
                .andExpect(jsonPath("$.errors[1].code").value("DATE_IN_FUTURE"))
                .andExpect(jsonPath("$.errors[2].code").value("MARKET_UNKNOWN"))
                .andExpect(jsonPath("$.errors[3].code").value("CROP_UNKNOWN"))
                .andExpect(jsonPath("$.errors[4].code").value("PRICE_ORDER"))
                .andExpect(jsonPath("$.errors[5].code").value("PRICE_INVALID"))
                .andExpect(jsonPath("$.errors[6].code").value("COLUMN_COUNT"))
                .andExpect(jsonPath("$.errors[7].code").value("DUPLICATE_IN_FILE"))
                .andExpect(jsonPath("$.errors[7].line").value(9));

        Integer saved = jdbc.queryForObject("select count(*) from daily_prices where crop_id = ?", Integer.class,
                cropId("ONION"));
        org.junit.jupiter.api.Assertions.assertEquals(0, saved, "nothing may be saved when a line is wrong");
    }

    @Test
    void wrongHeaderUnknownSourceAndMissingReferenceAreRejected() throws Exception {
        String admin = adminToken();
        upload(admin, "date,market,crop\n2026-01-01,KLR-APMC,RAGI\n", "DEMO", "x.csv")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("HEADER_INVALID"));
        upload(admin, HEADER + daysAgo(0) + ",KLR-APMC,RAGI,,3000,3600,3300,\n", "SCRAPED", "x.csv")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("SOURCE_UNKNOWN"));
        upload(admin, HEADER, "DEMO", "x.csv")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("FILE_EMPTY"));
        upload(admin, HEADER + daysAgo(0) + ",KLR-APMC,RAGI,,3000,3600,3300,\n", "DEMO", "x.txt")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("FILE_NOT_CSV"));

        MockMultipartFile file = new MockMultipartFile("file", "x.csv", "text/csv",
                (HEADER + daysAgo(0) + ",KLR-APMC,RAGI,,3000,3600,3300,\n").getBytes(StandardCharsets.UTF_8));
        mvc.perform(multipart("/api/admin/prices/import").file(file).param("sourceCode", "DEMO")
                        .param("sourceReference", "  ").header("Authorization", "Bearer " + admin))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("SOURCE_REFERENCE_REQUIRED"));

        // Not UTF-8 (Windows-1252 byte 0x96)
        byte[] bad = (HEADER + daysAgo(0) + ",KLR-APMC,RAGI,Local\u0096,3000,3600,3300,\n")
                .getBytes(StandardCharsets.ISO_8859_1);
        mvc.perform(multipart("/api/admin/prices/import")
                        .file(new MockMultipartFile("file", "x.csv", "text/csv", bad))
                        .param("sourceCode", "DEMO").param("sourceReference", "Encoding test")
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("FILE_NOT_UTF8"));
    }

    @Test
    void uploadingTheSameFileTwiceSkipsDuplicates_andUndoRemovesOnlyThatUpload() throws Exception {
        String admin = adminToken();
        String csv = HEADER
                + daysAgo(2) + ",MDY-APMC,RAGI,Local,3200,3800,3500,40\n"
                + daysAgo(1) + ",MDY-APMC,RAGI,Local,3300,3900,3600,45\n";
        upload(admin, csv, "DEMO", "ragi.csv").andExpect(jsonPath("$.rowsImported").value(2));

        String second = upload(admin, csv + daysAgo(0) + ",MDY-APMC,RAGI,Local,3300,3900,3700,50\n", "DEMO",
                "ragi-again.csv")
                .andExpect(jsonPath("$.ok").value(true))
                .andExpect(jsonPath("$.rowsImported").value(1))
                .andExpect(jsonPath("$.rowsDuplicate").value(2))
                .andReturn().getResponse().getContentAsString();
        Number batchId = JsonPath.read(second, "$.batchId");

        mvc.perform(get("/api/admin/prices/imports").header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(batchId.longValue()))
                .andExpect(jsonPath("$[0].demo").value(true))
                .andExpect(jsonPath("$[0].pricesStillStored").value(1))
                .andExpect(jsonPath("$[0].uploadedByName").value("Test Admin"));

        mvc.perform(delete("/api/admin/prices/imports/" + batchId).header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.pricesRemoved").value(1));
        Integer left = jdbc.queryForObject("select count(*) from daily_prices where crop_id = ?", Integer.class,
                cropId("RAGI"));
        org.junit.jupiter.api.Assertions.assertEquals(2, left, "the first upload must stay");
        Integer audited = jdbc.queryForObject(
                "select count(*) from audit_logs where action = 'PRICE_IMPORT_UNDONE' and target_id = ?",
                Integer.class, batchId.longValue());
        org.junit.jupiter.api.Assertions.assertEquals(1, audited);

        mvc.perform(delete("/api/admin/prices/imports/999999").header("Authorization", "Bearer " + admin))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("BATCH_NOT_FOUND"));
    }

    @Test
    void onlyAdminsMayUploadOrUndo() throws Exception {
        String farmer = farmerToken("9811100003");
        upload(farmer, HEADER + daysAgo(0) + ",KLR-APMC,MAIZE,,1800,2200,2000,\n", "DEMO", "x.csv")
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/prices/imports").header("Authorization", "Bearer " + farmer))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/api/admin/prices/imports/1").header("Authorization", "Bearer " + farmer))
                .andExpect(status().isForbidden());
    }

    @Test
    void sourcesSayWhichAreDemo_andUnknownCropOrMarketIs404() throws Exception {
        String farmer = farmerToken("9811100004");
        mvc.perform(get("/api/prices/sources").header("Authorization", "Bearer " + farmer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.code=='DEMO')].demo").value(true))
                .andExpect(jsonPath("$[?(@.code=='AGMARKNET')].demo").value(false));
        mvc.perform(get("/api/prices/latest").param("cropId", "99999").header("Authorization", "Bearer " + farmer))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("CROP_NOT_FOUND"));
        mvc.perform(get("/api/prices/history").param("cropId", String.valueOf(cropId("MAIZE")))
                        .param("marketId", "99999").header("Authorization", "Bearer " + farmer))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("MARKET_NOT_FOUND"));
    }
}
