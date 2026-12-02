package com.smartkrishi.pricefeed;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Settings under "app.data-gov-in." in application.yml.
 *
 * @param apiKey         your personal data.gov.in API key. ONLY in .env (DATA_GOV_IN_API_KEY), never in code or chat.
 *                       Empty = the automatic import is switched off.
 * @param baseUrl        https://api.data.gov.in (tests point this at a fake local server)
 * @param resourceId     the dataset "Current daily price of various commodities from various markets (Mandi)"
 * @param state          only rows of this state are used
 * @param cron           when the automatic import runs (second minute hour day month weekday); "-" = never
 * @param zone           time zone of the cron, Asia/Kolkata
 * @param timeoutSeconds how long to wait for data.gov.in
 * @param maxPages       safety limit: at most this many pages of 1000 records per run
 */
@ConfigurationProperties(prefix = "app.data-gov-in")
public record DataGovInProperties(String apiKey, String baseUrl, String resourceId, String state, String cron,
                                  String zone, int timeoutSeconds, int maxPages) {

    public boolean keyConfigured() {
        return apiKey != null && !apiKey.isBlank();
    }
}
