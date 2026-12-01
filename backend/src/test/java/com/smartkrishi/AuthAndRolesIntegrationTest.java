package com.smartkrishi;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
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
 * Phase 2 tests: registration, login, roles, admin verification and security rules.
 * Each test uses its own phone numbers so tests don't affect each other.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthAndRolesIntegrationTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    // ---------- helpers ----------

    private ResultActions register(String json) throws Exception {
        return mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private ResultActions login(String phone, String password) throws Exception {
        return mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"phone\":\"" + phone + "\",\"password\":\"" + password + "\"}"));
    }

    private String tokenOf(ResultActions result) throws Exception {
        return JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.token");
    }

    private static String farmerJson(String phone) {
        return """
                {"fullName":"Ramesh Gowda","phone":"%s","password":"Krishi2026","role":"FARMER",
                 "districtId":20,"preferredLanguage":"kn","village":"Malur","taluk":"Malur"}
                """.formatted(phone);
    }

    private static String buyerJson(String phone) {
        return """
                {"fullName":"Lakshmi Traders","phone":"%s","password":"Trade2026x","role":"BUYER",
                 "districtId":23,"businessName":"Lakshmi Agro Traders","gstNumber":"29ABCDE1234F1Z5"}
                """.formatted(phone);
    }

    private String adminToken() throws Exception {
        return tokenOf(login("9000000001", "AdminPass2026").andExpect(status().isOk()));
    }

    // ---------- tests ----------

    @Test
    void farmerRegistersAndIsActiveImmediately_passwordIsHashed() throws Exception {
        register(farmerJson("9876500001"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.user.role").value("FARMER"))
                .andExpect(jsonPath("$.user.status").value("ACTIVE"))
                .andExpect(jsonPath("$.user.districtNameKn").value("ಕೋಲಾರ"))
                .andExpect(jsonPath("$.user.passwordHash").doesNotExist());

        String stored = jdbc.queryForObject("select password_hash from users where phone = '9876500001'", String.class);
        org.assertj.core.api.Assertions.assertThat(stored).startsWith("$2").doesNotContain("Krishi2026");
    }

    @Test
    void loginReturnsTokenAndMeWorks() throws Exception {
        register(farmerJson("9876500002")).andExpect(status().isCreated());
        String token = tokenOf(login("9876500002", "Krishi2026").andExpect(status().isOk()));

        mvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.phone").value("9876500002"));
        mvc.perform(get("/api/farmer/profile").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.village").value("Malur"));
    }

    @Test
    void wrongPasswordAndUnknownPhoneGiveTheSameError() throws Exception {
        register(farmerJson("9876500003")).andExpect(status().isCreated());
        login("9876500003", "WrongPass1").andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
        login("9876599999", "WrongPass1").andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
    }

    @Test
    void phoneIsBlockedAfterFiveFailedLogins() throws Exception {
        register(farmerJson("9876500004")).andExpect(status().isCreated());
        for (int i = 0; i < 5; i++) {
            login("9876500004", "WrongPass1").andExpect(status().isUnauthorized());
        }
        // Even the correct password is refused while blocked
        login("9876500004", "Krishi2026").andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("TOO_MANY_ATTEMPTS"));
    }

    @Test
    void duplicatePhoneIsRejected() throws Exception {
        register(farmerJson("9876500005")).andExpect(status().isCreated());
        register(farmerJson("9876500005")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PHONE_ALREADY_REGISTERED"));
    }

    @Test
    void validationErrorsAreReturnedAsCodes() throws Exception {
        register("""
                {"fullName":"A","phone":"12345","password":"short","role":"FARMER","districtId":1,"village":"X"}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors[?(@.field=='phone')].code").value("PHONE_INVALID"))
                .andExpect(jsonPath("$.fieldErrors[?(@.field=='fullName')].code").value("NAME_LENGTH"));
    }

    @Test
    void farmerMustGiveVillage() throws Exception {
        register("""
                {"fullName":"Ramesh","phone":"9876500006","password":"Krishi2026","role":"FARMER","districtId":1}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MISSING_VILLAGE"));
    }

    @Test
    void nobodyCanSelfRegisterAsAdmin() throws Exception {
        register("""
                {"fullName":"Hacker","phone":"9876500007","password":"Krishi2026","role":"ADMIN","districtId":1}
                """)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ROLE_NOT_ALLOWED"));
    }

    @Test
    void protectedEndpointsNeedLogin() throws Exception {
        mvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        mvc.perform(get("/api/auth/me").header("Authorization", "Bearer not-a-real-token"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void farmerCannotOpenBuyerOrAdminAreas() throws Exception {
        String token = tokenOf(register(farmerJson("9876500008")).andExpect(status().isCreated()));
        mvc.perform(get("/api/buyer/profile").header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/users").header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void buyerStartsPendingAndAdminCanVerify() throws Exception {
        String buyerToken = tokenOf(register(buyerJson("9876500009"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.user.status").value("PENDING_VERIFICATION")));
        Long buyerId = jdbc.queryForObject("select id from users where phone = '9876500009'", Long.class);

        String admin = adminToken();
        mvc.perform(get("/api/admin/users?status=PENDING_VERIFICATION").header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.phone=='9876500009')]").exists());

        mvc.perform(patch("/api/admin/users/" + buyerId + "/status").header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"ACTIVE\",\"note\":\"GST checked\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"));

        mvc.perform(get("/api/buyer/profile").header("Authorization", "Bearer " + buyerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.status").value("ACTIVE"))
                .andExpect(jsonPath("$.businessName").value("Lakshmi Agro Traders"));

        Integer audits = jdbc.queryForObject(
                "select count(*) from audit_logs where action = 'USER_STATUS_CHANGED' and target_id = ?", Integer.class, buyerId);
        org.assertj.core.api.Assertions.assertThat(audits).isEqualTo(1);
    }

    @Test
    void suspendedUserCannotLogIn() throws Exception {
        register(farmerJson("9876500010")).andExpect(status().isCreated());
        Long id = jdbc.queryForObject("select id from users where phone = '9876500010'", Long.class);
        mvc.perform(patch("/api/admin/users/" + id + "/status").header("Authorization", "Bearer " + adminToken())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"SUSPENDED\"}"))
                .andExpect(status().isOk());
        login("9876500010", "Krishi2026").andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCOUNT_SUSPENDED"));
    }

    @Test
    void transporterNeedsValidLicence() throws Exception {
        register("""
                {"fullName":"Manju","phone":"9876500011","password":"Truck2026x","role":"TRANSPORTER",
                 "districtId":5,"drivingLicenseNumber":"bad"}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("LICENSE_INVALID"));
        register("""
                {"fullName":"Manju","phone":"9876500011","password":"Truck2026x","role":"TRANSPORTER",
                 "districtId":5,"drivingLicenseNumber":"KA0520210012345"}
                """)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.user.status").value("PENDING_VERIFICATION"));
    }
}
