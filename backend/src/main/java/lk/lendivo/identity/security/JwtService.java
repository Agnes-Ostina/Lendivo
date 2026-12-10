package lk.lendivo.identity.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Collection;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import javax.crypto.SecretKey;
import lk.lendivo.identity.domain.Role;
import lk.lendivo.identity.domain.RoleCode;
import lk.lendivo.identity.domain.User;
import org.springframework.stereotype.Service;

@Service
public class JwtService {

    public static final String ERROR_CODE_INVALID_TOKEN = "INVALID_TOKEN";
    public static final String ERROR_CODE_TOKEN_EXPIRED = "TOKEN_EXPIRED";

    private static final String CLAIM_EMAIL = "email";
    private static final String CLAIM_ROLES = "roles";

    private final JwtProperties properties;
    private final SecretKey signingKey;

    public JwtService(JwtProperties properties) {
        this.properties = properties;
        this.signingKey = Keys.hmacShaKeyFor(properties.getSecret().getBytes(StandardCharsets.UTF_8));
    }

    public String generateToken(User user) {
        List<RoleCode> roleCodes = user.getRoles().stream()
                .map(Role::getRoleCode)
                .sorted()
                .toList();
        Instant now = Instant.now();
        Instant expiresAt = now.plusSeconds(properties.getExpirationSeconds());
        return generateToken(user.getId(), user.getEmail(), roleCodes, now, expiresAt);
    }

    public String generateToken(
            UUID userId,
            String email,
            Collection<RoleCode> roles,
            Instant issuedAt,
            Instant expiresAt
    ) {
        List<String> roleNames = roles.stream()
                .map(RoleCode::name)
                .distinct()
                .sorted()
                .toList();

        return Jwts.builder()
                .issuer(properties.getIssuer())
                .audience().add(properties.getAudience()).and()
                .subject(userId.toString())
                .claim(CLAIM_EMAIL, email)
                .claim(CLAIM_ROLES, roleNames)
                .issuedAt(Date.from(issuedAt))
                .expiration(Date.from(expiresAt))
                .signWith(signingKey, Jwts.SIG.HS256)
                .compact();
    }

    public AuthenticatedUserPrincipal parseAndValidate(String token) {
        if (token == null || token.isBlank()) {
            throw new JwtValidationException(ERROR_CODE_INVALID_TOKEN, "Invalid authentication token.");
        }

        Claims claims;
        try {
            claims = Jwts.parser()
                    .verifyWith(signingKey)
                    .requireIssuer(properties.getIssuer())
                    .requireAudience(properties.getAudience())
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
        } catch (ExpiredJwtException ex) {
            throw new JwtValidationException(ERROR_CODE_TOKEN_EXPIRED, "Authentication token has expired.");
        } catch (JwtException | IllegalArgumentException ex) {
            throw new JwtValidationException(ERROR_CODE_INVALID_TOKEN, "Invalid authentication token.");
        }

        UUID userId = parseUserId(claims.getSubject());
        String email = parseEmail(claims.get(CLAIM_EMAIL));
        Set<RoleCode> roles = parseRoles(claims.get(CLAIM_ROLES));

        return new AuthenticatedUserPrincipal(userId, email, roles);
    }

    public long getExpirationSeconds() {
        return properties.getExpirationSeconds();
    }

    private UUID parseUserId(String subject) {
        if (subject == null || subject.isBlank()) {
            throw new JwtValidationException(ERROR_CODE_INVALID_TOKEN, "Invalid authentication token.");
        }
        try {
            return UUID.fromString(subject);
        } catch (IllegalArgumentException ex) {
            throw new JwtValidationException(ERROR_CODE_INVALID_TOKEN, "Invalid authentication token.");
        }
    }

    private String parseEmail(Object rawEmail) {
        if (!(rawEmail instanceof String email) || email.isBlank()) {
            throw new JwtValidationException(ERROR_CODE_INVALID_TOKEN, "Invalid authentication token.");
        }
        return email;
    }

    private Set<RoleCode> parseRoles(Object rawRoles) {
        if (!(rawRoles instanceof Collection<?> roleList) || roleList.isEmpty()) {
            throw new JwtValidationException(ERROR_CODE_INVALID_TOKEN, "Invalid authentication token.");
        }
        Set<RoleCode> parsed = new LinkedHashSet<>();
        for (Object item : roleList) {
            if (!(item instanceof String roleName) || roleName.isBlank()) {
                throw new JwtValidationException(ERROR_CODE_INVALID_TOKEN, "Invalid authentication token.");
            }
            try {
                parsed.add(RoleCode.valueOf(roleName));
            } catch (IllegalArgumentException ex) {
                throw new JwtValidationException(ERROR_CODE_INVALID_TOKEN, "Invalid authentication token.");
            }
        }
        return parsed;
    }
}
