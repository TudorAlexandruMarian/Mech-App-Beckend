package com.example.Mech_App.utils;

import com.example.Mech_App.configs.JwtProperties;
import com.example.Mech_App.enums.UserRole;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;

@Component
public class JwtUtil {

    private final JwtProperties props;
    private final SecretKey key;

    /** The dev default from application.yml; public in the repository, so never valid in production. */
    static final String DEV_DEFAULT_SECRET = "mech-app-secret-key-change-in-production-min-256-bits";

    public JwtUtil(JwtProperties props, Environment environment) {
        this.props = props;
        String secret = props.getSecret();
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("JWT_SECRET must be set and at least 32 bytes long.");
        }
        if (environment.acceptsProfiles(Profiles.of("prod")) && DEV_DEFAULT_SECRET.equals(secret)) {
            throw new IllegalStateException("JWT_SECRET is the public development default; set a new random secret for production.");
        }
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }

    public String generateAccessToken(Long userId, String subject, UserRole role, Long clientId) {
        Date now = new Date();
        Date exp = new Date(now.getTime() + props.getAccessValidityMs());
        return Jwts.builder()
                .subject(String.valueOf(userId))
                .claim("subj", subject)
                .claim("role", role.name())
                .claim("clientId", clientId)
                .claim("type", "access")
                .issuedAt(now)
                .expiration(exp)
                .signWith(key)
                .compact();
    }

    public String generateRefreshToken(Long userId) {
        Date now = new Date();
        Date exp = new Date(now.getTime() + props.getRefreshValidityMs());
        return Jwts.builder()
                .subject(String.valueOf(userId))
                .claim("type", "refresh")
                .issuedAt(now)
                .expiration(exp)
                .signWith(key)
                .compact();
    }

    public Claims parseToken(String token) {
        return Jwts.parser()
                .verifyWith(key)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    public boolean isAccessToken(Claims claims) {
        return "access".equals(claims.get("type", String.class));
    }

    public boolean isRefreshToken(Claims claims) {
        return "refresh".equals(claims.get("type", String.class));
    }
}
