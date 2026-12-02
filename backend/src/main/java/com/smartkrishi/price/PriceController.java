package com.smartkrishi.price;

import com.smartkrishi.price.PriceDtos.LatestPrices;
import com.smartkrishi.price.PriceDtos.PriceHistory;
import com.smartkrishi.price.PriceDtos.PriceMap;
import com.smartkrishi.price.PriceDtos.SourceDto;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Price screens for every logged-in user (farmer, buyer, transporter, admin).
 * GET /api/prices/latest?cropId=11&districtId=20   each market's latest price for a crop
 * GET /api/prices/history?cropId=11&marketId=4&days=30
 * GET /api/prices/sources                          where prices come from (and which are DEMO)
 */
@RestController
@RequestMapping("/api/prices")
public class PriceController {

    private final PriceQueryService prices;

    public PriceController(PriceQueryService prices) {
        this.prices = prices;
    }

    @GetMapping("/latest")
    public LatestPrices latest(@RequestParam long cropId, @RequestParam(required = false) Long districtId) {
        return prices.latest(cropId, districtId);
    }

    /** Every market with a location, and its latest price for this crop (for the price map). */
    @GetMapping("/map")
    public PriceMap map(@RequestParam long cropId) {
        return prices.map(cropId);
    }

    @GetMapping("/history")
    public PriceHistory history(@RequestParam long cropId, @RequestParam long marketId,
                                @RequestParam(defaultValue = "30") int days) {
        int safeDays = Math.max(7, Math.min(days, 365));
        return prices.history(cropId, marketId, safeDays);
    }

    @GetMapping("/sources")
    public List<SourceDto> sources() {
        return prices.sources();
    }
}
