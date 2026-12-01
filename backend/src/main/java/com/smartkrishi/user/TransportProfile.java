package com.smartkrishi.user;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "transport_profiles")
public class TransportProfile {

    @Id
    @Column(name = "user_id")
    private Long userId;

    @Column(name = "driving_license_number", nullable = false, length = 20)
    private String drivingLicenseNumber;

    protected TransportProfile() {
    }

    public TransportProfile(Long userId, String drivingLicenseNumber) {
        this.userId = userId;
        this.drivingLicenseNumber = drivingLicenseNumber;
    }

    public Long getUserId() { return userId; }
    public String getDrivingLicenseNumber() { return drivingLicenseNumber; }
}
