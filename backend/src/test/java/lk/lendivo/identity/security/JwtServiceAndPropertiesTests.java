package lk.lendivo.identity.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import javax.crypto.SecretKey;
import lk.lendivo.identity.domain.RoleCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class JwtServiceAndPropertiesTests {

    private static final String TEST_SECRET = "unit-test-jwt-secret-key-with-at-least-32-bytes!!";
    private JwtProperties properties;
    private JwtService jwtService;

    @BeforeEach
    void setUp() {
        properties = new JwtProperties();
        properties.setSecret(TEST_SECRET);
        properties.setIssuer("lendivo-api");
        properties.setAudience("lendivo-client");
        properties.setExpirationSeconds(3600);
        properties.validate();
        jwtService = new JwtService(properties);
    }

    @Test
    void jwtPropertiesFailsFastWhenSecretIsMissingOrTooShort() {
        JwtProperties missing = new JwtProperties();
        missing.setSecret("   ");
        assertThatThrownBy(missing::validate)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("JWT_SECRET");

        JwtProperties shortSecret = new JwtProperties();
        shortSecret.setSecret("too-short-secret");
        assertThatThrownBy(shortSecret::validate)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("32 UTF-8 bytes")
                .hasMessageNotContaining("too-short-secret");
    }

    @Test
    void jwtPropertiesFailsFastOnInvalidIssuerAudienceOrExpiration() {
        JwtProperties badIssuer = new JwtProperties();
        badIssuer.setSecret(TEST_SECRET);
        badIssuer.setIssuer(" ");
        assertThatThrownBy(badIssuer::validate).isInstanceOf(IllegalStateException.class);

        JwtProperties badAudience = new JwtProperties();
        badAudience.setSecret(TEST_SECRET);
        badAudience.setAudience("");
        assertThatThrownBy(badAudience::validate).isInstanceOf(IllegalStateException.class);

        JwtProperties badExpiration = new JwtProperties();
        badExpiration.setSecret(TEST_SECRET);
        badExpiration.setExpirationSeconds(0);
        assertThatThrownBy(badExpiration::validate).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void generateAndValidateTokenSucceedsWithExpectedClaims() {
        UUID userId = UUID.randomUUID();
        Instant now = Instant.now();
        String token = jwtService.generateToken(
                userId,
                "customer@example.com",
                List.of(RoleCode.CUSTOMER, RoleCode.SHOP_OWNER),
                now,
                now.plusSeconds(600)
        );

        AuthenticatedUserPrincipal principal = jwtService.parseAndValidate(token);
        assertThat(principal.userId()).isEqualTo(userId);
        assertThat(principal.email()).isEqualTo("customer@example.com");
        assertThat(principal.roles()).containsExactlyInAnyOrder(RoleCode.CUSTOMER, RoleCode.SHOP_OWNER);
    }

    @Test
    void parseRejectsExpiredTokenWithTokenExpiredCode() {
        UUID userId = UUID.randomUUID();
        Instant issuedAt = Instant.now().minusSeconds(600);
        Instant expiredAt = Instant.now().minusSeconds(60);
        String expiredToken = jwtService.generateToken(
                userId,
                "expired@example.com",
                Set.of(RoleCode.CUSTOMER),
                issuedAt,
                expiredAt
        );

        assertThatThrownBy(() -> jwtService.parseAndValidate(expiredToken))
                .isInstanceOf(JwtValidationException.class)
                .satisfies(ex -> assertThat(((JwtValidationException) ex).getErrorCode())
                        .isEqualTo(JwtService.ERROR_CODE_TOKEN_EXPIRED));
    }

    @Test
    void parseRejectsTamperedMalformedAndWrongIssuerTokens() {
        UUID userId = UUID.randomUUID();
        Instant now = Instant.now();
        String validToken = jwtService.generateToken(
                userId,
                "user@example.com",
                Set.of(RoleCode.CUSTOMER),
                now,
                now.plusSeconds(300)
        );

        String tampered = validToken.substring(0, validToken.length() - 2)
                + (validToken.endsWith("ab") ? "cd" : "ab");

        assertThatThrownBy(() -> jwtService.parseAndValidate(tampered))
                .isInstanceOf(JwtValidationException.class)
                .satisfies(ex -> assertThat(((JwtValidationException) ex).getErrorCode())
                        .isEqualTo(JwtService.ERROR_CODE_INVALID_TOKEN));

        assertThatThrownBy(() -> jwtService.parseAndValidate("not.a.valid.jwt"))
                .isInstanceOf(JwtValidationException.class)
                .satisfies(ex -> assertThat(((JwtValidationException) ex).getErrorCode())
                        .isEqualTo(JwtService.ERROR_CODE_INVALID_TOKEN));

        SecretKey key = Keys.hmacShaKeyFor(TEST_SECRET.getBytes(StandardCharsets.UTF_8));
        String wrongIssuerToken = Jwts.builder()
                .issuer("wrong-issuer")
                .audience().add("lendivo-client").and()
                .subject(userId.toString())
                .claim("email", "user@example.com")
                .claim("roles", List.of("CUSTOMER"))
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(300)))
                .signWith(key, Jwts.SIG.HS256)
                .compact();

        assertThatThrownBy(() -> jwtService.parseAndValidate(wrongIssuerToken))
                .isInstanceOf(JwtValidationException.class)
                .satisfies(ex -> assertThat(((JwtValidationException) ex).getErrorCode())
                        .isEqualTo(JwtService.ERROR_CODE_INVALID_TOKEN));
    }
}
