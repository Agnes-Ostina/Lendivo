package lk.lendivo.provider;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.sql.DataSource;
import lk.lendivo.identity.domain.Role;
import lk.lendivo.identity.domain.RoleCode;
import lk.lendivo.identity.domain.User;
import lk.lendivo.identity.repository.RoleRepository;
import lk.lendivo.identity.repository.UserRepository;
import lk.lendivo.provider.domain.ProviderProfile;
import lk.lendivo.provider.domain.ProviderType;
import lk.lendivo.provider.domain.VerificationStatus;
import lk.lendivo.provider.exception.ProviderNotApprovedException;
import lk.lendivo.provider.repository.ProviderProfileRepository;
import lk.lendivo.provider.service.ProviderEligibilityService;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationInfo;
import org.flywaydb.core.api.MigrationState;
import org.flywaydb.core.api.output.MigrateResult;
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
class ProviderProfileIntegrationTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private ProviderProfileRepository providerProfileRepository;

    @Autowired
    private ProviderEligibilityService providerEligibilityService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private Flyway flyway;

    @Autowired
    private DataSource dataSource;

    private final List<UUID> createdUserIds = new ArrayList<>();

    @AfterEach
    void cleanUp() {
        if (!createdUserIds.isEmpty()) {
            // Deleting users cascades to user_roles and provider_profiles
            userRepository.deleteAllById(createdUserIds);
            createdUserIds.clear();
        }
    }

    @Test
    void flywayV2MigrationAppliesCleanlyAlongsideV1InIsolatedSchema() throws Exception {
        MigrationInfo[] applied = flyway.info().applied();
        assertThat(applied)
                .anySatisfy(info -> {
                    assertThat(info.getVersion().getVersion()).isEqualTo("2");
                    assertThat(info.getScript()).isEqualTo("V2__create_provider_profiles.sql");
                    assertThat(info.getState()).isEqualTo(MigrationState.SUCCESS);
                });

        String isolatedSchema = "provider_v2_" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        try (Connection conn = dataSource.getConnection();
             Statement stmt = conn.createStatement()) {
            stmt.execute("CREATE SCHEMA " + isolatedSchema);
        }

        try {
            MigrateResult result = Flyway.configure()
                    .dataSource(dataSource)
                    .schemas(isolatedSchema)
                    .defaultSchema(isolatedSchema)
                    .locations("classpath:db/migration")
                    .baselineOnMigrate(false)
                    .validateOnMigrate(true)
                    .load()
                    .migrate();

            assertThat(result.migrationsExecuted).isGreaterThanOrEqualTo(2);

            try (Connection conn = dataSource.getConnection();
                 PreparedStatement ps = conn.prepareStatement(
                         "SELECT table_name FROM information_schema.tables "
                                 + "WHERE table_schema = ? AND table_name = 'provider_profiles'")) {
                ps.setString(1, isolatedSchema);
                try (ResultSet rs = ps.executeQuery()) {
                    assertThat(rs.next()).isTrue();
                }
            }
        } finally {
            try (Connection conn = dataSource.getConnection();
                 Statement stmt = conn.createStatement()) {
                stmt.execute("DROP SCHEMA IF EXISTS " + isolatedSchema + " CASCADE");
            }
        }
    }

    @Test
    void shopOwnerCanCreateRetrieveUpdateProfileAndStartsPendingApproval() throws Exception {
        TestAccount shopOwner = registerAndLogin("Shop Owner", "SHOP_OWNER");

        // Status before onboarding
        mockMvc.perform(get("/api/providers/profile/status")
                        .header(HttpHeaders.AUTHORIZATION, bearer(shopOwner.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasProfile").value(false))
                .andExpect(jsonPath("$.providerType").value("SHOP_OWNER"))
                .andExpect(jsonPath("$.requiresVerification").value(true))
                .andExpect(jsonPath("$.eligibleToPublishListings").value(false));

        // GET before onboarding -> 404
        mockMvc.perform(get("/api/providers/profile")
                        .header(HttpHeaders.AUTHORIZATION, bearer(shopOwner.token())))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PROVIDER_PROFILE_NOT_FOUND"));

        // Create profile
        Map<String, Object> createPayload = shopOwnerPayload();
        mockMvc.perform(post("/api/providers/profile")
                        .header(HttpHeaders.AUTHORIZATION, bearer(shopOwner.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createPayload)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNotEmpty())
                .andExpect(jsonPath("$.userId").value(shopOwner.userId().toString()))
                .andExpect(jsonPath("$.providerType").value("SHOP_OWNER"))
                .andExpect(jsonPath("$.displayName").value("Kandy Tool Rentals"))
                .andExpect(jsonPath("$.contactPersonName").value("Kasun Jayawardena"))
                .andExpect(jsonPath("$.contactEmail").value("shop@kandytools.lk"))
                .andExpect(jsonPath("$.verificationStatus").value("PENDING"))
                .andExpect(jsonPath("$.requiresVerification").value(true))
                .andExpect(jsonPath("$.eligibleToPublishListings").value(false));

        // Eligibility service blocks unapproved shop owner
        assertThat(providerEligibilityService.canPublishListings(shopOwner.userId(), ProviderType.SHOP_OWNER))
                .isFalse();
        assertThatThrownBy(() ->
                providerEligibilityService.assertCanPublishListings(shopOwner.userId(), ProviderType.SHOP_OWNER))
                .isInstanceOf(ProviderNotApprovedException.class);

        // Retrieve profile & status
        mockMvc.perform(get("/api/providers/profile")
                        .header(HttpHeaders.AUTHORIZATION, bearer(shopOwner.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.displayName").value("Kandy Tool Rentals"))
                .andExpect(jsonPath("$.verificationStatus").value("PENDING"));

        mockMvc.perform(get("/api/providers/profile/status")
                        .header(HttpHeaders.AUTHORIZATION, bearer(shopOwner.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasProfile").value(true))
                .andExpect(jsonPath("$.verificationStatus").value("PENDING"));

        // Update profile
        Map<String, Object> updatePayload = new LinkedHashMap<>(createPayload);
        updatePayload.remove("providerType");
        updatePayload.put("displayName", "Kandy Pro Tool Rentals");
        updatePayload.put("city", "Peradeniya");
        updatePayload.put("description", "Updated rental equipment catalogue.");

        mockMvc.perform(put("/api/providers/profile")
                        .header(HttpHeaders.AUTHORIZATION, bearer(shopOwner.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updatePayload)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.displayName").value("Kandy Pro Tool Rentals"))
                .andExpect(jsonPath("$.city").value("Peradeniya"))
                .andExpect(jsonPath("$.verificationStatus").value("PENDING"));

        // Duplicate creation rejected with 409
        mockMvc.perform(post("/api/providers/profile")
                        .header(HttpHeaders.AUTHORIZATION, bearer(shopOwner.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createPayload)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_PROVIDER_PROFILE"));

        // Persisted APPROVED status grants listing eligibility
        ProviderProfile persisted = providerProfileRepository
                .findByUserIdAndProviderType(shopOwner.userId(), ProviderType.SHOP_OWNER)
                .orElseThrow();
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(
                     "UPDATE provider_profiles SET verification_status = 'APPROVED' WHERE id = ?")) {
            ps.setObject(1, persisted.getId());
            assertThat(ps.executeUpdate()).isEqualTo(1);
        }

        assertThat(providerEligibilityService.canPublishListings(shopOwner.userId(), ProviderType.SHOP_OWNER))
                .isTrue();
        mockMvc.perform(get("/api/providers/profile")
                        .header(HttpHeaders.AUTHORIZATION, bearer(shopOwner.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verificationStatus").value("APPROVED"))
                .andExpect(jsonPath("$.eligibleToPublishListings").value(true));
    }

    @Test
    void individualLenderRequiresValidNicAndRelocationSellerDoesNotRequireAdminReview() throws Exception {
        TestAccount lender = registerAndLogin("Lender User", "INDIVIDUAL_LENDER");

        // Invalid NIC format rejected with 400
        Map<String, Object> badNicPayload = new LinkedHashMap<>();
        badNicPayload.put("providerType", "INDIVIDUAL_LENDER");
        badNicPayload.put("displayName", "Saman Camera Lending");
        badNicPayload.put("contactEmail", "saman@example.com");
        badNicPayload.put("contactPhone", "+94771234567");
        badNicPayload.put("addressLine", "14 Lake Road");
        badNicPayload.put("city", "Colombo");
        badNicPayload.put("district", "Colombo");
        badNicPayload.put("nicNumber", "INVALID-NIC");

        mockMvc.perform(post("/api/providers/profile")
                        .header(HttpHeaders.AUTHORIZATION, bearer(lender.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(badNicPayload)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors.nicNumber").isNotEmpty());

        // Valid 12-digit NIC succeeds with PENDING status
        badNicPayload.put("nicNumber", "199812345678");
        mockMvc.perform(post("/api/providers/profile")
                        .header(HttpHeaders.AUTHORIZATION, bearer(lender.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(badNicPayload)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.providerType").value("INDIVIDUAL_LENDER"))
                .andExpect(jsonPath("$.nicNumber").value("199812345678"))
                .andExpect(jsonPath("$.verificationStatus").value("PENDING"))
                .andExpect(jsonPath("$.requiresVerification").value(true))
                .andExpect(jsonPath("$.eligibleToPublishListings").value(false));

        // Relocation Seller receives NOT_REQUIRED (no invented approval workflow)
        TestAccount seller = registerAndLogin("Seller User", "RELOCATION_SELLER");
        Map<String, Object> sellerPayload = new LinkedHashMap<>();
        sellerPayload.put("providerType", "RELOCATION_SELLER");
        sellerPayload.put("displayName", "Nimali Household Relocation");
        sellerPayload.put("contactEmail", "nimali@example.com");
        sellerPayload.put("contactPhone", "+94712345678");
        sellerPayload.put("addressLine", "88 Park Lane");
        sellerPayload.put("city", "Galle");
        sellerPayload.put("district", "Galle");

        mockMvc.perform(post("/api/providers/profile")
                        .header(HttpHeaders.AUTHORIZATION, bearer(seller.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(sellerPayload)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.providerType").value("RELOCATION_SELLER"))
                .andExpect(jsonPath("$.verificationStatus").value("NOT_REQUIRED"))
                .andExpect(jsonPath("$.requiresVerification").value(false))
                .andExpect(jsonPath("$.eligibleToPublishListings").value(false));
    }

    @Test
    void enforcesAuthenticationRoleRestrictionsOwnershipAndImmutability() throws Exception {
        // 1. Unauthenticated -> 401
        mockMvc.perform(get("/api/providers/profile"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"));

        mockMvc.perform(post("/api/providers/profile")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(shopOwnerPayload())))
                .andExpect(status().isUnauthorized());

        // 2. CUSTOMER -> 403 ACCESS_DENIED
        TestAccount customer = registerAndLogin("Regular Customer", "CUSTOMER");
        mockMvc.perform(post("/api/providers/profile")
                        .header(HttpHeaders.AUTHORIZATION, bearer(customer.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(shopOwnerPayload())))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));

        mockMvc.perform(get("/api/providers/profile")
                        .header(HttpHeaders.AUTHORIZATION, bearer(customer.token())))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));

        // 3. ADMIN -> 403 ACCESS_DENIED on provider self-service endpoint
        TestAccount admin = createAdminAndLogin();
        mockMvc.perform(post("/api/providers/profile")
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(shopOwnerPayload())))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));

        // 4. Role mismatch (SHOP_OWNER attempting RELOCATION_SELLER) -> 403 PROVIDER_ROLE_MISMATCH
        TestAccount shopOwnerA = registerAndLogin("Shop A", "SHOP_OWNER");
        TestAccount shopOwnerB = registerAndLogin("Shop B", "SHOP_OWNER");

        Map<String, Object> mismatchPayload = new LinkedHashMap<>(shopOwnerPayload());
        mismatchPayload.put("providerType", "RELOCATION_SELLER");
        mockMvc.perform(post("/api/providers/profile")
                        .header(HttpHeaders.AUTHORIZATION, bearer(shopOwnerA.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(mismatchPayload)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("PROVIDER_ROLE_MISMATCH"));

        // 5. Attempt to create profile for another user -> 403 PROVIDER_OWNERSHIP_VIOLATION
        Map<String, Object> foreignUserPayload = new LinkedHashMap<>(shopOwnerPayload());
        foreignUserPayload.put("userId", shopOwnerB.userId().toString());
        mockMvc.perform(post("/api/providers/profile")
                        .header(HttpHeaders.AUTHORIZATION, bearer(shopOwnerA.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(foreignUserPayload)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("PROVIDER_OWNERSHIP_VIOLATION"));
        assertThat(providerProfileRepository.existsByUserIdAndProviderType(
                shopOwnerB.userId(), ProviderType.SHOP_OWNER)).isFalse();

        // 6. Attempt to self-set verificationStatus on create -> 400 IMMUTABLE_FIELD_UPDATE
        Map<String, Object> selfApprovePayload = new LinkedHashMap<>(shopOwnerPayload());
        selfApprovePayload.put("verificationStatus", "APPROVED");
        mockMvc.perform(post("/api/providers/profile")
                        .header(HttpHeaders.AUTHORIZATION, bearer(shopOwnerA.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(selfApprovePayload)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("IMMUTABLE_FIELD_UPDATE"));

        // Create legitimate profile for Shop A
        mockMvc.perform(post("/api/providers/profile")
                        .header(HttpHeaders.AUTHORIZATION, bearer(shopOwnerA.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(shopOwnerPayload())))
                .andExpect(status().isCreated());

        // Shop B still has no profile (strict isolation)
        mockMvc.perform(get("/api/providers/profile")
                        .header(HttpHeaders.AUTHORIZATION, bearer(shopOwnerB.token())))
                .andExpect(status().isNotFound());

        // 7. Attempt to change providerType on update -> 400 IMMUTABLE_FIELD_UPDATE
        Map<String, Object> changeTypeUpdate = new LinkedHashMap<>(shopOwnerPayload());
        changeTypeUpdate.put("providerType", "INDIVIDUAL_LENDER");
        mockMvc.perform(put("/api/providers/profile")
                        .header(HttpHeaders.AUTHORIZATION, bearer(shopOwnerA.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(changeTypeUpdate)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("IMMUTABLE_FIELD_UPDATE"));

        // 8. Attempt to modify verificationStatus on update -> 400 IMMUTABLE_FIELD_UPDATE
        Map<String, Object> changeStatusUpdate = new LinkedHashMap<>(shopOwnerPayload());
        changeStatusUpdate.remove("providerType");
        changeStatusUpdate.put("verificationStatus", "APPROVED");
        mockMvc.perform(put("/api/providers/profile")
                        .header(HttpHeaders.AUTHORIZATION, bearer(shopOwnerA.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(changeStatusUpdate)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("IMMUTABLE_FIELD_UPDATE"));

        // Confirm DB values stayed intact
        ProviderProfile afterAttempts = providerProfileRepository
                .findByUserIdAndProviderType(shopOwnerA.userId(), ProviderType.SHOP_OWNER)
                .orElseThrow();
        assertThat(afterAttempts.getProviderType()).isEqualTo(ProviderType.SHOP_OWNER);
        assertThat(afterAttempts.getVerificationStatus()).isEqualTo(VerificationStatus.PENDING);

        // 9. Validation of mandatory fields -> 400 VALIDATION_ERROR with fieldErrors
        mockMvc.perform(post("/api/providers/profile")
                        .header(HttpHeaders.AUTHORIZATION, bearer(shopOwnerB.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "providerType", "SHOP_OWNER",
                                "displayName", "",
                                "contactEmail", "not-an-email",
                                "contactPhone", "bad",
                                "addressLine", "",
                                "city", "",
                                "district", ""
                        ))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors.displayName").isNotEmpty())
                .andExpect(jsonPath("$.fieldErrors.contactEmail").isNotEmpty())
                .andExpect(jsonPath("$.fieldErrors.contactPhone").isNotEmpty())
                .andExpect(jsonPath("$.fieldErrors.addressLine").isNotEmpty());
    }

    private Map<String, Object> shopOwnerPayload() {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("providerType", "SHOP_OWNER");
        payload.put("displayName", "Kandy Tool Rentals");
        payload.put("contactPersonName", "Kasun Jayawardena");
        payload.put("contactEmail", "Shop@KandyTools.lk");
        payload.put("contactPhone", "+94 81 223 4567");
        payload.put("addressLine", "42 Peradeniya Road");
        payload.put("city", "Kandy");
        payload.put("district", "Kandy");
        payload.put("postalCode", "20000");
        payload.put("description", "Power tools and event gear rentals.");
        return payload;
    }

    private TestAccount registerAndLogin(String fullName, String role) throws Exception {
        String email = role.toLowerCase() + "." + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
        String password = "StrongPassword123!";

        MvcResult regResult = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "fullName", fullName,
                                "email", email,
                                "password", password,
                                "role", role
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        UUID userId = UUID.fromString(
                objectMapper.readTree(regResult.getResponse().getContentAsString()).get("id").asText());
        createdUserIds.add(userId);

        String token = login(email, password);
        return new TestAccount(userId, email, token);
    }

    private TestAccount createAdminAndLogin() throws Exception {
        String email = "admin." + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
        String password = "AdminPassword123!";
        Role adminRole = roleRepository.findByRoleCode(RoleCode.ADMIN).orElseThrow();
        User admin = new User("Platform Admin", email, passwordEncoder.encode(password), null);
        admin.addRole(adminRole);
        UUID adminId = userRepository.saveAndFlush(admin).getId();
        createdUserIds.add(adminId);
        return new TestAccount(adminId, email, login(email, password));
    }

    private String login(String email, String password) throws Exception {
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

    private static String bearer(String token) {
        return "Bearer " + token;
    }

    private record TestAccount(UUID userId, String email, String token) {
    }
}
