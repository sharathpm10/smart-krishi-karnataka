package com.smartkrishi.district;

/** What the API sends to the frontend (we never expose JPA entities directly). */
public record DistrictDto(Long id, String code, String nameEn, String nameKn,
                          String centreTown, Double latitude, Double longitude) {

    static DistrictDto from(District d) {
        return new DistrictDto(d.getId(), d.getCode(), d.getNameEn(), d.getNameKn(), d.getCentreTown(),
                d.getLatitude() == null ? null : d.getLatitude().doubleValue(),
                d.getLongitude() == null ? null : d.getLongitude().doubleValue());
    }
}
