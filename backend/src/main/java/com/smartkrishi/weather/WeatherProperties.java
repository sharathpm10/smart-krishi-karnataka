package com.smartkrishi.weather;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Settings under "app.weather." in application.yml. The forecast comes from Open-Meteo
 * (https://open-meteo.com), which is free for non-commercial use and needs NO key.
 *
 * @param enabled        false = the weather card says "weather is switched off"
 * @param baseUrl        https://api.open-meteo.com (tests point this at a fake local server)
 * @param cacheMinutes   how long one forecast is reused before asking Open-Meteo again
 * @param timeoutSeconds how long to wait for Open-Meteo
 * @param rainMm         a day counts as "rain" from this many millimetres
 * @param rainChance     ... or from this chance of rain (percent)
 * @param heavyRainMm    a day counts as "heavy rain" from this many millimetres
 */
@ConfigurationProperties(prefix = "app.weather")
public record WeatherProperties(boolean enabled, String baseUrl, int cacheMinutes, int timeoutSeconds,
                                double rainMm, int rainChance, double heavyRainMm) {
}
