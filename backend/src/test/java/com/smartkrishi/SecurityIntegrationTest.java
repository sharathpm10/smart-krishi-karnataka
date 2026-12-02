package com.smartkrishi;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.smartkrishi.auth.JwtService;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.List;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * Phase 7 security tests: forged and expired tokens, role areas, other people's data,
 * SQL injection attempts, security headers, no secrets in answers, login limits and CORS.
 * Each test names the OWASP Top 10 (2021) risk it checks.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SecurityIntegrationTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private JwtEncoder appEncoder;

    private String register(String phone, String role) throws Exception {
        String extra = switch (role) {
            case "FARMER" -> "\"village\":\"Hosur\"";
            case "BUYER" -> "\"businessName\":\"Sec Traders\"";
            default -> "\"drivingLicenseNumber\":\"KA0520210012345\"";
        };
        String body = mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content("""
                        {"fullName":"Sec %s","phone":"%s","password":"Krishi2026","role":"%s",
                         "districtId":20,"preferredLanguage":"en",%s}
                        """.formatted(role, phone, role, extra)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        jdbc.update("UPDATE users SET status = 'ACTIVE' WHERE phone = ?", phone);
        return JsonPath.read(body, "$.token");
    }

    private String admin() throws Exception {
        return JsonPath.read(mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"phone\":\"9000000001\",\"password\":\"AdminPass2026\"}")).andReturn().getResponse()
                .getContentAsString(), "$.token");
    }

    private static MockHttpServletRequestBuilder me(String token) {
        return get("/api/auth/me").header("Authorization", "Bearer " + token);
    }

    private static String b64(String json) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(json.getBytes(StandardCharsets.UTF_8));
    }

    private String sign(JwtEncoder encoder, String issuer, Instant expires, String sub, String role) {
        JwtClaimsSet claims = JwtClaimsSet.builder().issuer(issuer).subject(sub)
                .issuedAt(expires.minus(2, ChronoUnit.HOURS)).expiresAt(expires).claim("role", role).build();
        return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
    }

    /** A07 Identification and authentication failures; A02 Cryptographic failures. */
    @Test
    void forgedExpiredAndForeignTokensAreRejected() throws Exception {
        String farmer = register("9766600101", "FARMER");
        mvc.perform(me(farmer)).andExpect(status().isOk());
        String sub = JsonPath.read(mvc.perform(me(farmer)).andReturn().getResponse().getContentAsString(), "$.id").toString();

        mvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        mvc.perform(me("not-a-token")).andExpect(status().isUnauthorized());

        // change the role inside the token to ADMIN but keep the old signature
        String[] parts = farmer.split("\\.");
        String payload = new String(Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8)
                .replace("\"FARMER\"", "\"ADMIN\"");
        String tampered = parts[0] + "." + b64(payload) + "." + parts[2];
        mvc.perform(get("/api/admin/users").header("Authorization", "Bearer " + tampered)).andExpect(status().isUnauthorized());

        // "alg": "none" (no signature at all)
        String none = b64("{\"alg\":\"none\"}") + "." + b64("{\"sub\":\"" + sub + "\",\"role\":\"ADMIN\",\"iss\":\""
                + JwtService.ISSUER + "\",\"exp\":" + Instant.now().plusSeconds(3600).getEpochSecond() + "}") + ".";
        mvc.perform(get("/api/admin/users").header("Authorization", "Bearer " + none)).andExpect(status().isUnauthorized());

        // correct key but expired two hours ago
        String expired = sign(appEncoder, JwtService.ISSUER, Instant.now().minus(2, ChronoUnit.HOURS), sub, "FARMER");
        mvc.perform(me(expired)).andExpect(status().isUnauthorized());

        // correct key, valid time, but not issued by this app
        String foreignIssuer = sign(appEncoder, "someone-else", Instant.now().plus(1, ChronoUnit.HOURS), sub, "FARMER");
        mvc.perform(me(foreignIssuer)).andExpect(status().isUnauthorized());

        // signed with a different secret (an attacker guessing the key)
        JwtEncoder attacker = new NimbusJwtEncoder(new ImmutableSecret<>(new SecretKeySpec(
                "attacker-secret-attacker-secret-attacker-secret".getBytes(StandardCharsets.UTF_8), "HmacSHA256")));
        String forged = sign(attacker, JwtService.ISSUER, Instant.now().plus(1, ChronoUnit.HOURS), sub, "ADMIN");
        mvc.perform(get("/api/admin/users").header("Authorization", "Bearer " + forged)).andExpect(status().isUnauthorized());
    }

    /** A01 Broken access control: each role is kept out of the other roles' areas. */
    @Test
    void everyRoleIsKeptOutOfTheOtherRolesAreas() throws Exception {
        String farmer = register("9766600201", "FARMER");
        String buyer = register("9766600202", "BUYER");
        String transporter = register("9766600203", "TRANSPORTER");
        List<String> adminUrls = List.of("/api/admin/users", "/api/admin/analytics", "/api/admin/anomalies",
                "/api/admin/reports/users.csv", "/api/admin/reports/orders.csv", "/api/admin/prices/imports");
        for (String token : List.of(farmer, buyer, transporter)) {
            for (String url : adminUrls) {
                mvc.perform(get(url).header("Authorization", "Bearer " + token)).andExpect(status().isForbidden());
            }
        }
        for (String token : List.of(buyer, transporter)) {
            mvc.perform(get("/api/farmer/listings").header("Authorization", "Bearer " + token)).andExpect(status().isForbidden());
            mvc.perform(get("/api/farmer/analytics").header("Authorization", "Bearer " + token)).andExpect(status().isForbidden());
        }
        for (String token : List.of(farmer, transporter)) {
            mvc.perform(get("/api/buyer/matches").header("Authorization", "Bearer " + token)).andExpect(status().isForbidden());
            mvc.perform(get("/api/buyer/reports/orders.csv").header("Authorization", "Bearer " + token)).andExpect(status().isForbidden());
        }
        for (String token : List.of(farmer, buyer)) {
            mvc.perform(get("/api/transport/vehicles").header("Authorization", "Bearer " + token)).andExpect(status().isForbidden());
        }
    }

    /** A01 Broken access control: a user cannot open someone else's order by guessing its id. */
    @Test
    void ordersOfOtherPeopleCannotBeOpened() throws Exception {
        String farmer = register("9766600301", "FARMER");
        String buyer = register("9766600302", "BUYER");
        String otherBuyer = register("9766600303", "BUYER");
        long crop = jdbc.queryForObject("SELECT id FROM crops WHERE code = 'ONION'", Long.class);
        String listing = mvc.perform(post("/api/farmer/listings").header("Authorization", "Bearer " + farmer)
                .contentType(MediaType.APPLICATION_JSON).content("""
                {"cropId":%d,"qualityGrade":"A","quantityQuintal":5,"availableFrom":"%s","village":"Hosur"}
                """.formatted(crop, java.time.LocalDate.now()))).andReturn().getResponse().getContentAsString();
        String offer = mvc.perform(post("/api/buyer/listings/" + JsonPath.read(listing, "$.id") + "/offers")
                .header("Authorization", "Bearer " + buyer).contentType(MediaType.APPLICATION_JSON)
                .content("{\"pricePerQuintal\":1500,\"quantityQuintal\":5}")).andReturn().getResponse().getContentAsString();
        mvc.perform(post("/api/offers/" + JsonPath.read(offer, "$.id") + "/accept").header("Authorization", "Bearer " + farmer))
                .andExpect(status().isOk());
        long orderId = jdbc.queryForObject("SELECT id FROM orders WHERE offer_id = ?", Long.class,
                ((Number) JsonPath.read(offer, "$.id")).longValue());

        mvc.perform(get("/api/orders/" + orderId).header("Authorization", "Bearer " + buyer)).andExpect(status().isOk());
        mvc.perform(get("/api/orders/" + orderId).header("Authorization", "Bearer " + otherBuyer)).andExpect(status().isNotFound());
        mvc.perform(post("/api/orders/" + orderId + "/cancel").header("Authorization", "Bearer " + otherBuyer)
                .contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isNotFound());
        assertEquals("CONFIRMED", jdbc.queryForObject("SELECT status FROM orders WHERE id = ?", String.class, orderId));
    }

    /** A03 Injection: typed parameters and prepared statements; nothing is executed. */
    @Test
    void sqlInjectionAttemptsDoNothing() throws Exception {
        String farmer = register("9766600401", "FARMER");
        long usersBefore = jdbc.queryForObject("SELECT COUNT(*) FROM users", Long.class);

        mvc.perform(get("/api/prices/latest").param("cropId", "1 OR 1=1").header("Authorization", "Bearer " + farmer))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\":\"' OR '1'='1\",\"password\":\"' OR '1'='1\"}"))
                .andExpect(result -> assertNotEquals(200, result.getResponse().getStatus()));
        mvc.perform(post("/api/assistant/chat").header("Authorization", "Bearer " + farmer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"tomato'; DROP TABLE users; --\"}"))
                .andExpect(status().isOk());
        assertEquals(usersBefore, jdbc.queryForObject("SELECT COUNT(*) FROM users", Long.class));
    }

    /** A05 Security misconfiguration: browser security headers; errors without internals. */
    @Test
    void securityHeadersAreSent_andErrorsHideInternals() throws Exception {
        mvc.perform(get("/api/health"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("X-Frame-Options", "DENY"))
                .andExpect(header().string("Content-Security-Policy", "default-src 'none'; frame-ancestors 'none'"))
                .andExpect(header().string("Referrer-Policy", "no-referrer"));
        String farmer = register("9766600501", "FARMER");
        String body = mvc.perform(post("/api/assistant/chat").header("Authorization", "Bearer " + farmer)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"message\": broken json"))
                .andExpect(status().isBadRequest()).andReturn().getResponse().getContentAsString();
        assertFalse(body.contains("Exception") || body.contains("at com.") || body.contains("jackson"), body);
    }

    /** A02 / A04: password hashes and other secrets never leave the server. */
    @Test
    void passwordHashesNeverAppearInAnswers() throws Exception {
        String farmer = register("9766600601", "FARMER");
        for (String body : List.of(
                mvc.perform(me(farmer)).andReturn().getResponse().getContentAsString(),
                mvc.perform(get("/api/admin/users").header("Authorization", "Bearer " + admin()))
                        .andReturn().getResponse().getContentAsString())) {
            assertFalse(body.contains("$2a$") || body.contains("$2b$") || body.toLowerCase().contains("passwordhash")
                    || body.toLowerCase().contains("password_hash"), "no password data in answers");
        }
    }

    /** A07: one address trying many different phone numbers is blocked; other addresses are not. */
    @Test
    void oneAddressSprayingManyPhonesIsBlocked() throws Exception {
        register("9766600701", "FARMER");
        for (int i = 0; i < 30; i++) {
            String phone = "97666%05d".formatted(10000 + i);
            mvc.perform(post("/api/auth/login").with(r -> { r.setRemoteAddr("10.9.9.9"); return r; })
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"phone\":\"" + phone + "\",\"password\":\"Wrong2026x\"}"))
                    .andExpect(status().isUnauthorized());
        }
        // even the right password is refused from that address for now...
        mvc.perform(post("/api/auth/login").with(r -> { r.setRemoteAddr("10.9.9.9"); return r; })
                        .contentType(MediaType.APPLICATION_JSON).content("{\"phone\":\"9766600701\",\"password\":\"Krishi2026\"}"))
                .andExpect(status().isTooManyRequests()).andExpect(jsonPath("$.code").value("TOO_MANY_ATTEMPTS"));
        // ...but the same user can log in from another address
        mvc.perform(post("/api/auth/login").with(r -> { r.setRemoteAddr("10.9.9.10"); return r; })
                        .contentType(MediaType.APPLICATION_JSON).content("{\"phone\":\"9766600701\",\"password\":\"Krishi2026\"}"))
                .andExpect(status().isOk());
    }

    /** A05: only the configured frontend may call the API from a browser. */
    @Test
    void corsAllowsOnlyTheFrontend() throws Exception {
        mvc.perform(options("/api/auth/login").header("Origin", "http://localhost:5173")
                        .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"));
        mvc.perform(options("/api/auth/login").header("Origin", "https://evil.example")
                        .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isForbidden());
    }
}
