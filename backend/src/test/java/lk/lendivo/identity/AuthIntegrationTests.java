package lk.lendivo.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lk.lendivo.identity.domain.Role;
import lk.lendivo.identity.domain.RoleCode;
import lk.lendivo.identity.domain.User;
import lk.lendivo.identity.repository.RoleRepository;
import lk.lendivo.identity.repository.UserRepository;
import lk.lendivo.identity.security.JwtService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
class AuthIntegrationTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtService jwtService;

    private final List<UUID> createdUserIds = new ArrayList<>();

    @AfterEach
    void cleanUpCreatedUsers() {
        if (!createdUserIds.isEmpty()) {
            userRepository.deleteAllById(createdUserIds);
            createdUserIds.clear();
        }
    }

    @Test
    void healthEndpointRemainsPublic() throws Exception {
        mockMvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void corsAllowsConfiguredFrontendOriginAndBlocksUntrustedOrigins() throws Exception {
        mockMvc.perform(options("/api/auth/login")
                        .header(HttpHeaders.ORIGIN, "http://localhost:5173")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "Authorization, Content-Type"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:5173"));

        mockMvc.perform(options("/api/auth/login")
                        .header(HttpHeaders.ORIGIN, "https://untrusted.example.com")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST"))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));
    }

    @Test
    void customerRegistrationDefaultsToCustomerAndHashesPassword() throws Exception {
        String rawEmail = "  Customer." + uniqueSuffix() + "@Example.COM  ";
        String expectedNormalizedEmail = rawEmail.trim().toLowerCase();
        String rawPassword = "StrongPassword123!";

        MvcResult result = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "fullName", "  Nimal Perera  ",
                                "email", rawEmail,
                                "password", rawPassword,
                                "phoneNumber", "+94771234567"
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNotEmpty())
                .andExpect(jsonPath("$.fullName").value("Nimal Perera"))
                .andExpect(jsonPath("$.email").value(expectedNormalizedEmail))
                .andExpect(jsonPath("$.phoneNumber").value("+94771234567"))
                .andExpect(jsonPath("$.accountStatus").value("ACTIVE"))
                .andExpect(jsonPath("$.roles", contains("CUSTOMER")))
                .andExpect(jsonPath("$.passwordHash").doesNotExist())
                .andExpect(jsonPath("$.password").doesNotExist())
                .andReturn();

        UUID userId = trackUserId(result);
        User persisted = userRepository.findWithRolesById(userId).orElseThrow();
        assertThat(persisted.getEmail()).isEqualTo(expectedNormalizedEmail);
        assertThat(persisted.getPasswordHash()).isNotEqualTo(rawPassword);
        assertThat(persisted.getPasswordHash()).startsWith("$2");
        assertThat(passwordEncoder.matches(rawPassword, persisted.getPasswordHash())).isTrue();
    }

    @Test
    void providerAndRelocationSellerRegistrationAssignRequestedRoles() throws Exception {
        for (RoleCode role : List.of(
                RoleCode.SHOP_OWNER,
                RoleCode.INDIVIDUAL_LENDER,
                RoleCode.RELOCATION_SELLER
        )) {
            String email = role.name().toLowerCase() + "." + uniqueSuffix() + "@example.com";
            MvcResult result = mockMvc.perform(post("/api/auth/register")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "fullName", "Provider " + role.name(),
                                    "email", email,
                                    "password", "StrongPassword123!",
                                    "role", role.name()
                            ))))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.roles", contains(role.name())))
                    .andExpect(jsonPath("$.passwordHash").doesNotExist())
                    .andReturn();

            trackUserId(result);
        }
    }

    @Test
    void duplicateEmailRegistrationIsRejectedCaseInsensitively() throws Exception {
        String baseEmail = "duplicate." + uniqueSuffix() + "@example.com";
        MvcResult first = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "fullName", "First User",
                                "email", baseEmail,
                                "password", "StrongPassword123!"
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        trackUserId(first);

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "fullName", "Second User",
                                "email", "  " + baseEmail.toUpperCase() + "  ",
                                "password", "AnotherStrong123!"
                        ))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_EMAIL"));
    }

    @Test
    void publicAdminRegistrationIsForbiddenAndValidationErrorsReturn400() throws Exception {
        String adminAttemptEmail = "admin.attempt." + uniqueSuffix() + "@example.com";

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "fullName", "Unauthorized Admin",
                                "email", adminAttemptEmail,
                                "password", "StrongPassword123!",
                                "role", "ADMIN"
                        ))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ROLE_NOT_ALLOWED"));

        assertThat(userRepository.existsByNormalizedEmail(adminAttemptEmail)).isFalse();

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "fullName", "",
                                "email", "not-an-email",
                                "password", "short"
                        ))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors.fullName").isNotEmpty())
                .andExpect(jsonPath("$.fieldErrors.email").isNotEmpty())
                .andExpect(jsonPath("$.fieldErrors.password").isNotEmpty());
    }

    @Test
    void loginReturnsSignedJwtAndRejectsInvalidCredentialsConsistently() throws Exception {
        String email = "login." + uniqueSuffix() + "@example.com";
        String password = "LoginSecret123!";
        registerAndTrack("Login User", email, password, "CUSTOMER");

        // Successful login with uppercase email variant
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", "  " + email.toUpperCase() + "  ",
                                "password", password
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresInSeconds").value(3600))
                .andExpect(jsonPath("$.user.email").value(email))
                .andExpect(jsonPath("$.user.roles", contains("CUSTOMER")))
                .andExpect(jsonPath("$.user.passwordHash").doesNotExist());

        // Wrong password vs unknown email must return the exact same error code and message
        MvcResult wrongPassword = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", email,
                                "password", "WrongPassword123!"
                        ))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"))
                .andReturn();

        MvcResult unknownEmail = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", "missing." + uniqueSuffix() + "@example.com",
                                "password", "WrongPassword123!"
                        ))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"))
                .andReturn();

        JsonNode wrongPwJson = objectMapper.readTree(wrongPassword.getResponse().getContentAsString());
        JsonNode unknownEmailJson = objectMapper.readTree(unknownEmail.getResponse().getContentAsString());
        assertThat(wrongPwJson.get("message").asText()).isEqualTo(unknownEmailJson.get("message").asText());
    }

    @Test
    void currentUserEndpointValidatesMissingInvalidTamperedAndExpiredTokens() throws Exception {
        String email = "me." + uniqueSuffix() + "@example.com";
        String password = "MyPassword123!";
        UUID userId = registerAndTrack("Current User", email, password, "CUSTOMER");
        String token = loginAndGetToken(email, password);

        // Missing token -> 401 AUTHENTICATION_REQUIRED
        mockMvc.perform(get("/api/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"));

        // Valid token -> 200 with safe user profile
        mockMvc.perform(get("/api/auth/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(userId.toString()))
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.roles", hasItem("CUSTOMER")))
                .andExpect(jsonPath("$.passwordHash").doesNotExist());

        // Tampered token -> 401 INVALID_TOKEN
        String tamperedToken = token.substring(0, token.length() - 3) + "xyz";
        mockMvc.perform(get("/api/auth/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tamperedToken))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_TOKEN"));

        // Malformed header -> 401 INVALID_TOKEN
        mockMvc.perform(get("/api/auth/me")
                        .header(HttpHeaders.AUTHORIZATION, "Basic dXNlcjpwYXNz"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_TOKEN"));

        // Expired token -> 401 TOKEN_EXPIRED
        Instant past = Instant.now().minusSeconds(600);
        String expiredToken = jwtService.generateToken(
                userId,
                email,
                Set.of(RoleCode.CUSTOMER),
                past,
                past.plusSeconds(60)
        );
        mockMvc.perform(get("/api/auth/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + expiredToken))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("TOKEN_EXPIRED"));
    }

    @Test
    void roleBasedAuthorizationEnforcesAccessForAllFiveRoles() throws Exception {
        String password = "RolePassword123!";

        String customerEmail = "role.customer." + uniqueSuffix() + "@example.com";
        registerAndTrack("Customer Role", customerEmail, password, "CUSTOMER");
        String customerToken = loginAndGetToken(customerEmail, password);

        String shopOwnerEmail = "role.shop." + uniqueSuffix() + "@example.com";
        registerAndTrack("Shop Role", shopOwnerEmail, password, "SHOP_OWNER");
        String shopOwnerToken = loginAndGetToken(shopOwnerEmail, password);

        String lenderEmail = "role.lender." + uniqueSuffix() + "@example.com";
        registerAndTrack("Lender Role", lenderEmail, password, "INDIVIDUAL_LENDER");
        String lenderToken = loginAndGetToken(lenderEmail, password);

        String sellerEmail = "role.seller." + uniqueSuffix() + "@example.com";
        registerAndTrack("Seller Role", sellerEmail, password, "RELOCATION_SELLER");
        String sellerToken = loginAndGetToken(sellerEmail, password);

        // Create an isolated ADMIN user directly via repository (never via public registration)
        String adminEmail = "role.admin." + uniqueSuffix() + "@example.com";
        Role adminRole = roleRepository.findByRoleCode(RoleCode.ADMIN).orElseThrow();
        User adminUser = new User("Platform Admin", adminEmail, passwordEncoder.encode(password), null);
        adminUser.addRole(adminRole);
        UUID adminId = userRepository.saveAndFlush(adminUser).getId();
        createdUserIds.add(adminId);
        String adminToken = loginAndGetToken(adminEmail, password);

        // Unauthenticated -> 401
        mockMvc.perform(get("/api/auth/access/admin"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"));

        // Each role succeeds on its own endpoint
        mockMvc.perform(get("/api/auth/access/customer").header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("CUSTOMER"));

        mockMvc.perform(get("/api/auth/access/shop-owner").header(HttpHeaders.AUTHORIZATION, "Bearer " + shopOwnerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("SHOP_OWNER"));

        mockMvc.perform(get("/api/auth/access/individual-lender").header(HttpHeaders.AUTHORIZATION, "Bearer " + lenderToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("INDIVIDUAL_LENDER"));

        mockMvc.perform(get("/api/auth/access/relocation-seller").header(HttpHeaders.AUTHORIZATION, "Bearer " + sellerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("RELOCATION_SELLER"));

        mockMvc.perform(get("/api/auth/access/admin").header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("ADMIN"));

        // Cross-role access -> 403 ACCESS_DENIED
        mockMvc.perform(get("/api/auth/access/admin").header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));

        mockMvc.perform(get("/api/auth/access/shop-owner").header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));

        mockMvc.perform(get("/api/auth/access/customer").header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));

        mockMvc.perform(get("/api/auth/access/relocation-seller").header(HttpHeaders.AUTHORIZATION, "Bearer " + lenderToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
    }

    private UUID registerAndTrack(String fullName, String email, String password, String role) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "fullName", fullName,
                                "email", email,
                                "password", password,
                                "role", role
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        return trackUserId(result);
    }

    private String loginAndGetToken(String email, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", email,
                                "password", password
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        return json.get("accessToken").asText();
    }

    private UUID trackUserId(MvcResult result) throws Exception {
        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        UUID id = UUID.fromString(json.get("id").asText());
        createdUserIds.add(id);
        return id;
    }

    private static String uniqueSuffix() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 10);
    }
}
