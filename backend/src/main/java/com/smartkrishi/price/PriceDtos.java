package com.smartkrishi.price;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** Shapes of the price API responses. All prices are Rs per quintal. */
public final class PriceDtos {

    private PriceDtos() {
    }

    public record SourceDto(Long id, String code, String name, String website, boolean demo, String description) {
    }

    /**
     * One market's price for one crop on one day.
     * demo = true means the number is made up (DEMO source) and must be shown with a DEMO label.
     * daysOld / stale tell the user how fresh the price is (stale = older than 3 days).
     */
    public record PriceRow(Long marketId, String marketCode, String marketNameEn, String marketNameKn,
                           String districtNameEn, String districtNameKn, String variety, LocalDate priceDate,
                           BigDecimal minPrice, BigDecimal maxPrice, BigDecimal modalPrice, BigDecimal arrivalQuintal,
                           String sourceCode, String sourceName, boolean demo, long daysOld, boolean stale,
                           Instant addedAt) {
    }

    public record LatestPrices(Long cropId, String cropNameEn, String cropNameKn, String unit, LocalDate today,
                               int staleAfterDays, List<PriceRow> rows) {
    }

    public record HistoryPoint(LocalDate priceDate, String variety, BigDecimal minPrice, BigDecimal maxPrice,
                               BigDecimal modalPrice, BigDecimal arrivalQuintal, String sourceCode, boolean demo) {
    }

    public record PriceHistory(Long cropId, String cropNameEn, String cropNameKn, Long marketId, String marketNameEn,
                               String marketNameKn, int days, List<HistoryPoint> points) {
    }

    /** A problem in one line of an uploaded CSV. line counts from 1 (the header is line 1). */
    public record RowError(int line, String column, String code) {
    }

    /**
     * Result of a CSV upload. If errors is not empty, NOTHING was saved (all-or-nothing),
     * so the admin can fix the file and upload it again.
     */
    public record ImportResult(boolean ok, Long batchId, int rowsTotal, int rowsImported, int rowsDuplicate,
                               List<RowError> errors, boolean errorsTruncated) {
    }

    public record BatchDto(Long id, String sourceCode, String sourceName, boolean demo, String sourceReference,
                           String fileName, int rowsTotal, int rowsImported, int rowsDuplicate,
                           String uploadedByName, Instant createdAt, long pricesStillStored) {
    }

    /**
     * One market on the price map: where it is, and its latest price for the chosen crop
     * (price = null when the market has no price for this crop yet).
     * locationApproximate = true unless an admin verified the location.
     */
    public record MapMarket(Long marketId, String marketCode, String marketNameEn, String marketNameKn,
                            String districtNameEn, String districtNameKn, double latitude, double longitude,
                            boolean locationApproximate, PriceRow price) {
    }

    public record PriceMap(Long cropId, String cropNameEn, String cropNameKn, String unit, LocalDate today,
                           int staleAfterDays, int marketsWithoutLocation, List<MapMarket> markets) {
    }
}
