package com.smartkrishi.trade;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** Requests and responses for listings, offers and orders. Prices are Rs per quintal. */
public final class TradeDtos {

    private TradeDtos() {
    }

    // ---------- listings ----------

    public record CreateListingRequest(
            @NotNull(message = "REQUIRED") Long cropId,
            @Size(max = 60, message = "TOO_LONG") String variety,
            @NotNull(message = "REQUIRED") @Pattern(regexp = "A|B|C|UNGRADED", message = "INVALID") String qualityGrade,
            @NotNull(message = "REQUIRED") @DecimalMin(value = "0.1", message = "OUT_OF_RANGE")
            @DecimalMax(value = "10000", message = "OUT_OF_RANGE") BigDecimal quantityQuintal,
            @DecimalMin(value = "1", message = "OUT_OF_RANGE")
            @DecimalMax(value = "1000000", message = "OUT_OF_RANGE") BigDecimal askingPrice,
            @NotNull(message = "REQUIRED") LocalDate availableFrom,
            @NotBlank(message = "REQUIRED") @Size(max = 100, message = "TOO_LONG") String village,
            @DecimalMin(value = "11.0", message = "OUT_OF_KARNATAKA")
            @DecimalMax(value = "19.0", message = "OUT_OF_KARNATAKA") Double pickupLat,
            @DecimalMin(value = "73.5", message = "OUT_OF_KARNATAKA")
            @DecimalMax(value = "79.0", message = "OUT_OF_KARNATAKA") Double pickupLng,
            @Size(max = 500, message = "TOO_LONG") String notes) {
    }

    public record ListingDto(
            Long id, Long cropId, String cropNameEn, String cropNameKn, String variety, String qualityGrade,
            BigDecimal quantityQuintal, BigDecimal remainingQuintal, BigDecimal askingPrice, LocalDate availableFrom,
            String village, String districtNameEn, String districtNameKn, String notes, String status,
            String farmerName, Instant createdAt,
            // for the farmer: how many open offers; for the buyer: their own open offer on it, if any
            int openOffers, Long myOpenOfferId) {
    }

    // ---------- offers ----------

    public record OfferRequest(
            @NotNull(message = "REQUIRED") @DecimalMin(value = "1", message = "OUT_OF_RANGE")
            @DecimalMax(value = "1000000", message = "OUT_OF_RANGE") BigDecimal pricePerQuintal,
            @NotNull(message = "REQUIRED") @DecimalMin(value = "0.1", message = "OUT_OF_RANGE")
            @DecimalMax(value = "10000", message = "OUT_OF_RANGE") BigDecimal quantityQuintal,
            @Size(max = 300, message = "TOO_LONG") String message) {
    }

    public record OfferEvent(String actor, String action, BigDecimal pricePerQuintal, BigDecimal quantityQuintal,
                             String message, Instant createdAt) {
    }

    /**
     * One negotiation. myTurn = the other side made the last move, so I can accept, counter or reject.
     * No phone numbers here: they are shared only after an order exists.
     */
    public record OfferDto(
            Long id, Long listingId, String cropNameEn, String cropNameKn, String variety, String qualityGrade,
            String village, String districtNameEn, String districtNameKn, BigDecimal listingRemaining,
            BigDecimal askingPrice, String listingStatus,
            String farmerName, String buyerName, String buyerBusiness,
            BigDecimal pricePerQuintal, BigDecimal quantityQuintal, BigDecimal totalAmount,
            String lastActionBy, String status, boolean myTurn, Long orderId, Instant updatedAt,
            List<OfferEvent> events) {
    }

    // ---------- orders ----------

    public record TransportSummary(Long id, String status, String vehicleType, int trips, BigDecimal distanceKm,
                                   String distanceMethod, BigDecimal ratePerKm, BigDecimal fare, String dropLabel,
                                   String transporterName, String transporterPhone, String vehicleRegistration) {
    }

    public record OrderDto(
            Long id, Long listingId, String cropNameEn, String cropNameKn, String variety, String qualityGrade,
            BigDecimal quantityQuintal, BigDecimal pricePerQuintal, BigDecimal totalAmount, String status,
            String cancelReason, String village, String districtNameEn, String districtNameKn,
            // the OTHER side, including the phone number (shared because the order exists)
            String counterpartRole, String counterpartName, String counterpartPhone, String counterpartBusiness,
            Instant createdAt, TransportSummary transport) {
    }

    public record CancelRequest(@Size(max = 255, message = "TOO_LONG") String reason) {
    }
}
