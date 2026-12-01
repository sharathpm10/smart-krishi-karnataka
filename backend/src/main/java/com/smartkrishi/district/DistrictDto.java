package com.smartkrishi.district;

/** What the API sends to the frontend (we never expose JPA entities directly). */
public record DistrictDto(Long id, String code, String nameEn, String nameKn) {

    static DistrictDto from(District d) {
        return new DistrictDto(d.getId(), d.getCode(), d.getNameEn(), d.getNameKn());
    }
}
