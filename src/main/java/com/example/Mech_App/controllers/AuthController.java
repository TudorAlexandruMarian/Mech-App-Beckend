package com.example.Mech_App.controllers;

import com.example.Mech_App.bo.User;
import com.example.Mech_App.configs.CustomResponseStatusException;
import com.example.Mech_App.configs.LoginRateLimiter;
import jakarta.servlet.http.HttpServletRequest;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import com.example.Mech_App.enums.UserRole;
import com.example.Mech_App.models.AdminCreateRequest;
import com.example.Mech_App.models.AuthResponse;
import com.example.Mech_App.models.LoginRequest;
import com.example.Mech_App.models.RefreshRequest;
import com.example.Mech_App.repositories.UserRepository;
import com.example.Mech_App.services.AuthService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final LoginRateLimiter rateLimiter;

    @Value("${api-key:}")
    private String configuredApiKey;

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@RequestBody LoginRequest request, HttpServletRequest http) {
        String account = rateLimitAccount(request);
        String ip = http.getRemoteAddr();
        rateLimiter.checkAllowed(account, ip);
        try {
            AuthResponse response = authService.login(request);
            rateLimiter.recordSuccess(account);
            return ResponseEntity.ok(response);
        } catch (CustomResponseStatusException e) {
            if (e.getStatus() == HttpStatus.UNAUTHORIZED) {
                rateLimiter.recordFailure(account, ip);
            }
            throw e;
        }
    }

    /** Admin: the email. Client: the phone part of "phone-identifier", so guessing identifiers for one phone is limited. */
    private static String rateLimitAccount(LoginRequest request) {
        if ("ADMIN".equalsIgnoreCase(request.getRole())) {
            return request.getEmail() == null || request.getEmail().isBlank() ? null : "admin:" + request.getEmail();
        }
        String phone = request.getPhone();
        if (phone == null || phone.isBlank()) return null;
        int dash = phone.indexOf('-');
        return "client:" + (dash >= 0 ? phone.substring(0, dash) : phone);
    }

    @PostMapping("/refresh")
    public ResponseEntity<AuthResponse> refresh(@RequestBody RefreshRequest request) {
        return ResponseEntity.ok(authService.refresh(request));
    }

    @PostMapping("/admin")
    public ResponseEntity<String> createAdminUser(
            @RequestHeader(name = "X-API-KEY", required = true) String apiKey,
            @RequestBody AdminCreateRequest request,
            HttpServletRequest http
    ) {
        if (configuredApiKey == null || configuredApiKey.isBlank()) {
            // ADMIN_API_KEY not configured: the endpoint does not exist
            throw new CustomResponseStatusException(HttpStatus.NOT_FOUND, "Not found.");
        }
        String ip = http.getRemoteAddr();
        rateLimiter.checkAllowed(null, ip);
        boolean keyMatches = apiKey != null && MessageDigest.isEqual(
                apiKey.getBytes(StandardCharsets.UTF_8), configuredApiKey.getBytes(StandardCharsets.UTF_8));
        if (!keyMatches) {
            rateLimiter.recordFailure(null, ip);
            throw new CustomResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid API key.");
        }

        String email = request.getEmail();
        String password = request.getPassword();

        if (email == null || email.isBlank()) {
            throw new CustomResponseStatusException(HttpStatus.BAD_REQUEST, "Email is required.");
        }
        if (password == null || password.length() < 12) {
            throw new CustomResponseStatusException(HttpStatus.BAD_REQUEST, "Password must have at least 12 characters.");
        }

        if (userRepository.existsByEmail(email)) {
            throw new CustomResponseStatusException(HttpStatus.CONFLICT, "A user with this email already exists.");
        }

        User user = new User();
        user.setEmail(email.trim());
        user.setPasswordHash(passwordEncoder.encode(password));
        user.setRole(UserRole.ADMIN);

        userRepository.save(user);

        return ResponseEntity.status(HttpStatus.CREATED)
                .body("Admin user created successfully.");
    }
}
