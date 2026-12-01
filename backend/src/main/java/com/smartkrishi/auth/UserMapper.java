package com.smartkrishi.auth;

import com.smartkrishi.auth.AuthDtos.UserDto;
import com.smartkrishi.district.District;
import com.smartkrishi.user.User;

/** Converts a User entity into the safe UserDto (never includes the password hash). */
public final class UserMapper {

    private UserMapper() {
    }

    public static UserDto toDto(User u) {
        District d = u.getDistrict();
        return new UserDto(
                u.getId(), u.getFullName(), u.getPhone(), u.getEmail(), u.getRole(), u.getStatus(),
                u.getStatusNote(), u.getPreferredLanguage(),
                d == null ? null : d.getId(),
                d == null ? null : d.getNameEn(),
                d == null ? null : d.getNameKn(),
                u.getCreatedAt(), u.getLastLoginAt());
    }
}
