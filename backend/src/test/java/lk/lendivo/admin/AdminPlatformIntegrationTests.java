package lk.lendivo.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasItem;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.sql.DataSource;
import lk.lendivo.admin.repository.AdminAuditLogRepository;
import lk.lendivo.catalogue.repository.ItemCategoryRepository;
import lk.lendivo.catalogue.repository.RentalItemRepository;
import lk.lendivo.identity.domain.Role;
import lk.lendivo.identity.domain.RoleCode;
import lk.lendivo.identity.domain.User;
import lk.lendivo.identity.repository.RoleRepository;
import lk.lendivo.identity.repository.UserRepository;
import lk.lendivo.payment.repository.PaymentTransactionRepository;
import lk.lendivo.payment.repository.ProviderPaymentSettingsRepository;
import lk.lendivo.pricing.repository.ProviderPricingRuleRepository;
import lk.lendivo.reservation.repository.ReservationRepository;
import lk.lendivo.shop.repository.ShopLocationRepository;
import lk.lendivo.shop.repository.ShopRepository;
import lk.lendivo.storage.ObjectStorageService;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationInfo;
import org.flywaydb.core.api.MigrationState;
import org.flywaydb.core.api.output.MigrateResult;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
class AdminPlatformIntegrationTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private AdminAuditLogRepository auditLogRepository;

    @Autowired
    private PaymentTransactionRepository paymentTransactionRepository;

    @Autowired
    private ProviderPaymentSettingsRepository paymentSettingsRepository;

    @Autowired
    private ProviderPricingRuleRepository pricingRuleRepository;

    @Autowired
    private ReservationRepository reservationRepository;

    @Autowired
    private RentalItemRepository rentalItemRepository;

    @Autowired
    private ItemCategoryRepository itemCategoryRepository;

    @Autowired
    private ShopRepository shopRepository;

    @Autowired
    private ShopLocationRepository shopLocationRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private Flyway flyway;

    @Autowired
    private DataSource dataSource;

    @MockitoBean
    private ObjectStorageService objectStorageService;

    private final List<UUID> createdReservationIds = new ArrayList<>();
    private final List<UUID> createdProviderProfileIds = new ArrayList<>();
    private final List<UUID> createdRuleIds = new ArrayList<>();
    private final List<UUID> createdItemIds = new ArrayList<>();
    private final List<UUID> createdShopIds = new ArrayList<>();
    private final List<UUID> createdUserIds = new ArrayList<>();

    @BeforeEach
    void setUpStorageStub() {
        reset(objectStorageService);
        when(objectStorageService.generatePresignedGetUrl(anyString()))
                .thenAnswer(inv -> "https://silo.local.test/presigned/" + inv.getArgument(0, String.class));
    }

    @AfterEach
    void cleanUp() throws Exception {
        for (UUID userId : createdUserIds) {
            try (Connection conn = dataSource.getConnection();
                 PreparedStatement ps = conn.prepareStatement(
                         "DELETE FROM admin_audit_logs WHERE admin_user_id = ?")) {
                ps.setObject(1, userId);
                ps.executeUpdate();
            }
        }
        for (UUID resId : createdReservationIds) {
            paymentTransactionRepository.deleteAll(
                    paymentTransactionRepository.findAllByReservationIdOrderByCreatedAtDesc(resId));
        }
        if (!createdReservationIds.isEmpty()) {
            reservationRepository.deleteAllById(createdReservationIds);
            createdReservationIds.clear();
        }
        for (UUID profileId : createdProviderProfileIds) {
            paymentSettingsRepository.findByProviderProfileId(profileId)
                    .ifPresent(paymentSettingsRepository::delete);
        }
        createdProviderProfileIds.clear();
        if (!createdRuleIds.isEmpty()) {
            pricingRuleRepository.deleteAllById(createdRuleIds);
            createdRuleIds.clear();
        }
        if (!createdItemIds.isEmpty()) {
            rentalItemRepository.deleteAllById(createdItemIds);
            createdItemIds.clear();
        }
        for (UUID shopId : createdShopIds) {
            shopLocationRepository.deleteAll(
                    shopLocationRepository.findAllByShopIdOrderByPrimaryLocationDescCreatedAtAsc(shopId));
        }
        if (!createdShopIds.isEmpty()) {
            shopRepository.deleteAllById(createdShopIds);
            createdShopIds.clear();
        }
        if (!createdUserIds.isEmpty()) {
            userRepository.deleteAllById(createdUserIds);
            createdUserIds.clear();
        }
    }

    @Test
    void flywayV10AppliesCleanlyAndAdminEndpointsEnforceStrictAdminOnlyAuthorization() throws Exception {
        MigrationInfo[] applied = flyway.info().applied();
        assertThat(applied)
                .anySatisfy(info -> {
                    assertThat(info.getVersion().getVersion()).isEqualTo("10");
                    assertThat(info.getScript()).isEqualTo("V10__create_admin_audit_and_moderation.sql");
                    assertThat(info.getState()).isEqualTo(MigrationState.SUCCESS);
                });

        String isolatedSchema = "adm_v10_" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        try (Connection conn = dataSource.getConnection();
             Statement stmt = conn.createStatement()) {
            stmt.execute("CREATE SCHEMA " + isolatedSchema);
            try {
                MigrateResult result = Flyway.configure()
                        .dataSource(dataSource)
                        .locations("classpath:db/migration")
                        .schemas(isolatedSchema)
                        .defaultSchema(isolatedSchema)
                        .baselineOnMigrate(false)
                        .load()
                        .migrate();
                assertThat(result.migrationsExecuted).isGreaterThanOrEqualTo(10);
            } finally {
                stmt.execute("DROP SCHEMA IF EXISTS " + isolatedSchema + " CASCADE");
            }
        }

        AuthSession admin = createAdminAndLogin("Platform Admin");
        AuthSession customer = registerAndLogin("Auth Customer", "CUSTOMER");
        AuthSession shopOwner = registerAndLogin("Auth Shop Owner", "SHOP_OWNER");
        AuthSession lender = registerAndLogin("Auth Lender", "INDIVIDUAL_LENDER");
        AuthSession seller = registerAndLogin("Auth Seller", "RELOCATION_SELLER");

        String[] adminPaths = {
                "/api/admin/dashboard/summary",
                "/api/admin/users",
                "/api/admin/providers",
                "/api/admin/listings",
                "/api/admin/reservations",
                "/api/admin/payments",
                "/api/admin/audit-logs"
        };

        for (String path : adminPaths) {
            // Unauthenticated -> 401
            mockMvc.perform(get(path)).andExpect(status().isUnauthorized());

            // All 4 non-admin roles -> 403
            for (AuthSession nonAdmin : List.of(customer, shopOwner, lender, seller)) {
                mockMvc.perform(get(path)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + nonAdmin.token()))
                        .andExpect(status().isForbidden());
            }

            // ADMIN -> 200
            mockMvc.perform(get(path)
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + admin.token()))
                    .andExpect(status().isOk());
        }
    }

    @Test
    void adminManagesUsersProvidersListingsOverviewsAndRecordsAuditLogsWhilePreservingHistory()
            throws Exception {
        AuthSession admin = createAdminAndLogin("Chief Admin");
        AuthSession shopOwner = registerAndLogin("Moderation Shop Owner", "SHOP_OWNER");
        AuthSession lender = registerAndLogin("Pending Lender", "INDIVIDUAL_LENDER");
        AuthSession relocationSeller = registerAndLogin("Relocation User", "RELOCATION_SELLER");
        AuthSession customer = registerAndLogin("Booked Customer", "CUSTOMER");

        // Create profiles: Shop Owner (PENDING), Individual Lender (PENDING), Relocation Seller (NOT_REQUIRED)
        UUID shopProfileId = createProviderProfile(shopOwner, "SHOP_OWNER", "Colombo Prime Rentals", null);
        UUID lenderProfileId = createProviderProfile(lender, "INDIVIDUAL_LENDER", "Lender Camera Gear", "941234567V");
        UUID relocationProfileId = createProviderProfile(relocationSeller, "RELOCATION_SELLER", "Moving Seller", null);

        // 1. Provider verification workflow
        // Relocation seller (NOT_REQUIRED) cannot be approved or rejected -> 409
        mockMvc.perform(post("/api/admin/providers/{id}/approve", relocationProfileId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + admin.token()))
                .andExpect(status().isConflict());

        // Approve pending Shop Owner -> APPROVED + audit log
        mockMvc.perform(post("/api/admin/providers/{id}/approve", shopProfileId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + admin.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("reason", "Business details verified"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verificationStatus").value("APPROVED"))
                .andExpect(jsonPath("$.verifiedByName").value("Chief Admin"));

        // Repeated approval rejected -> 409
        mockMvc.perform(post("/api/admin/providers/{id}/approve", shopProfileId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + admin.token()))
                .andExpect(status().isConflict());

        // Reject pending Individual Lender: missing reason -> 400, valid reason -> REJECTED + audit log
        mockMvc.perform(post("/api/admin/providers/{id}/reject", lenderProfileId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + admin.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("reason", ""))))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/admin/providers/{id}/reject", lenderProfileId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + admin.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("reason", "Incomplete address details"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verificationStatus").value("REJECTED"))
                .andExpect(jsonPath("$.verificationNote").value("Incomplete address details"));

        // 2. Create shop, pricing rule, published listing, reservation, and pending pay-at-shop transaction
        UUID shopId = createShop(shopOwner.token(), "Prime Rental Hub");
        Long categoryId = itemCategoryRepository.findAllByActiveTrueOrderByNameAsc().get(0).getId();

        // Enable pay-at-shop & create pricing rule with 20% advance
        mockMvc.perform(put("/api/provider/payment-settings")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + shopOwner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "onlinePaymentEnabled", true,
                                "payAtShopEnabled", true
                        ))))
                .andExpect(status().isOk());

        Map<String, Object> rulePayload = new LinkedHashMap<>();
        rulePayload.put("shopId", shopId);
        rulePayload.put("ruleName", "Admin Test Rule");
        rulePayload.put("rentalRateUnit", "DAILY");
        rulePayload.put("rentalRate", new BigDecimal("3000.00"));
        rulePayload.put("minRentalDuration", 1);
        rulePayload.put("advancePaymentType", "PERCENTAGE");
        rulePayload.put("advancePaymentValue", new BigDecimal("20.00"));
        rulePayload.put("refundableDeposit", new BigDecimal("5000.00"));
        rulePayload.put("lateFeeAmount", new BigDecimal("500.00"));
        rulePayload.put("lateFeeUnit", "DAILY");
        rulePayload.put("additionalChargeAmount", BigDecimal.ZERO);
        MvcResult ruleRes = mockMvc.perform(post("/api/provider/pricing-rules")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + shopOwner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(rulePayload)))
                .andExpect(status().isCreated())
                .andReturn();
        createdRuleIds.add(UUID.fromString(
                objectMapper.readTree(ruleRes.getResponse().getContentAsString()).get("id").asText()));

        UUID itemId = createAndPublishShopItem(shopOwner.token(), shopId, categoryId, "Canon EOS R5 Pro");
        UUID reservationId = createReservation(customer.token(), itemId);
        MvcResult payInit = mockMvc.perform(post("/api/payments/initiate")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customer.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "reservationId", reservationId,
                                "paymentPurpose", "ADVANCE_PAYMENT",
                                "paymentMethod", "PAY_AT_SHOP"
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        UUID paymentId = UUID.fromString(
                objectMapper.readTree(payInit.getResponse().getContentAsString())
                        .get("transaction").get("id").asText());

        // 3. Listing moderation: deactivate -> hidden from provider publish -> reactivate to UNPUBLISHED
        mockMvc.perform(post("/api/admin/listings/{id}/deactivate", itemId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + admin.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("reason", ""))))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/admin/listings/{id}/deactivate", itemId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + admin.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("reason", "Policy violation review"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.listingStatus").value("DEACTIVATED"))
                .andExpect(jsonPath("$.moderationReason").value("Policy violation review"));

        // Provider cannot self-publish a DEACTIVATED listing (400)
        mockMvc.perform(patch("/api/catalogue/items/{id}/publish", itemId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + shopOwner.token()))
                .andExpect(status().isBadRequest());

        // Reactivate -> moves back to UNPUBLISHED (never jumps straight to PUBLISHED)
        mockMvc.perform(post("/api/admin/listings/{id}/reactivate", itemId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + admin.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("reason", "Resolved after review"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.listingStatus").value("UNPUBLISHED"));

        // Reactivating non-deactivated listing rejected (409)
        mockMvc.perform(post("/api/admin/listings/{id}/reactivate", itemId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + admin.token()))
                .andExpect(status().isConflict());

        // 4. User account management: self-disable blocked, disable customer preserves reservation & payment
        mockMvc.perform(patch("/api/admin/users/{id}/status", admin.userId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + admin.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "targetStatus", "DISABLED",
                                "reason", "Self disable test"
                        ))))
                .andExpect(status().isConflict());

        mockMvc.perform(patch("/api/admin/users/{id}/status", customer.userId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + admin.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "targetStatus", "DISABLED",
                                "reason", "Abusive behavior reported"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accountStatus").value("DISABLED"))
                .andExpect(jsonPath("$.reservationCount").value(1))
                .andExpect(jsonPath("$.paymentTransactionCount").value(1));

        // Disabled customer is blocked from logging in and accessing /api/auth/me (401)
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", customer.email(),
                                "password", "Password123!"
                        ))))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/auth/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customer.token()))
                .andExpect(status().isUnauthorized());

        // Historical reservation and payment transaction remain completely intact!
        mockMvc.perform(get("/api/admin/reservations/{id}", reservationId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + admin.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(reservationId.toString()));

        MvcResult payDetail = mockMvc.perform(get("/api/admin/payments/{id}", paymentId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + admin.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(paymentId.toString()))
                .andReturn();
        assertThat(payDetail.getResponse().getContentAsString()).doesNotContain("passwordHash");

        // Reactivate customer -> succeeds & restores login
        mockMvc.perform(patch("/api/admin/users/{id}/status", customer.userId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + admin.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "targetStatus", "ACTIVE",
                                "reason", "Appeal approved"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accountStatus").value("ACTIVE"));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", customer.email(),
                                "password", "Password123!"
                        ))))
                .andExpect(status().isOk());

        // 5. Verify dashboard summary, search/filters, and complete audit log trail
        mockMvc.perform(get("/api/admin/dashboard/summary")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + admin.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalUsers").value(greaterThanOrEqualTo(5)))
                .andExpect(jsonPath("$.totalListings").value(greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.totalReservations").value(greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.totalPaymentTransactions").value(greaterThanOrEqualTo(1)));

        mockMvc.perform(get("/api/admin/users")
                        .param("search", customer.email())
                        .param("role", "CUSTOMER")
                        .param("status", "ACTIVE")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + admin.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));

        mockMvc.perform(get("/api/admin/audit-logs")
                        .param("adminUserId", admin.userId().toString())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + admin.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(6))
                .andExpect(jsonPath("$.items[*].actionType", hasItem("PROVIDER_APPROVED")))
                .andExpect(jsonPath("$.items[*].actionType", hasItem("PROVIDER_REJECTED")))
                .andExpect(jsonPath("$.items[*].actionType", hasItem("LISTING_DEACTIVATED")))
                .andExpect(jsonPath("$.items[*].actionType", hasItem("LISTING_REACTIVATED")))
                .andExpect(jsonPath("$.items[*].actionType", hasItem("ACCOUNT_DISABLED")))
                .andExpect(jsonPath("$.items[*].actionType", hasItem("ACCOUNT_REACTIVATED")));
    }

    private AuthSession createAdminAndLogin(String fullName) throws Exception {
        String email = "adm_" + UUID.randomUUID().toString().substring(0, 8) + "@lendivo.test";
        String password = "AdminPassword123!";
        Role adminRole = roleRepository.findByRoleCode(RoleCode.ADMIN).orElseThrow();
        User admin = new User(fullName, email, passwordEncoder.encode(password), "+94770000001");
        admin.addRole(adminRole);
        User saved = userRepository.saveAndFlush(admin);
        createdUserIds.add(saved.getId());

        MvcResult login = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", email,
                                "password", password
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        String token = objectMapper.readTree(login.getResponse().getContentAsString())
                .get("accessToken").asText();
        return new AuthSession(saved.getId(), email, token);
    }

    private AuthSession registerAndLogin(String fullName, String role) throws Exception {
        String email = "usr_" + UUID.randomUUID().toString().substring(0, 8) + "@lendivo.test";
        String password = "Password123!";
        MvcResult reg = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "fullName", fullName,
                                "email", email,
                                "password", password,
                                "phoneNumber", "+94771234567",
                                "role", role
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        UUID userId = UUID.fromString(
                objectMapper.readTree(reg.getResponse().getContentAsString()).get("id").asText());
        createdUserIds.add(userId);

        MvcResult login = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", email,
                                "password", password
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        String token = objectMapper.readTree(login.getResponse().getContentAsString())
                .get("accessToken").asText();
        return new AuthSession(userId, email, token);
    }

    private UUID createProviderProfile(
            AuthSession session,
            String providerType,
            String displayName,
            String nicNumber
    ) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("providerType", providerType);
        body.put("displayName", displayName);
        body.put("contactPersonName", "Manager");
        body.put("contactEmail", session.email());
        body.put("contactPhone", "+94771234567");
        body.put("addressLine", "50 Galle Road");
        body.put("city", "Colombo");
        body.put("district", "Colombo");
        if (nicNumber != null) {
            body.put("nicNumber", nicNumber);
        }

        MvcResult res = mockMvc.perform(post("/api/providers/profile")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isCreated())
                .andReturn();
        UUID id = UUID.fromString(
                objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asText());
        createdProviderProfileIds.add(id);
        return id;
    }

    private UUID createShop(String token, String name) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/shops")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", name,
                                "description", "Rental equipment shop",
                                "contactPhone", "+94112345678",
                                "contactEmail", "shop@lendivo.test",
                                "rentalTerms", "Standard terms"
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        UUID id = UUID.fromString(
                objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asText());
        createdShopIds.add(id);
        return id;
    }

    private UUID createAndPublishShopItem(
            String token,
            UUID shopId,
            Long categoryId,
            String name
    ) throws Exception {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("ownerType", "SHOP");
        payload.put("shopId", shopId.toString());
        payload.put("categoryId", categoryId);
        payload.put("name", name);
        payload.put("description", "Pro camera rental kit");
        payload.put("rentalRate", new BigDecimal("3000.00"));
        payload.put("rentalRateUnit", "DAILY");
        payload.put("refundableDeposit", new BigDecimal("5000.00"));
        payload.put("totalQuantity", 2);

        MvcResult res = mockMvc.perform(post("/api/catalogue/items")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(payload)))
                .andExpect(status().isCreated())
                .andReturn();
        UUID id = UUID.fromString(
                objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asText());
        createdItemIds.add(id);

        mockMvc.perform(patch("/api/catalogue/items/{id}/publish", id)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk());
        return id;
    }

    private UUID createReservation(String customerToken, UUID itemId) throws Exception {
        LocalDate start = LocalDate.now(ZoneOffset.UTC).plusDays(5);
        LocalDate end = start.plusDays(2);
        MvcResult res = mockMvc.perform(post("/api/reservations")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "startDate", start.toString(),
                                "endDate", end.toString(),
                                "items", List.of(Map.of("rentalItemId", itemId.toString(), "quantity", 1))
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        UUID id = UUID.fromString(
                objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asText());
        createdReservationIds.add(id);
        return id;
    }

    private record AuthSession(UUID userId, String email, String token) {
    }
}
