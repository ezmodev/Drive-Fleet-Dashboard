package com.drivefleet.api.config;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * The visitor's IP address (for rate limits). Behind the Cloudflare Pages proxy (deploy/cloudflare) every request
 * arrives from a Cloudflare address, so the proxy sends the real one in {@code X-Client-IP} together with a shared
 * secret; that header is trusted only when the secret matches {@code app.proxy.secret}. Otherwise the connection's
 * address is used (already resolved from X-Forwarded-For by server.forward-headers-strategy behind Caddy).
 */
@Component
public class ClientIpResolver {

    static final String SECRET_HEADER = "X-Proxy-Secret";
    static final String CLIENT_IP_HEADER = "X-Client-IP";

    private final byte[] secret;

    public ClientIpResolver(@Value("${app.proxy.secret:}") String secret) {
        this.secret = secret == null || secret.isBlank() ? null : secret.getBytes(StandardCharsets.UTF_8);
    }

    public String resolve(HttpServletRequest request) {
        String clientIp = request.getHeader(CLIENT_IP_HEADER);
        String given = request.getHeader(SECRET_HEADER);
        if (secret != null && given != null && clientIp != null && !clientIp.isBlank()
                && MessageDigest.isEqual(secret, given.getBytes(StandardCharsets.UTF_8))) {
            return clientIp.trim();
        }
        return request.getRemoteAddr();
    }
}
