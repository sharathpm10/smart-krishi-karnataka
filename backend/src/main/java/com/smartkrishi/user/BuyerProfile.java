package com.smartkrishi.user;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "buyer_profiles")
public class BuyerProfile {

    @Id
    @Column(name = "user_id")
    private Long userId;

    @Column(name = "business_name", nullable = false, length = 150)
    private String businessName;

    @Column(name = "gst_number", length = 15)
    private String gstNumber;

    @Column(name = "apmc_license_number", length = 50)
    private String apmcLicenseNumber;

    protected BuyerProfile() {
    }

    public BuyerProfile(Long userId, String businessName, String gstNumber, String apmcLicenseNumber) {
        this.userId = userId;
        this.businessName = businessName;
        this.gstNumber = gstNumber;
        this.apmcLicenseNumber = apmcLicenseNumber;
    }

    public Long getUserId() { return userId; }
    public String getBusinessName() { return businessName; }
    public String getGstNumber() { return gstNumber; }
    public String getApmcLicenseNumber() { return apmcLicenseNumber; }
}
