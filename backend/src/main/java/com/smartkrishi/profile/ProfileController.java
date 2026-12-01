package com.smartkrishi.profile;

import com.smartkrishi.auth.AuthDtos.UserDto;
import com.smartkrishi.auth.CurrentUser;
import com.smartkrishi.auth.UserMapper;
import com.smartkrishi.common.ApiException;
import com.smartkrishi.user.BuyerProfile;
import com.smartkrishi.user.FarmerProfile;
import com.smartkrishi.user.BuyerProfileRepository;
import com.smartkrishi.user.FarmerProfileRepository;
import com.smartkrishi.user.TransportProfileRepository;
import com.smartkrishi.user.TransportProfile;
import com.smartkrishi.user.User;
import com.smartkrishi.user.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Each role reads its own profile. SecurityConfig already restricts
 * /api/farmer/** to FARMER, /api/buyer/** to BUYER and /api/transport/** to TRANSPORTER,
 * and every endpoint returns ONLY the logged-in user's own data.
 */
@RestController
public class ProfileController {

    public record FarmerProfileResponse(UserDto user, String village, String taluk) {
    }

    public record BuyerProfileResponse(UserDto user, String businessName, String gstNumber, String apmcLicenseNumber) {
    }

    public record TransportProfileResponse(UserDto user, String drivingLicenseNumber) {
    }

    private final UserRepository users;
    private final FarmerProfileRepository farmers;
    private final BuyerProfileRepository buyers;
    private final TransportProfileRepository transporters;

    public ProfileController(UserRepository users, FarmerProfileRepository farmers,
                             BuyerProfileRepository buyers, TransportProfileRepository transporters) {
        this.users = users;
        this.farmers = farmers;
        this.buyers = buyers;
        this.transporters = transporters;
    }

    @GetMapping("/api/farmer/profile")
    @Transactional(readOnly = true)
    public FarmerProfileResponse farmer() {
        User u = currentUser();
        FarmerProfile p = farmers.findById(u.getId()).orElseThrow(ProfileController::missing);
        return new FarmerProfileResponse(UserMapper.toDto(u), p.getVillage(), p.getTaluk());
    }

    @GetMapping("/api/buyer/profile")
    @Transactional(readOnly = true)
    public BuyerProfileResponse buyer() {
        User u = currentUser();
        BuyerProfile p = buyers.findById(u.getId()).orElseThrow(ProfileController::missing);
        return new BuyerProfileResponse(UserMapper.toDto(u), p.getBusinessName(), p.getGstNumber(), p.getApmcLicenseNumber());
    }

    @GetMapping("/api/transport/profile")
    @Transactional(readOnly = true)
    public TransportProfileResponse transport() {
        User u = currentUser();
        TransportProfile p = transporters.findById(u.getId()).orElseThrow(ProfileController::missing);
        return new TransportProfileResponse(UserMapper.toDto(u), p.getDrivingLicenseNumber());
    }

    private User currentUser() {
        return users.findById(CurrentUser.id())
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Please log in again"));
    }

    private static ApiException missing() {
        return new ApiException(HttpStatus.NOT_FOUND, "PROFILE_NOT_FOUND", "Profile not found");
    }
}
