package lk.lendivo.shop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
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
import lk.lendivo.provider.repository.ProviderProfileRepository;
import lk.lendivo.shop.repository.ShopLocationRepository;
import lk.lendivo.shop.repository.ShopRepository;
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
class ShopManagementIntegrationTests {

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
    private ShopRepository shopRepository;

    @Autowired
    private ShopLocationRepository shopLocationRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private Flyway flyway;

    @Autowired
    private DataSource dataSource;

    private final List<UUID> createdShopIds = new ArrayList<>();
    private final List<UUID> createdUserIds = new ArrayList<>();

    @AfterEach
    void cleanUp() {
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
    void flywayV3MigrationAppliesCleanlyAlongsideV1AndV2InIsolatedSchema() throws Exception {
        MigrationInfo[] applied = flyway.info().applied();
        assertThat(applied)
                .anySatisfy(info -> {
                    assertThat(info.getVersion().getVersion()).isEqualTo("3");
                    assertThat(info.getScript()).isEqualTo("V3__create_shops_and_locations.sql");
                    assertThat(info.getState()).isEqualTo(MigrationState.SUCCESS);
                });

        String isolatedSchema = "shop_v3_" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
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

            assertThat(result.migrationsExecuted).isGreaterThanOrEqualTo(3);

            try (Connection conn = dataSource.getConnection();
                 PreparedStatement ps = conn.prepareStatement(
                         "SELECT table_name FROM information_schema.tables "
                                 + "WHERE table_schema = ? AND table_name IN ('shops', 'shop_locations')")) {
                ps.setString(1, isolatedSchema);
                List<String> found = new ArrayList<>();
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        found.add(rs.getString(1));
                    }
                }
                assertThat(found).containsExactlyInAnyOrder("shops", "shop_locations");
            }
        } finally {
            try (Connection conn = dataSource.getConnection();
                 Statement stmt = conn.createStatement()) {
                stmt.execute("DROP SCHEMA IF EXISTS " + isolatedSchema + " CASCADE");
            }
        }
    }

    @Test
    void approvedShopOwnerCanManageShopsAndLocationsEndToEnd() throws Exception {
        TestAccount owner = createApprovedShopOwner("Approved Owner");

        // Create shop
        UUID shopId = createShopAndTrack(owner.token(), shopPayload("Colombo Gear Hub"));

        // Duplicate active shop name rejected with 409
        mockMvc.perform(post("/api/shops")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(shopPayload("  colombo gear hub  "))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_SHOP"));

        // List & retrieve owned shop
        mockMvc.perform(get("/api/shops")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(shopId.toString()))
                .andExpect(jsonPath("$[0].status").value("ACTIVE"));

        mockMvc.perform(get("/api/shops/" + shopId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Colombo Gear Hub"))
                .andExpect(jsonPath("$.rentalTerms").value("Valid NIC and refundable deposit required."));

        // Update shop
        Map<String, Object> updateShop = shopPayload("Colombo Pro Gear Hub");
        updateShop.put("rentalTerms", "Updated rental terms.");
        mockMvc.perform(put("/api/shops/" + shopId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateShop)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Colombo Pro Gear Hub"))
                .andExpect(jsonPath("$.rentalTerms").value("Updated rental terms."));

        // Add primary location (first active location defaults to primary = true)
        MvcResult loc1Result = mockMvc.perform(post("/api/shops/" + shopId + "/locations")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(locationPayload("Main Colombo Branch", true))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.locationName").value("Main Colombo Branch"))
                .andExpect(jsonPath("$.primaryLocation").value(true))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andReturn();
        UUID loc1Id = UUID.fromString(
                objectMapper.readTree(loc1Result.getResponse().getContentAsString()).get("id").asText());

        // Add second branch as primary -> demotes first branch cleanly
        Map<String, Object> branch2 = locationPayload("Nugegoda Branch", true);
        branch2.remove("latitude");
        branch2.remove("longitude");
        MvcResult loc2Result = mockMvc.perform(post("/api/shops/" + shopId + "/locations")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(branch2)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.primaryLocation").value(true))
                .andExpect(jsonPath("$.latitude").doesNotExist())
                .andReturn();
        UUID loc2Id = UUID.fromString(
                objectMapper.readTree(loc2Result.getResponse().getContentAsString()).get("id").asText());

        // List & retrieve specific location
        mockMvc.perform(get("/api/shops/" + shopId + "/locations")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].id").value(loc2Id.toString()))
                .andExpect(jsonPath("$[0].primaryLocation").value(true))
                .andExpect(jsonPath("$[1].id").value(loc1Id.toString()))
                .andExpect(jsonPath("$[1].primaryLocation").value(false));

        mockMvc.perform(get("/api/shops/" + shopId + "/locations/" + loc1Id)
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.locationName").value("Main Colombo Branch"));

        // Update location
        Map<String, Object> updateLoc = locationPayload("Main Colombo HQ", false);
        updateLoc.put("operatingHours", "Daily 9:00 AM - 7:00 PM");
        mockMvc.perform(put("/api/shops/" + shopId + "/locations/" + loc1Id)
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateLoc)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.locationName").value("Main Colombo HQ"))
                .andExpect(jsonPath("$.operatingHours").value("Daily 9:00 AM - 7:00 PM"));

        // Deactivate location
        mockMvc.perform(patch("/api/shops/" + shopId + "/locations/" + loc2Id + "/deactivate")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("INACTIVE"))
                .andExpect(jsonPath("$.primaryLocation").value(false));

        // Deactivate shop
        mockMvc.perform(patch("/api/shops/" + shopId + "/deactivate")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("INACTIVE"));

        // Updating an inactive shop is rejected
        mockMvc.perform(put("/api/shops/" + shopId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateShop)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    void enforcesApprovalOwnershipInactiveAccountAndRoleRestrictions() throws Exception {
        // 1. Unauthenticated -> 401
        mockMvc.perform(get("/api/shops"))
                .andExpect(status().isUnauthorized());

        // 2. CUSTOMER and INDIVIDUAL_LENDER -> 403 ACCESS_DENIED
        TestAccount customer = registerAndLogin("Customer", "CUSTOMER");
        mockMvc.perform(post("/api/shops")
                        .header(HttpHeaders.AUTHORIZATION, bearer(customer.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(shopPayload("Blocked Shop"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));

        TestAccount lender = registerAndLogin("Lender", "INDIVIDUAL_LENDER");
        mockMvc.perform(get("/api/shops")
                        .header(HttpHeaders.AUTHORIZATION, bearer(lender.token())))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));

        // 3. Unapproved (PENDING) Shop Owner cannot create a shop -> 403 PROVIDER_NOT_APPROVED
        TestAccount pendingOwner = registerAndLogin("Pending Owner", "SHOP_OWNER");
        createShopOwnerProfile(pendingOwner.token());
        mockMvc.perform(post("/api/shops")
                        .header(HttpHeaders.AUTHORIZATION, bearer(pendingOwner.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(shopPayload("Pending Shop"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("PROVIDER_NOT_APPROVED"));

        // 4. Cross-provider isolation: Owner B cannot access or mutate Owner A's shop or locations
        TestAccount ownerA = createApprovedShopOwner("Owner A");
        TestAccount ownerB = createApprovedShopOwner("Owner B");
        UUID shopAId = createShopAndTrack(ownerA.token(), shopPayload("Owner A Shop"));
        MvcResult locAResult = mockMvc.perform(post("/api/shops/" + shopAId + "/locations")
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerA.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(locationPayload("Owner A Branch", true))))
                .andExpect(status().isCreated())
                .andReturn();
        UUID locAId = UUID.fromString(
                objectMapper.readTree(locAResult.getResponse().getContentAsString()).get("id").asText());

        // Owner B's list does NOT contain Owner A's shop
        mockMvc.perform(get("/api/shops")
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerB.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));

        // Owner B cannot GET, PUT, or deactivate Owner A's shop
        mockMvc.perform(get("/api/shops/" + shopAId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerB.token())))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("SHOP_ACCESS_DENIED"));

        mockMvc.perform(put("/api/shops/" + shopAId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerB.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(shopPayload("Hijacked"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("SHOP_ACCESS_DENIED"));

        mockMvc.perform(patch("/api/shops/" + shopAId + "/deactivate")
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerB.token())))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("SHOP_ACCESS_DENIED"));

        // Owner B cannot spoof Owner A's providerProfileId when creating a shop
        ProviderProfile profileA = providerProfileRepository
                .findByUserIdAndProviderType(ownerA.userId(), ProviderType.SHOP_OWNER)
                .orElseThrow();
        Map<String, Object> spoofedPayload = shopPayload("Spoofed Shop");
        spoofedPayload.put("providerProfileId", profileA.getId().toString());
        mockMvc.perform(post("/api/shops")
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerB.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(spoofedPayload)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("SHOP_ACCESS_DENIED"));

        // Owner B cannot add, list, update, or deactivate locations on Owner A's shop
        mockMvc.perform(post("/api/shops/" + shopAId + "/locations")
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerB.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(locationPayload("Rogue Branch", false))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("SHOP_ACCESS_DENIED"));

        mockMvc.perform(get("/api/shops/" + shopAId + "/locations")
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerB.token())))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("SHOP_ACCESS_DENIED"));

        mockMvc.perform(put("/api/shops/" + shopAId + "/locations/" + locAId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerB.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(locationPayload("Hijacked Branch", false))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("SHOP_ACCESS_DENIED"));

        mockMvc.perform(patch("/api/shops/" + shopAId + "/locations/" + locAId + "/deactivate")
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerB.token())))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("SHOP_ACCESS_DENIED"));

        // 5. Inactive account cannot manage shops
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(
                     "UPDATE users SET account_status = 'SUSPENDED' WHERE id = ?")) {
            ps.setObject(1, ownerB.userId());
            ps.executeUpdate();
        }
        mockMvc.perform(post("/api/shops")
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerB.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(shopPayload("Inactive Owner Shop"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("SHOP_ACCESS_DENIED"));

        // 6. Administrator permissions: can inspect and deactivate shops/locations, cannot create shops
        TestAccount admin = createAdminAndLogin();
        mockMvc.perform(post("/api/shops")
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(shopPayload("Admin Shop"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));

        mockMvc.perform(get("/api/shops/" + shopAId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(shopAId.toString()));

        mockMvc.perform(get("/api/shops/" + shopAId + "/locations")
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));

        mockMvc.perform(patch("/api/shops/" + shopAId + "/deactivate")
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("INACTIVE"));
    }

    @Test
    void validatesShopAndLocationInputsCoordinatesAndNotFoundReferences() throws Exception {
        TestAccount owner = createApprovedShopOwner("Validation Owner");
        UUID shopId = createShopAndTrack(owner.token(), shopPayload("Validation Gear Shop"));

        // Invalid shop creation payload
        mockMvc.perform(post("/api/shops")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "",
                                "contactPhone", "bad",
                                "contactEmail", "not-an-email"
                        ))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors.name").isNotEmpty())
                .andExpect(jsonPath("$.fieldErrors.contactPhone").isNotEmpty())
                .andExpect(jsonPath("$.fieldErrors.contactEmail").isNotEmpty());

        // Invalid coordinates (> 90 / > 180)
        Map<String, Object> badCoords = locationPayload("Bad Coords Branch", false);
        badCoords.put("latitude", 95.5);
        badCoords.put("longitude", 185.2);
        mockMvc.perform(post("/api/shops/" + shopId + "/locations")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(badCoords)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors.latitude").isNotEmpty())
                .andExpect(jsonPath("$.fieldErrors.longitude").isNotEmpty());

        // Unpaired latitude without longitude + invalid operating hours
        Map<String, Object> badHoursAndPair = locationPayload("Half Coords Branch", false);
        badHoursAndPair.remove("longitude");
        badHoursAndPair.put("operatingHours", "open whenever");
        mockMvc.perform(post("/api/shops/" + shopId + "/locations")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(badHoursAndPair)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors.longitude").isNotEmpty())
                .andExpect(jsonPath("$.fieldErrors.operatingHours").isNotEmpty());

        // Nonexistent shop & location references -> 404
        UUID unknownId = UUID.randomUUID();
        mockMvc.perform(get("/api/shops/" + unknownId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner.token())))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("SHOP_NOT_FOUND"));

        mockMvc.perform(post("/api/shops/" + unknownId + "/locations")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(locationPayload("Ghost Branch", false))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("SHOP_NOT_FOUND"));

        mockMvc.perform(get("/api/shops/" + shopId + "/locations/" + unknownId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner.token())))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("SHOP_LOCATION_NOT_FOUND"));
    }

    private UUID createShopAndTrack(String token, Map<String, Object> payload) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/shops")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(payload)))
                .andExpect(status().isCreated())
                .andReturn();
        UUID id = UUID.fromString(
                objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText());
        createdShopIds.add(id);
        return id;
    }

    private Map<String, Object> shopPayload(String name) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("name", name);
        payload.put("description", "Professional cameras, lighting, and camping gear.");
        payload.put("contactPhone", "+94 11 234 5678");
        payload.put("contactEmail", "hello@gearhub.lk");
        payload.put("rentalTerms", "Valid NIC and refundable deposit required.");
        return payload;
    }

    private Map<String, Object> locationPayload(String locationName, boolean primaryLocation) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("locationName", locationName);
        payload.put("addressLine", "105 Galle Road");
        payload.put("city", "Colombo");
        payload.put("district", "Colombo");
        payload.put("latitude", 6.927079);
        payload.put("longitude", 79.861244);
        payload.put("contactPhone", "+94 11 299 8877");
        payload.put("operatingHours", "Mon-Sat 08:30-18:00");
        payload.put("primaryLocation", primaryLocation);
        return payload;
    }

    private TestAccount createApprovedShopOwner(String fullName) throws Exception {
        TestAccount account = registerAndLogin(fullName, "SHOP_OWNER");
        createShopOwnerProfile(account.token());
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(
                     "UPDATE provider_profiles SET verification_status = 'APPROVED' "
                             + "WHERE user_id = ? AND provider_type = 'SHOP_OWNER'")) {
            ps.setObject(1, account.userId());
            assertThat(ps.executeUpdate()).isEqualTo(1);
        }
        return account;
    }

    private void createShopOwnerProfile(String token) throws Exception {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("providerType", "SHOP_OWNER");
        payload.put("displayName", "Shop Business");
        payload.put("contactPersonName", "Owner Person");
        payload.put("contactEmail", "owner@shop.lk");
        payload.put("contactPhone", "+94 77 123 4567");
        payload.put("addressLine", "10 Main Street");
        payload.put("city", "Colombo");
        payload.put("district", "Colombo");

        mockMvc.perform(post("/api/providers/profile")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(payload)))
                .andExpect(status().isCreated());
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
        return new TestAccount(userId, email, login(email, password));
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
