package com.drivefleet.api.security;

import io.jsonwebtoken.io.DecodingException;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import javax.crypto.SecretKey;

/**
 * The single JWT signing key, built from the Base64 {@code jwt.secret.value} (env JWT_SECRET_VALUE).
 * Startup fails fast if it is missing, not Base64, or shorter than 256 bits.
 */
@Configuration
public class JwtConfiguration {

    @Bean
    public SecretKey jwtSecretKey(@Value("${jwt.secret.value:}") String jwtSecretValue) {
        if (jwtSecretValue == null || jwtSecretValue.isBlank()) {
            throw new IllegalStateException("JWT_SECRET_VALUE is not set (Base64 value, at least 32 bytes).");
        }
        byte[] keyBytes;
        try {
            keyBytes = Decoders.BASE64.decode(jwtSecretValue);
        } catch (DecodingException | IllegalArgumentException ex) {
            throw new IllegalStateException("JWT secret must be a valid Base64-encoded value.", ex);
        }
        if (keyBytes.length < 32) {
            throw new IllegalStateException("JWT secret must contain at least 32 decoded bytes.");
        }
        return Keys.hmacShaKeyFor(keyBytes);
    }
}
