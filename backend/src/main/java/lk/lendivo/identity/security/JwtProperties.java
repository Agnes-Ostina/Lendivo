package lk.lendivo.identity.security;

import java.nio.charset.StandardCharsets;
import org.springframework.boot.context.properties.ConfigurationProperties;
import jakarta.annotation.PostConstruct;

@ConfigurationProperties(prefix = "lendivo.security.jwt")
public class JwtProperties {

    public static final int MIN_SECRET_BYTES = 32;

    private String secret;
    private String issuer = "lendivo-api";
    private String audience = "lendivo-client";
    private long expirationSeconds = 3600L;

    @PostConstruct
    void validate() {
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException(
                    "JWT signing secret is not configured. Set the JWT_SECRET environment variable (minimum 32 UTF-8 bytes).");
        }
        int secretLength = secret.getBytes(StandardCharsets.UTF_8).length;
        if (secretLength < MIN_SECRET_BYTES) {
            throw new IllegalStateException(
                    "JWT signing secret is too short for HS256 signing. Provide at least 32 UTF-8 bytes via JWT_SECRET.");
        }
        if (issuer == null || issuer.isBlank()) {
            throw new IllegalStateException("JWT issuer (lendivo.security.jwt.issuer) must not be blank.");
        }
        if (audience == null || audience.isBlank()) {
            throw new IllegalStateException("JWT audience (lendivo.security.jwt.audience) must not be blank.");
        }
        if (expirationSeconds <= 0) {
            throw new IllegalStateException("JWT expirationSeconds must be greater than zero.");
        }
    }

    public String getSecret() {
        return secret;
    }

    public void setSecret(String secret) {
        this.secret = secret;
    }

    public String getIssuer() {
        return issuer;
    }

    public void setIssuer(String issuer) {
        this.issuer = issuer;
    }

    public String getAudience() {
        return audience;
    }

    public void setAudience(String audience) {
        this.audience = audience;
    }

    public long getExpirationSeconds() {
        return expirationSeconds;
    }

    public void setExpirationSeconds(long expirationSeconds) {
        this.expirationSeconds = expirationSeconds;
    }
}
