package com.smartkrishi;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.sun.net.httpserver.HttpServer;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Phase 6 backend tests with a FAKE ML service (a tiny HTTP server inside the test), so we can
 * check exactly what the backend sends to Python: real prices preferred over DEMO, one value per
 * day, history and peers for anomaly checks. The Python maths itself is tested with pytest.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class InsightsIntegrationTest {

    private static final AtomicReference<String> LAST_PATH = new AtomicReference<>();
    private static final AtomicReference<String> LAST_BODY = new AtomicReference<>();
    private static final HttpServer FAKE_ML = start();

    private static HttpServer start() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/", exchange -> {
                String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
                LAST_PATH.set(exchange.getRequestURI().getPath());
                LAST_BODY.set(body);
                String answer;
                if (exchange.getRequestURI().getPath().equals("/forecast")) {
                    answer = "{\"ok\":true,\"model\":\"NAIVE\",\"forecast\":[{\"date\":\"2030-01-01\",\"price\":5000,\"low\":4800,\"high\":5200}]}";
                } else {
                    // flag the first row only
                    Object firstId = JsonPath.read(body, "$.rows[0].id");
                    answer = "{\"zLimit\":3.5,\"jumpLimitPercent\":50.0,\"results\":[{\"id\":" + firstId
                            + ",\"anomaly\":true,\"reasons\":[\"FAR_FROM_OTHER_MARKETS\"],\"zHistory\":null,"
                            + "\"zPeers\":9.1,\"jumpPercent\":null,\"checked\":true}]}";
                }
                byte[] bytes = answer.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, bytes.length);
                try (OutputStream os = exchange.getResponseBody()) {
                    os.write(bytes);
                }
            });
            server.start();
            return server;
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    @DynamicPropertySource
    static void mlUrl(DynamicPropertyRegistry registry) {
        registry.add("app.ml-service-url", () -> "http://127.0.0.1:" + FAKE_ML.getAddress().getPort());
    }

    @AfterAll
    static void stop() {
        FAKE_ML.stop(0);
    }

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    private static LocalDate daysAgo(int n) {
        return LocalDate.now(ZoneId.of("Asia/Kolkata")).minusDays(n);
    }

    private String admin() throws Exception {
        String body = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\":\"9000000001\",\"password\":\"AdminPass2026\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.token");
    }

    private void upload(String token, String source, String rows) throws Exception {
        String csv = "price_date,market_code,crop_code,variety,min_price,max_price,modal_price,arrival_quintal\n" + rows;
        mvc.perform(multipart("/api/admin/prices/import")
                        .file(new MockMultipartFile("file", "g.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8)))
                        .param("sourceCode", source).param("sourceReference", "Insights test data")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.ok").value(true));
    }

    @Test
    void forecastSendsOneRealPricePerDay_andReportsDemoDays() throws Exception {
        String token = admin();
        StringBuilder real = new StringBuilder();
        StringBuilder demo = new StringBuilder();
        for (int i = 20; i >= 5; i--) {
            real.append(daysAgo(i)).append(",MDY-APMC,GROUNDNUT,Bold,5000,6000,5500,10\n");
            real.append(daysAgo(i)).append(",MDY-APMC,GROUNDNUT,Java,5200,6200,5700,10\n");   // 2 varieties -> average 5600
            demo.append(daysAgo(i)).append(",MDY-APMC,GROUNDNUT,Bold,1000,9000,9000,1\n");     // must be ignored
        }
        demo.append(daysAgo(2)).append(",MDY-APMC,GROUNDNUT,Bold,4000,5000,4500,1\n");         // only DEMO that day
        upload(token, "AGMARKNET", real.toString());
        upload(token, "DEMO", demo.toString());
        long crop = jdbc.queryForObject("SELECT id FROM crops WHERE code = 'GROUNDNUT'", Long.class);
        long market = jdbc.queryForObject("SELECT id FROM markets WHERE code = 'MDY-APMC'", Long.class);

        mvc.perform(get("/api/forecast").param("cropId", "" + crop).param("marketId", "" + market).param("horizon", "30")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.model").value("NAIVE"))          // ML answer passed through
                .andExpect(jsonPath("$.marketNameEn").value("Mandya APMC"))
                .andExpect(jsonPath("$.horizon").value(14))             // capped
                .andExpect(jsonPath("$.realDaysUsed").value(16))
                .andExpect(jsonPath("$.demoDaysUsed").value(1));

        assertEquals("/forecast", LAST_PATH.get());
        List<Number> prices = JsonPath.read(LAST_BODY.get(), "$.points[*].price");
        assertEquals(17, prices.size());
        assertEquals(5600.0, prices.get(0).doubleValue());              // real, two varieties averaged
        assertEquals(4500.0, prices.get(16).doubleValue());             // the DEMO-only day
        assertEquals(14, ((Number) JsonPath.read(LAST_BODY.get(), "$.horizon")).intValue());
    }

    @Test
    void anomalyCheckSendsHistoryAndPeers_andOnlyAdminsMayRunIt() throws Exception {
        String token = admin();
        StringBuilder rows = new StringBuilder();
        for (int i = 10; i >= 1; i--) {
            rows.append(daysAgo(i)).append(",KLR-APMC,MAIZE,Yellow,1800,2200,2000,10\n");
        }
        rows.append(daysAgo(0)).append(",KLR-APMC,MAIZE,Yellow,8000,9000,8500,10\n");
        rows.append(daysAgo(0)).append(",CBP-APMC,MAIZE,Yellow,1900,2100,2050,10\n");
        rows.append(daysAgo(0)).append(",TMK-APMC,MAIZE,Yellow,1900,2100,1980,10\n");
        upload(token, "KSAMB", rows.toString());

        String body = mvc.perform(get("/api/admin/anomalies").param("days", "1").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.flagged.length()").value(1))
                .andExpect(jsonPath("$.flagged[0].reasons[0]").value("FAR_FROM_OTHER_MARKETS"))
                .andReturn().getResponse().getContentAsString();
        assertEquals("/anomalies", LAST_PATH.get());

        // the Kolar row today: 10 earlier days of history, and today's prices from the 2 other markets
        List<Map<String, Object>> sent = JsonPath.read(LAST_BODY.get(), "$.rows[?(@.price == 8500.0)]");
        assertEquals(1, sent.size());
        @SuppressWarnings("unchecked")
        List<Number> history = (List<Number>) sent.get(0).get("history");
        @SuppressWarnings("unchecked")
        List<Number> peers = (List<Number>) sent.get(0).get("peers");
        assertTrue(history.size() >= 10 && history.stream().allMatch(h -> h.doubleValue() == 2000.0));
        assertTrue(peers.stream().map(Number::doubleValue).toList().containsAll(List.of(2050.0, 1980.0)));
        assertTrue(((String) JsonPath.read(body, "$.flagged[0].cropNameEn")).length() > 0);

        String farmer = JsonPath.read(mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content("""
                        {"fullName":"Anomaly Farmer","phone":"9744400001","password":"Krishi2026","role":"FARMER",
                         "districtId":20,"preferredLanguage":"en","village":"Malur"}
                        """)).andReturn().getResponse().getContentAsString(), "$.token");
        mvc.perform(get("/api/admin/anomalies").header("Authorization", "Bearer " + farmer)).andExpect(status().isForbidden());
    }
}
