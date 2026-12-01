package com.smartkrishi.auth;

import com.smartkrishi.auth.AuthDtos.AuthResponse;
import com.smartkrishi.auth.AuthDtos.LoginRequest;
import com.smartkrishi.auth.AuthDtos.RegisterRequest;
import com.smartkrishi.auth.AuthDtos.UserDto;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * POST /api/auth/register  (public)  create a Farmer, Buyer or Transport account
 * POST /api/auth/login     (public)  phone + password -> login token
 * GET  /api/auth/me        (logged in) who am I?
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public AuthResponse register(@Valid @RequestBody RegisterRequest request, HttpServletRequest http) {
        return authService.register(request, http);
    }

    @PostMapping("/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest request, HttpServletRequest http) {
        return authService.login(request, http);
    }

    @GetMapping("/me")
    public UserDto me() {
        return authService.me(CurrentUser.id());
    }
}
