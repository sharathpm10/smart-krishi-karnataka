package com.smartkrishi.weather;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** What the weather API sends to the frontend. */
public final class WeatherDtos {

    private WeatherDtos() {
    }

    /**
     * One forecast day.
     *
     * @param weatherCode WMO weather code from Open-Meteo (0 clear ... 95 thunderstorm); the frontend shows an icon and words
     * @param rainMm      total rain expected that day, millimetres
     * @param rainChance  highest chance of rain that day, percent (null if Open-Meteo did not give it)
     * @param rain        rainMm or rainChance reach the "rain" limits in application.yml
     * @param heavyRain   rainMm reaches the "heavy rain" limit
     */
    public record Day(LocalDate date, Integer weatherCode, Double tempMax, Double tempMin, Double rainMm,
                      Integer rainChance, Double windMaxKmh, boolean rain, boolean heavyRain) {
    }

    /**
     * @param placeEn / placeKn  what the forecast is for (district HQ town or market)
     * @param firstRainDay       the first day in the forecast with rain, or null
     * @param rainDays           how many of the days have rain
     * @param fetchedAt          when Open-Meteo was asked (answers are reused for a while)
     */
    public record Forecast(String placeEn, String placeKn, double latitude, double longitude, String timezone,
                           Instant fetchedAt, String source, String sourceUrl, double rainMmLimit,
                           int rainChanceLimit, double heavyRainMmLimit, LocalDate firstRainDay,
                           int rainDays, List<Day> days) {
    }
}
