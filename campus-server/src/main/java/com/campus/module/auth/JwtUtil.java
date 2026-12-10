package com.campus.module.auth;

import com.campus.common.LoginUser;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Date;
import java.util.Set;

@Component
public class JwtUtil {

    private final SecretKey key;
    private final Duration ttl;

    public JwtUtil(@Value("${campus.jwt.secret}") String secret,
                   @Value("${campus.jwt.ttl-hours:8}") long ttlHours) {
        // HS256 要求密钥 >= 32 字节；不足时用 SHA-256 派生补齐，避免启动后才在签发时报错
        byte[] raw = secret.getBytes(StandardCharsets.UTF_8);
        if (raw.length < 32) {
            try {
                raw = java.security.MessageDigest.getInstance("SHA-256").digest(raw);
            } catch (java.security.NoSuchAlgorithmException e) {
                throw new IllegalStateException("SHA-256 不可用", e);
            }
        }
        this.key = new SecretKeySpec(raw, "HmacSHA256");
        this.ttl = Duration.ofHours(ttlHours);
    }

    public String issue(Long userId, String username, Set<String> roles) {
        Date now = new Date();
        return Jwts.builder()
                .subject(String.valueOf(userId))
                .claim("username", username)
                .claim("roles", String.join(",", roles))
                .issuedAt(now).expiration(new Date(now.getTime() + ttl.toMillis()))
                .signWith(key).compact();
    }

    public LoginUser parse(String token) {
        Claims c = Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
        Set<String> roles = Set.of(c.get("roles", String.class).split(","));
        return new LoginUser(Long.valueOf(c.getSubject()), c.get("username", String.class), roles);
    }
}
