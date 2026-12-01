package com.smartkrishi.user;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;

@Entity
@Table(name = "farmer_profiles")
public class FarmerProfile {

    @Id
    @Column(name = "user_id")
    private Long userId;

    @Column(nullable = false, length = 100)
    private String village;

    @Column(length = 100)
    private String taluk;

    @Column(precision = 9, scale = 6)
    private BigDecimal latitude;

    @Column(precision = 9, scale = 6)
    private BigDecimal longitude;

    protected FarmerProfile() {
    }

    public FarmerProfile(Long userId, String village, String taluk) {
        this.userId = userId;
        this.village = village;
        this.taluk = taluk;
    }

    public Long getUserId() { return userId; }
    public String getVillage() { return village; }
    public String getTaluk() { return taluk; }
    public BigDecimal getLatitude() { return latitude; }
    public BigDecimal getLongitude() { return longitude; }
}
