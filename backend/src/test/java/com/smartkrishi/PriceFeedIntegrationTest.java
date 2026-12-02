package com.smartkrishi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Automatic daily prices from data.gov.in, against a FAKE data.gov.in server running inside
 * the test (no internet, no real key). Uses crops no other test uses: TURMERIC, BANANA, POTATO,
 * DRYCHILLI, COCONUT.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class PriceFeedIntegrationTest {

    private static final String FAKE_KEY = "fake-test-key-579b464db66ec23bdd000001";
    private static final AtomicReference<String> BODY = new AtomicReference<>("{\"records\":[]}");
    private static final AtomicReference<Integer> CODE = new AtomicReference<>(200);
    private static final List<String> QUERIES = new CopyOnWriteArrayList<>();
    private static final HttpServer SERVER = start();

    private static HttpServer start() {
        try {
            HttpServer s = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            s.createContext("/resource/", exchange -> {
                QUERIES.add(exchange.getRequestURI().getRawQuery());
                byte[] b = BODY.get().getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(CODE.get(), b.length);
                exchange.getResponseBody().write(b);
                exchange.close();
            });
            s.start();
            return s;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @DynamicPropertySource
    static void feedProps(DynamicPropertyRegistry r) {
        r.add("app.data-gov-in.base-url", () -> "http://127.0.0.1:" + SERVER.getAddress().getPort());
        r.add("app.data-gov-in.api-key", () -> FAKE_KEY);
    }

    @AfterAll
    static void stop() {
        SERVER.stop(0);
    }

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    private static String day(int ago) {
        return LocalDate.now(ZoneId.of("Asia/Kolkata")).minusDays(ago).format(DateTimeFormatter.ofPattern("dd/MM/yyyy"));
    }

    private String admin() throws Exception {
        String body = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\":\"9000000001\",\"password\":\"AdminPass2026\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return "Bearer " + JsonPath.read(body, "$.token");
    }

    private int feedPrices(String crop) {
        return jdbc.queryForObject("""
                SELECT COUNT(*) FROM daily_prices p JOIN crops c ON c.id = p.crop_id
                JOIN price_sources s ON s.id = p.source_id
                WHERE c.code = ? AND s.code = 'OGD_DATAGOVIN'
                """, Integer.class, crop);
    }

    @Test
    @Order(1)
    void importsKarnatakaRows_matchesNames_skipsBadRows_andListsUnknownNames() throws Exception {
        // lowercase field names (current API) and Capitalised ones (older copies) mixed on purpose
        BODY.set("""
                {"status":"ok","total":8,"count":8,"records":[
                 {"state":"Karnataka","district":"Mysore","market":"Mysore (Bandipalya)","commodity":"Turmeric",
                  "variety":"Bulb","grade":"FAQ","arrival_date":"%1$s","min_price":"9000","max_price":"11000","modal_price":"10000"},
                 {"State":"Karnataka","District":"Kolar","Market":"Kolar","Commodity":"Banana - Green",
                  "Variety":"Other","Grade":"FAQ","Arrival_Date":"%1$s","Min_x0020_Price":1200,"Max_x0020_Price":1800,"Modal_x0020_Price":1500},
                 {"state":"Karnataka","district":"Bangalore","market":"Bangalore APMC","commodity":"Potato",
                  "variety":"Local","grade":"FAQ","arrival_date":"%1$s","min_price":"1500","max_price":"2400","modal_price":"2000"},
                 {"state":"Karnataka","district":"Bangalore","market":"Bangalore","commodity":"Potato",
                  "variety":"Local","grade":"Medium","arrival_date":"%1$s","min_price":"1300","max_price":"2000","modal_price":"1700"},
                 {"state":"Karnataka","district":"Gulbarga","market":"Gulbarga","commodity":"Dry Chillies",
                  "variety":"Red","grade":"FAQ","arrival_date":"%1$s","min_price":"20000","max_price":"15000","modal_price":"18000"},
                 {"state":"Karnataka","district":"Kolar","market":"Testpura","commodity":"Potato",
                  "variety":"Local","grade":"FAQ","arrival_date":"%1$s","min_price":"1500","max_price":"2400","modal_price":"2000"},
                 {"state":"Karnataka","district":"Tumkur","market":"Tumkur","commodity":"Coconut",
                  "variety":"Other","grade":"FAQ","arrival_date":"%2$s","min_price":"1000","max_price":"2000","modal_price":"1500"},
                 {"state":"Kerala","district":"Ernakulam","market":"Perumbavoor","commodity":"Turmeric",
                  "variety":"Bulb","grade":"FAQ","arrival_date":"%1$s","min_price":"9000","max_price":"11000","modal_price":"10000"}
                ]}
                """.formatted(day(0), LocalDate.now(ZoneId.of("Asia/Kolkata")).plusDays(2)
                        .format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))));
        String token = admin();
        String body = mvc.perform(post("/api/admin/price-feed/run").header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("OK"))
                .andExpect(jsonPath("$.trigger").value("MANUAL"))
                .andExpect(jsonPath("$.recordsReceived").value(8))
                .andExpect(jsonPath("$.recordsState").value(7))
                // matched: Mysore turmeric, Bangalore potato x2, Gulbarga dry chilli, Tumkur coconut
                .andExpect(jsonPath("$.rowsMatched").value(5))
                .andExpect(jsonPath("$.rowsImported").value(2))
                // second Bangalore potato grade, the min>max chilli, the future-dated coconut
                .andExpect(jsonPath("$.rowsInvalid").value(3))
                // "Banana - Green" (crop) and "Testpura" (market)
                .andExpect(jsonPath("$.rowsUnmatched").value(2))
                .andReturn().getResponse().getContentAsString();
        assertThat(body).doesNotContain(FAKE_KEY);

        assertThat(feedPrices("TURMERIC")).isEqualTo(1);
        assertThat(feedPrices("POTATO")).isEqualTo(1);
        assertThat(feedPrices("DRYCHILLI")).isZero();
        assertThat(feedPrices("COCONUT")).isZero();
        // the first grade was kept (modal 2000), and the source is shown as real (not DEMO)
        assertThat(jdbc.queryForObject("""
                SELECT p.modal_price FROM daily_prices p JOIN crops c ON c.id = p.crop_id
                JOIN markets m ON m.id = p.market_id WHERE c.code = 'POTATO' AND m.code = 'BLR-APMC'
                """, java.math.BigDecimal.class)).isEqualByComparingTo("2000");

        // the key went to data.gov.in in the query, with the Karnataka filter
        assertThat(QUERIES.get(0)).contains("api-key=" + FAKE_KEY).contains("format=json")
                .contains("filters%5Bstate.keyword%5D=Karnataka");

        // the upload appears in the normal uploads list without an admin-uploader for automatic runs,
        // and status lists the unknown names but never the key
        String status = mvc.perform(get("/api/admin/price-feed").header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.keyConfigured").value(true))
                .andExpect(jsonPath("$.runs[0].rowsImported").value(2))
                .andExpect(jsonPath("$.unmatched[?(@.externalName == 'Testpura')].district").value("Kolar"))
                .andExpect(jsonPath("$.unmatched[?(@.externalName == 'Banana - Green')].kind").value("CROP"))
                .andReturn().getResponse().getContentAsString();
        assertThat(status).doesNotContain(FAKE_KEY);
        mvc.perform(get("/api/admin/prices/imports").header("Authorization", token))
                .andExpect(jsonPath("$[0].sourceCode").value("OGD_DATAGOVIN"))
                .andExpect(jsonPath("$[0].demo").value(false));
    }

    @Test
    @Order(2)
    void adminMapsAnUnknownName_thenTheNextRunImportsIt_andRepeatsAreSkipped() throws Exception {
        String token = admin();
        long bananaId = jdbc.queryForObject("SELECT id FROM crops WHERE code = 'BANANA'", Long.class);
        mvc.perform(post("/api/admin/price-feed/aliases").header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"kind\":\"CROP\",\"externalName\":\"Banana - Green\",\"targetId\":" + bananaId + "}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.cropName").value("Banana"))
                .andExpect(jsonPath("$.builtIn").value(false));
        mvc.perform(post("/api/admin/price-feed/aliases").header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"kind\":\"MARKET\",\"externalName\":\"Testpura\",\"ignore\":true}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.ignored").value(true));
        // same name again -> 409; unknown kind -> 400; unknown crop -> 404
        mvc.perform(post("/api/admin/price-feed/aliases").header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"kind\":\"CROP\",\"externalName\":\"banana-green\",\"targetId\":" + bananaId + "}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ALIAS_EXISTS"));
        mvc.perform(post("/api/admin/price-feed/aliases").header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"kind\":\"STATE\",\"externalName\":\"x\",\"targetId\":1}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("KIND_INVALID"));
        mvc.perform(post("/api/admin/price-feed/aliases").header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"kind\":\"CROP\",\"externalName\":\"Something\",\"targetId\":999999}"))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("CROP_NOT_FOUND"));

        mvc.perform(post("/api/admin/price-feed/run").header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rowsImported").value(1))      // the banana
                .andExpect(jsonPath("$.rowsDuplicate").value(2))     // turmeric + potato already stored
                .andExpect(jsonPath("$.rowsIgnored").value(1))       // Testpura
                .andExpect(jsonPath("$.rowsUnmatched").value(0));
        assertThat(feedPrices("BANANA")).isEqualTo(1);

        // a third identical run saves nothing and leaves no empty upload behind
        int batchesBefore = jdbc.queryForObject("SELECT COUNT(*) FROM price_import_batches", Integer.class);
        mvc.perform(post("/api/admin/price-feed/run").header("Authorization", token))
                .andExpect(jsonPath("$.rowsImported").value(0))
                .andExpect(jsonPath("$.batchId").doesNotExist());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM price_import_batches", Integer.class))
                .isEqualTo(batchesBefore);

        // remove the "ignore" again
        long aliasId = jdbc.queryForObject(
                "SELECT id FROM price_feed_aliases WHERE kind = 'MARKET' AND external_name = 'testpura'", Long.class);
        mvc.perform(delete("/api/admin/price-feed/aliases/" + aliasId).header("Authorization", token))
                .andExpect(status().isNoContent());
        mvc.perform(delete("/api/admin/price-feed/aliases/" + aliasId).header("Authorization", token))
                .andExpect(status().isNotFound());
    }

    @Test
    @Order(3)
    void refusedKeyAndBrokenAnswers_areRecordedAsFailed_withoutTheKey() throws Exception {
        String token = admin();
        CODE.set(403);
        BODY.set("{\"error\":\"Invalid key " + FAKE_KEY + "\"}");
        String body = mvc.perform(post("/api/admin/price-feed/run").header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FAILED"))
                .andReturn().getResponse().getContentAsString();
        assertThat(body).contains("refused the API key").doesNotContain(FAKE_KEY);

        CODE.set(200);
        BODY.set("<html>maintenance</html>");
        mvc.perform(post("/api/admin/price-feed/run").header("Authorization", token))
                .andExpect(jsonPath("$.status").value("FAILED"))
                .andExpect(jsonPath("$.message").value("data.gov.in did not answer with JSON."));

        BODY.set("{\"status\":\"ok\",\"total\":0,\"records\":[]}");
        mvc.perform(post("/api/admin/price-feed/run").header("Authorization", token))
                .andExpect(jsonPath("$.status").value("NO_DATA"));

        String all = jdbc.queryForList("SELECT message FROM price_fetch_runs", String.class).toString()
                + jdbc.queryForList("SELECT details FROM audit_logs", String.class).toString();
        assertThat(all).doesNotContain(FAKE_KEY);
    }

    @Test
    @Order(4)
    void onlyAdminsMayUseTheFeed() throws Exception {
        String farmer = JsonPath.read(mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Feed Tester","phone":"9777700001","password":"Krishi2026","role":"FARMER",
                                 "districtId":20,"preferredLanguage":"en","village":"Malur"}
                                """))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.token");
        mvc.perform(get("/api/admin/price-feed").header("Authorization", "Bearer " + farmer))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/admin/price-feed/run").header("Authorization", "Bearer " + farmer))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/admin/price-feed/run")).andExpect(status().isUnauthorized());
    }

    @Test
    @Order(5)
    void v8MarketsAndVegetables_matchTheFeedSpellings() throws Exception {
        CODE.set(200);
        // spellings as data.gov.in writes them (seen in the real feed on 02-12-2026)
        BODY.set("""
                {"status":"ok","total":6,"count":6,"records":[
                 {"state":"Karnataka","district":"Ramanagara","market":"Ramanagara APMC","commodity":"Bhindi(Ladies Finger)",
                  "variety":"Bhindi","grade":"FAQ","arrival_date":"%1$s","min_price":"1500","max_price":"2500","modal_price":"2000"},
                 {"state":"Karnataka","district":"Bangalore","market":"Doddaballapur APMC","commodity":"Ridgeguard(Tori)",
                  "variety":"Other","grade":"FAQ","arrival_date":"%1$s","min_price":"1800","max_price":"2600","modal_price":"2200"},
                 {"state":"Karnataka","district":"Chamrajnagar","market":"Chamrajnagar","commodity":"Cucumbar(Kheera)",
                  "variety":"Cucumbar","grade":"FAQ","arrival_date":"%1$s","min_price":"800","max_price":"1400","modal_price":"1100"},
                 {"state":"Karnataka","district":"Chikmagalur","market":"Kadur APMC","commodity":"Knool Khol",
                  "variety":"Other","grade":"FAQ","arrival_date":"%1$s","min_price":"1000","max_price":"1600","modal_price":"1300"},
                 {"state":"Karnataka","district":"Shimoga","market":"Thirthahalli APMC","commodity":"Ginger(Green)",
                  "variety":"Green Ginger","grade":"FAQ","arrival_date":"%1$s","min_price":"3000","max_price":"5000","modal_price":"4000"},
                 {"state":"Karnataka","district":"Kolar","market":"Bangarpet APMC","commodity":"Rice",
                  "variety":"Other","grade":"FAQ","arrival_date":"%1$s","min_price":"3000","max_price":"4000","modal_price":"3500"}
                ]}
                """.formatted(day(0)));
        String token = admin();
        mvc.perform(post("/api/admin/price-feed/run").header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("OK"))
                .andExpect(jsonPath("$.rowsMatched").value(5))
                .andExpect(jsonPath("$.rowsImported").value(5))
                // Bangarpet is now a market; Rice is not Paddy, and V9 marks it "not one of our crops"
                .andExpect(jsonPath("$.rowsUnmatched").value(0))
                .andExpect(jsonPath("$.rowsIgnored").value(1));
        assertThat(feedPrices("LADIESFINGER")).isEqualTo(1);
        assertThat(feedPrices("RIDGEGOURD")).isEqualTo(1);
        assertThat(feedPrices("CUCUMBER")).isEqualTo(1);
        assertThat(feedPrices("KNOLKHOL")).isEqualTo(1);
        assertThat(feedPrices("GINGER")).isEqualTo(1);
        assertThat(jdbc.queryForObject("""
                SELECT m.code FROM daily_prices p JOIN crops c ON c.id = p.crop_id JOIN markets m ON m.id = p.market_id
                WHERE c.code = 'CUCUMBER'
                """, String.class)).isEqualTo("CMN-APMC");
        mvc.perform(get("/api/admin/price-feed").header("Authorization", token))
                .andExpect(jsonPath("$.unmatched[?(@.externalName == 'Rice')]").isEmpty())
                .andExpect(jsonPath("$.unmatched[?(@.externalName == 'Bangarpet APMC')]").isEmpty());
    }

    @Test
    @Order(6)
    void v9MarketsAndCrops_matchTheFeedSpellings_andProcessedProductsAreIgnored() throws Exception {
        CODE.set(200);
        // exact spellings from the real feed's "not matched" list (02-12-2026)
        String[][] rows = {
            {"Dakshina Kannada", "Bantwala APMC", "Black pepper"},
            {"Mandya", "K.R. Pet APMC", "Red gram/Arhar/Tur(whole)"},
            {"Davangere", "HarappanaHalli APMC", "Bajra(Pearl Millet/Cumbu)"},
            {"Vijayanagara", "H.B. Halli APMC", "Chikoos(Sapota)"},
            {"Kodagu", "Somvarpet APMC", "Elephant Yam(Suran)/Amorphophallus"},
            {"Kolar", "Srinivasapur APMC", "Cowpea(Veg)"},
            {"Belagavi", "Kudchi APMC", "Sunflower/Sunflower Seed"},
            {"Mandya", "Srirangapattana APMC", "Seemebadnekai"},
            {"Gadag", "Laxmeshwar APMC", "Mousambi(Sweet Lime)"},
            {"Koppal", "Kustagi APMC", "Karbuja(Musk Melon)"},
            {"Dakshina Kannada", "Sulya APMC", "Snakeguard"},
            {"Mysuru", "Periyapatna APMC", "Bengal Gram Dal(Chana Dal)"},
            {"Haveri", "Haveri APMC", "Chilly Capsicum"},
        };
        StringBuilder json = new StringBuilder("{\"status\":\"ok\",\"records\":[");
        for (int i = 0; i < rows.length; i++) {
            json.append(i == 0 ? "" : ",").append("""
                    {"state":"Karnataka","district":"%s","market":"%s","commodity":"%s","variety":"Other",
                     "grade":"FAQ","arrival_date":"%s","min_price":"1000","max_price":"2000","modal_price":"1500"}
                    """.formatted(rows[i][0], rows[i][1], rows[i][2], day(0)));
        }
        BODY.set(json.append("]}").toString());
        String token = admin();
        mvc.perform(post("/api/admin/price-feed/run").header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rowsMatched").value(11))
                .andExpect(jsonPath("$.rowsImported").value(11))
                .andExpect(jsonPath("$.rowsIgnored").value(1))      // the chana dal (processed)
                .andExpect(jsonPath("$.rowsUnmatched").value(1));   // Chilly Capsicum: left for the admin
        assertThat(pairs()).contains(
                "BTW-APMC/BLACKPEPPER", "KRP-APMC/TUR", "HPH-APMC/BAJRA", "HBH-APMC/SAPOTA",
                "SMP-APMC/ELEPHANTYAM", "SNP-APMC/COWPEAVEG", "KDC-APMC/SUNFLOWER", "SRP-APMC/CHAYOTE",
                "LXM-APMC/MOSAMBI", "KST-APMC/MUSKMELON", "SLY-APMC/SNAKEGOURD");
        mvc.perform(get("/api/admin/price-feed").header("Authorization", token))
                .andExpect(jsonPath("$.unmatched[?(@.externalName == 'Chilly Capsicum')].kind").value("CROP"))
                .andExpect(jsonPath("$.unmatched[?(@.externalName == 'Haveri APMC')]").isEmpty());
    }

    private java.util.List<String> pairs() {
        return jdbc.queryForList("""
                SELECT CONCAT(m.code, '/', c.code) FROM daily_prices p
                JOIN crops c ON c.id = p.crop_id JOIN markets m ON m.id = p.market_id
                """, String.class);
    }
}
