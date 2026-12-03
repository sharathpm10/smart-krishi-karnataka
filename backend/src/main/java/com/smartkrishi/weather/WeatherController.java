package com.smartkrishi.weather;

import com.smartkrishi.common.ApiException;
import com.smartkrishi.weather.WeatherDtos.Forecast;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * GET /api/weather/district/{id}         7-day forecast for a district's headquarters town (any logged-in user)
 * GET /api/weather/point?lat=..&lng=..   7-day forecast for a point in Karnataka, e.g. a market (any logged-in user)
 */
@RestController
public class WeatherController {

    private final WeatherService weather;

    public WeatherController(WeatherService weather) {
        this.weather = weather;
    }

    @GetMapping("/api/weather/district/{id}")
    public Forecast district(@PathVariable long id) {
        return weather.forDistrict(id);
    }

    @GetMapping("/api/weather/point")
    public Forecast point(@RequestParam double lat, @RequestParam double lng) {
        // the same Karnataka limits as the net-return calculator
        if (lat < 11.0 || lat > 19.0 || lng < 73.5 || lng > 79.0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "OUT_OF_KARNATAKA", "That place is outside Karnataka");
        }
        return weather.forPoint(lat, lng);
    }
}
