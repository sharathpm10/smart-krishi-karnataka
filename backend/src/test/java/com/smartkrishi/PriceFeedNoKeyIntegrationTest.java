package com.smartkrishi;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/** Without DATA_GOV_IN_API_KEY the automatic import is simply off, and "Import now" says why. Same for the Kannada voice. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PriceFeedNoKeyIntegrationTest {

    @Autowired
    private MockMvc mvc;

    @Test
    void withoutAKey_statusSaysSo_andImportNowExplains() throws Exception {
        String body = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\":\"9000000001\",\"password\":\"AdminPass2026\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String token = "Bearer " + JsonPath.read(body, "$.token");
        mvc.perform(get("/api/admin/price-feed").header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.keyConfigured").value(false))
                .andExpect(jsonPath("$.nextRunAt").doesNotExist())
                .andExpect(jsonPath("$.aliases[?(@.externalName == 'bangalore')].marketName").value("Bengaluru APMC"));
        mvc.perform(post("/api/admin/price-feed/run").header("Authorization", token))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("NO_API_KEY"));

        // without AZURE_SPEECH_KEY the online Kannada voice is off too (device voices only)
        mvc.perform(get("/api/speech/status").header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.kannadaCloud").value(false));
        mvc.perform(post("/api/speech/kannada").header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"text\":\"ನಮಸ್ಕಾರ\"}"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("SPEECH_OFF"));
    }
}
