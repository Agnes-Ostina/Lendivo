package lk.lendivo.catalogue;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.startsWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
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
import lk.lendivo.catalogue.repository.ItemCategoryRepository;
import lk.lendivo.catalogue.repository.RentalItemImageRepository;
import lk.lendivo.catalogue.repository.RentalItemRepository;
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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
class RentalItemCatalogueIntegrationTests {

    private static final byte[] VALID_PNG_BYTES = new byte[] {
            (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
            0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52
    };

    private static final byte[] VALID_JPEG_BYTES = new byte[] {
            (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0,
            0x00, 0x10, 0x4A, 0x46, 0x49, 0x46, 0x00, 0x01
    };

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
    private ItemCategoryRepository itemCategoryRepository;

    @Autowired
    private RentalItemRepository rentalItemRepository;

    @Autowired
    private RentalItemImageRepository rentalItemImageRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private Flyway flyway;

    @Autowired
    private DataSource dataSource;

    @MockitoBean
    private ObjectStorageService objectStorageService;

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
    void cleanUp() {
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
    void flywayV4MigrationAppliesCleanlyAlongsideV1ToV3InIsolatedSchema() throws Exception {
        MigrationInfo[] applied = flyway.info().applied();
        assertThat(applied)
                .anySatisfy(info -> {
                    assertThat(info.getVersion().getVersion()).isEqualTo("4");
                    assertThat(info.getScript()).isEqualTo("V4__create_rental_catalogue.sql");
                    assertThat(info.getState()).isEqualTo(MigrationState.SUCCESS);
                });

        String isolatedSchema = "cat_v4_" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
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

            assertThat(result.migrationsExecuted).isGreaterThanOrEqualTo(4);

            try (Connection conn = dataSource.getConnection();
                 PreparedStatement ps = conn.prepareStatement(
                         "SELECT table_name FROM information_schema.tables "
                                 + "WHERE table_schema = ? "
                                 + "AND table_name IN ('item_categories', 'rental_items', 'rental_item_images', 'rental_item_conditions')")) {
                ps.setString(1, isolatedSchema);
                List<String> found = new ArrayList<>();
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        found.add(rs.getString(1));
                    }
                }
                assertThat(found).containsExactlyInAnyOrder(
                        "item_categories",
                        "rental_items",
                        "rental_item_images",
                        "rental_item_conditions"
                );
            }

            try (Connection conn = dataSource.getConnection();
                 PreparedStatement ps = conn.prepareStatement(
                         "SELECT COUNT(*) FROM " + isolatedSchema + ".item_categories WHERE active = TRUE");
                 ResultSet rs = ps.executeQuery()) {
                assertThat(rs.next()).isTrue();
                assertThat(rs.getInt(1)).isGreaterThanOrEqualTo(8);
            }
        } finally {
            try (Connection conn = dataSource.getConnection();
                 Statement stmt = conn.createStatement()) {
                stmt.execute("DROP SCHEMA IF EXISTS " + isolatedSchema + " CASCADE");
            }
        }
    }

    @Test
    void categoriesEndpointRequiresAuthAndReturnsSeededCategories() throws Exception {
        mockMvc.perform(get("/api/catalogue/categories"))
                .andExpect(status().isUnauthorized());

        TestAccount owner = createApprovedShopOwner("Category Reader");
        mockMvc.perform(get("/api/catalogue/categories")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(greaterThanOrEqualTo(8))))
                .andExpect(jsonPath("$[0].id").isNumber())
                .andExpect(jsonPath("$[0].name").isNotEmpty());
    }

    @Test
    void approvedShopOwnerCanCreateUpdateConditionPublishAndUnpublishItem() throws Exception {
        TestAccount owner = createApprovedShopOwner("Shop Catalogue Owner");
        UUID shopId = createShopAndTrack(owner.token(), "Colombo Camera Rentals");
        UUID locationId = createShopLocation(owner.token(), shopId, "Colombo 03 Branch");
        Long categoryId = firstActiveCategoryId();

        Map<String, Object> createPayload = shopItemPayload(shopId, locationId, categoryId, "Sony A7 IV Mirrorless Camera");
        createPayload.put("condition", Map.of(
                "preExistingDamage", "Minor scuff on bottom tripod mount.",
                "wearAndTear", "Light grip wear.",
                "missingAccessories", "No neck strap.",
                "specialNotes", "Includes 2 NP-FZ100 batteries and charger."
        ));

        MvcResult createResult = mockMvc.perform(post("/api/catalogue/items")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createPayload)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.ownerType").value("SHOP"))
                .andExpect(jsonPath("$.shopId").value(shopId.toString()))
                .andExpect(jsonPath("$.shopLocationId").value(locationId.toString()))
                .andExpect(jsonPath("$.listingStatus").value("DRAFT"))
                .andExpect(jsonPath("$.rentalRate").value(8500.0))
                .andExpect(jsonPath("$.rentalRateUnit").value("DAILY"))
                .andExpect(jsonPath("$.refundableDeposit").value(25000.0))
                .andExpect(jsonPath("$.totalQuantity").value(2))
                .andExpect(jsonPath("$.condition.recordType").value("BASELINE"))
                .andExpect(jsonPath("$.condition.preExistingDamage").value("Minor scuff on bottom tripod mount."))
                .andReturn();

        UUID itemId = UUID.fromString(
                objectMapper.readTree(createResult.getResponse().getContentAsString()).get("id").asText());
        createdItemIds.add(itemId);

        // List & get item
        mockMvc.perform(get("/api/catalogue/items")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(itemId.toString()));

        mockMvc.perform(get("/api/catalogue/items/" + itemId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Sony A7 IV Mirrorless Camera"));

        // Update item details
        Map<String, Object> updatePayload = new LinkedHashMap<>();
        updatePayload.put("shopLocationId", locationId.toString());
        updatePayload.put("categoryId", categoryId);
        updatePayload.put("name", "Sony A7 IV Camera Body + 24-70mm");
        updatePayload.put("description", "Full-frame mirrorless camera kit with GM zoom lens.");
        updatePayload.put("rentalRate", 12500.00);
        updatePayload.put("rentalRateUnit", "DAILY");
        updatePayload.put("refundableDeposit", 35000.00);
        updatePayload.put("totalQuantity", 3);

        mockMvc.perform(put("/api/catalogue/items/" + itemId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updatePayload)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Sony A7 IV Camera Body + 24-70mm"))
                .andExpect(jsonPath("$.rentalRate").value(12500.0))
                .andExpect(jsonPath("$.totalQuantity").value(3));

        // Update baseline condition independently
        mockMvc.perform(put("/api/catalogue/items/" + itemId + "/condition")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "preExistingDamage", "Clean sensor, minor tripod plate mark.",
                                "wearAndTear", "Minimal.",
                                "missingAccessories", "None",
                                "specialNotes", "Inspect lens front element before handover."
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recordType").value("BASELINE"))
                .andExpect(jsonPath("$.specialNotes").value("Inspect lens front element before handover."));

        // Publish item
        mockMvc.perform(patch("/api/catalogue/items/" + itemId + "/publish")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.listingStatus").value("PUBLISHED"));

        // Unpublish item
        mockMvc.perform(patch("/api/catalogue/items/" + itemId + "/unpublish")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.listingStatus").value("UNPUBLISHED"));
    }

    @Test
    void individualLenderLifecycleAndUnapprovedPublishRestriction() throws Exception {
        Long categoryId = firstActiveCategoryId();

        // 1. Unapproved (PENDING) Individual Lender can draft but CANNOT publish
        TestAccount pendingLender = registerAndLogin("Pending Lender", "INDIVIDUAL_LENDER");
        createIndividualLenderProfile(pendingLender.token(), "Kandy", "Kandy");

        Map<String, Object> pendingPayload = lenderItemPayload(categoryId, "Camping Tent 4-Person");
        MvcResult pendingRes = mockMvc.perform(post("/api/catalogue/items")
                        .header(HttpHeaders.AUTHORIZATION, bearer(pendingLender.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(pendingPayload)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.ownerType").value("INDIVIDUAL_LENDER"))
                .andExpect(jsonPath("$.locationSummary").value("Kandy, Kandy"))
                .andExpect(jsonPath("$.listingStatus").value("DRAFT"))
                .andReturn();
        UUID pendingItemId = UUID.fromString(
                objectMapper.readTree(pendingRes.getResponse().getContentAsString()).get("id").asText());
        createdItemIds.add(pendingItemId);

        mockMvc.perform(patch("/api/catalogue/items/" + pendingItemId + "/publish")
                        .header(HttpHeaders.AUTHORIZATION, bearer(pendingLender.token())))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("PROVIDER_NOT_APPROVED"));

        // 2. Approved Individual Lender can create, update, publish, unpublish
        TestAccount approvedLender = createApprovedIndividualLender("Approved Lender", "Galle", "Galle");

        // Rejects shopId on individual lender item
        Map<String, Object> badShopRef = lenderItemPayload(categoryId, "Bad Shop Link Item");
        badShopRef.put("shopId", UUID.randomUUID().toString());
        mockMvc.perform(post("/api/catalogue/items")
                        .header(HttpHeaders.AUTHORIZATION, bearer(approvedLender.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(badShopRef)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        // Rejects spoofed providerProfileId belonging to another provider
        ProviderProfile pendingProfile = providerProfileRepository
                .findByUserIdAndProviderType(pendingLender.userId(), ProviderType.INDIVIDUAL_LENDER)
                .orElseThrow();
        Map<String, Object> spoofedLender = lenderItemPayload(categoryId, "Spoofed Lender Item");
        spoofedLender.put("providerProfileId", pendingProfile.getId().toString());
        mockMvc.perform(post("/api/catalogue/items")
                        .header(HttpHeaders.AUTHORIZATION, bearer(approvedLender.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(spoofedLender)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("RENTAL_ITEM_ACCESS_DENIED"));

        MvcResult lenderRes = mockMvc.perform(post("/api/catalogue/items")
                        .header(HttpHeaders.AUTHORIZATION, bearer(approvedLender.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(lenderItemPayload(categoryId, "Bosch Hammer Drill"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.ownerType").value("INDIVIDUAL_LENDER"))
                .andExpect(jsonPath("$.locationSummary").value("Galle, Galle"))
                .andExpect(jsonPath("$.shopId").doesNotExist())
                .andReturn();
        UUID lenderItemId = UUID.fromString(
                objectMapper.readTree(lenderRes.getResponse().getContentAsString()).get("id").asText());
        createdItemIds.add(lenderItemId);

        mockMvc.perform(patch("/api/catalogue/items/" + lenderItemId + "/publish")
                        .header(HttpHeaders.AUTHORIZATION, bearer(approvedLender.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.listingStatus").value("PUBLISHED"));

        mockMvc.perform(patch("/api/catalogue/items/" + lenderItemId + "/unpublish")
                        .header(HttpHeaders.AUTHORIZATION, bearer(approvedLender.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.listingStatus").value("UNPUBLISHED"));
    }

    @Test
    void enforcesOwnershipRoleIsolationInactiveAccountsAndAdminOversight() throws Exception {
        Long categoryId = firstActiveCategoryId();

        // 1. Unauthenticated -> 401
        mockMvc.perform(get("/api/catalogue/items"))
                .andExpect(status().isUnauthorized());

        // 2. CUSTOMER and RELOCATION_SELLER -> 403 ACCESS_DENIED
        TestAccount customer = registerAndLogin("Customer User", "CUSTOMER");
        mockMvc.perform(get("/api/catalogue/items")
                        .header(HttpHeaders.AUTHORIZATION, bearer(customer.token())))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));

        TestAccount relocationSeller = registerAndLogin("Relocation Seller", "RELOCATION_SELLER");
        mockMvc.perform(post("/api/catalogue/items")
                        .header(HttpHeaders.AUTHORIZATION, bearer(relocationSeller.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(lenderItemPayload(categoryId, "Blocked Item"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));

        // 3. Cross-provider isolation
        TestAccount ownerA = createApprovedShopOwner("Owner A");
        TestAccount ownerB = createApprovedShopOwner("Owner B");
        UUID shopAId = createShopAndTrack(ownerA.token(), "Owner A Shop");

        MvcResult itemARes = mockMvc.perform(post("/api/catalogue/items")
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerA.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(shopItemPayload(shopAId, null, categoryId, "Owner A Drone"))))
                .andExpect(status().isCreated())
                .andReturn();
        UUID itemAId = UUID.fromString(
                objectMapper.readTree(itemARes.getResponse().getContentAsString()).get("id").asText());
        createdItemIds.add(itemAId);

        // Owner B cannot create an item in Owner A's shop
        mockMvc.perform(post("/api/catalogue/items")
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerB.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(shopItemPayload(shopAId, null, categoryId, "Rogue Item"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("RENTAL_ITEM_ACCESS_DENIED"));

        // Owner B's list does NOT expose Owner A's item
        mockMvc.perform(get("/api/catalogue/items")
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerB.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));

        // Owner B cannot GET, PUT, update condition, publish, or unpublish Owner A's item
        mockMvc.perform(get("/api/catalogue/items/" + itemAId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerB.token())))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("RENTAL_ITEM_ACCESS_DENIED"));

        mockMvc.perform(put("/api/catalogue/items/" + itemAId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerB.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "categoryId", categoryId,
                                "name", "Hijacked",
                                "description", "Hijacked description",
                                "rentalRate", 100.00,
                                "rentalRateUnit", "DAILY",
                                "refundableDeposit", 0.00,
                                "totalQuantity", 1
                        ))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("RENTAL_ITEM_ACCESS_DENIED"));

        mockMvc.perform(patch("/api/catalogue/items/" + itemAId + "/publish")
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerB.token())))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("RENTAL_ITEM_ACCESS_DENIED"));

        mockMvc.perform(patch("/api/catalogue/items/" + itemAId + "/unpublish")
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerB.token())))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("RENTAL_ITEM_ACCESS_DENIED"));

        // 4. Suspended/inactive account cannot list or create items
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(
                     "UPDATE users SET account_status = 'SUSPENDED' WHERE id = ?")) {
            ps.setObject(1, ownerB.userId());
            ps.executeUpdate();
        }
        mockMvc.perform(get("/api/catalogue/items")
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerB.token())))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("RENTAL_ITEM_ACCESS_DENIED"));

        // 5. ADMIN oversight: can inspect and unpublish, cannot create or publish
        TestAccount admin = createAdminAndLogin();
        mockMvc.perform(post("/api/catalogue/items")
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(shopItemPayload(shopAId, null, categoryId, "Admin Item"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));

        mockMvc.perform(patch("/api/catalogue/items/" + itemAId + "/publish")
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerA.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.listingStatus").value("PUBLISHED"));

        mockMvc.perform(get("/api/catalogue/items/" + itemAId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(itemAId.toString()));

        mockMvc.perform(patch("/api/catalogue/items/" + itemAId + "/unpublish")
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.listingStatus").value("UNPUBLISHED"));
    }

    @Test
    void validatesPricingQuantityCategoryAndNotFoundErrors() throws Exception {
        TestAccount owner = createApprovedShopOwner("Validation Owner");
        UUID shopId = createShopAndTrack(owner.token(), "Validation Shop");
        Long categoryId = firstActiveCategoryId();

        // Invalid pricing, negative deposit, zero quantity, blank name
        mockMvc.perform(post("/api/catalogue/items")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "ownerType", "SHOP",
                                "shopId", shopId.toString(),
                                "categoryId", categoryId,
                                "name", "",
                                "description", "",
                                "rentalRate", 0,
                                "rentalRateUnit", "DAILY",
                                "refundableDeposit", -50,
                                "totalQuantity", 0
                        ))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors.name").isNotEmpty())
                .andExpect(jsonPath("$.fieldErrors.description").isNotEmpty())
                .andExpect(jsonPath("$.fieldErrors.rentalRate").isNotEmpty())
                .andExpect(jsonPath("$.fieldErrors.refundableDeposit").isNotEmpty())
                .andExpect(jsonPath("$.fieldErrors.totalQuantity").isNotEmpty());

        // Invalid category ID -> 400 INVALID_CATEGORY
        mockMvc.perform(post("/api/catalogue/items")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(shopItemPayload(shopId, null, 999999L, "Bad Category Item"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_CATEGORY"));

        // Missing shopId for SHOP ownerType -> 400 VALIDATION_ERROR
        Map<String, Object> missingShop = shopItemPayload(shopId, null, categoryId, "No Shop Selected");
        missingShop.remove("shopId");
        mockMvc.perform(post("/api/catalogue/items")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(missingShop)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors.shopId").isNotEmpty());

        // Nonexistent item -> 404 RENTAL_ITEM_NOT_FOUND
        mockMvc.perform(get("/api/catalogue/items/" + UUID.randomUUID())
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner.token())))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RENTAL_ITEM_NOT_FOUND"));
    }

    @Test
    void imageUploadValidatesFileTypesMagicBytesSizeOwnershipAndIntegratesWithObjectStorage() throws Exception {
        TestAccount ownerA = createApprovedShopOwner("Image Owner A");
        TestAccount ownerB = createApprovedShopOwner("Image Owner B");
        UUID shopAId = createShopAndTrack(ownerA.token(), "Image Studio Shop");
        Long categoryId = firstActiveCategoryId();

        MvcResult itemRes = mockMvc.perform(post("/api/catalogue/items")
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerA.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(shopItemPayload(shopAId, null, categoryId, "Godox Studio Light"))))
                .andExpect(status().isCreated())
                .andReturn();
        UUID itemId = UUID.fromString(
                objectMapper.readTree(itemRes.getResponse().getContentAsString()).get("id").asText());
        createdItemIds.add(itemId);

        // 1. Valid PNG + JPEG upload succeeds, stores safe object keys, returns presigned URLs
        MockMultipartFile pngFile = new MockMultipartFile(
                "files", "../../../../evil-path/front-view.png", "image/png", VALID_PNG_BYTES);
        MockMultipartFile jpgFile = new MockMultipartFile(
                "files", "side-view.jpg", "image/jpeg", VALID_JPEG_BYTES);

        MvcResult uploadRes = mockMvc.perform(multipart("/api/catalogue/items/" + itemId + "/images")
                        .file(pngFile)
                        .file(jpgFile)
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerA.token())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].originalFilename").value("front-view.png"))
                .andExpect(jsonPath("$[0].contentType").value("image/png"))
                .andExpect(jsonPath("$[0].accessUrl", startsWith("https://silo.local.test/presigned/rental-items/" + itemId + "/")))
                .andExpect(jsonPath("$[1].contentType").value("image/jpeg"))
                .andReturn();

        JsonNode uploadedJson = objectMapper.readTree(uploadRes.getResponse().getContentAsString());
        UUID firstImageId = UUID.fromString(uploadedJson.get(0).get("id").asText());

        // Verify metadata persisted in PostgreSQL with safe non-user-controlled object keys
        var storedImages = rentalItemImageRepository.findAllByRentalItemIdOrderBySortOrderAscUploadedAtAsc(itemId);
        assertThat(storedImages).hasSize(2);
        assertThat(storedImages.get(0).getObjectKey()).startsWith("rental-items/" + itemId + "/").endsWith(".png");
        assertThat(storedImages.get(0).getObjectKey()).doesNotContain("evil-path");
        verify(objectStorageService, atLeastOnce()).putObject(anyString(), any(byte[].class), eq("image/png"));
        verify(objectStorageService, atLeastOnce()).putObject(anyString(), any(byte[].class), eq("image/jpeg"));

        // 2. List images returns presigned URLs for owner
        mockMvc.perform(get("/api/catalogue/items/" + itemId + "/images")
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerA.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)));

        // 3. Rejects unsupported MIME type (text/plain)
        reset(objectStorageService);
        MockMultipartFile textFile = new MockMultipartFile(
                "files", "script.txt", "text/plain", "hello world".getBytes());
        mockMvc.perform(multipart("/api/catalogue/items/" + itemId + "/images")
                        .file(textFile)
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerA.token())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        verify(objectStorageService, never()).putObject(anyString(), any(byte[].class), anyString());

        // 4. Rejects spoofed MIME type (image/png header with plain text content)
        MockMultipartFile spoofedPng = new MockMultipartFile(
                "files", "fake.png", "image/png", "not-actually-a-png".getBytes());
        mockMvc.perform(multipart("/api/catalogue/items/" + itemId + "/images")
                        .file(spoofedPng)
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerA.token())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        verify(objectStorageService, never()).putObject(anyString(), any(byte[].class), anyString());

        // 5. Rejects oversized image (> 5 MB)
        byte[] oversized = new byte[5 * 1024 * 1024 + 16];
        System.arraycopy(VALID_PNG_BYTES, 0, oversized, 0, VALID_PNG_BYTES.length);
        MockMultipartFile hugePng = new MockMultipartFile("files", "huge.png", "image/png", oversized);
        mockMvc.perform(multipart("/api/catalogue/items/" + itemId + "/images")
                        .file(hugePng)
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerA.token())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        verify(objectStorageService, never()).putObject(anyString(), any(byte[].class), anyString());

        // 6. Cross-provider image upload, list, and delete rejected -> 403
        MockMultipartFile roguePng = new MockMultipartFile("files", "rogue.png", "image/png", VALID_PNG_BYTES);
        mockMvc.perform(multipart("/api/catalogue/items/" + itemId + "/images")
                        .file(roguePng)
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerB.token())))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("RENTAL_ITEM_ACCESS_DENIED"));

        mockMvc.perform(get("/api/catalogue/items/" + itemId + "/images")
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerB.token())))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("RENTAL_ITEM_ACCESS_DENIED"));

        mockMvc.perform(delete("/api/catalogue/items/" + itemId + "/images/" + firstImageId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerB.token())))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("RENTAL_ITEM_ACCESS_DENIED"));

        // 7. Owner deletes image -> 204 and object removed from Silo storage
        String deletedKey = storedImages.get(0).getObjectKey();
        mockMvc.perform(delete("/api/catalogue/items/" + itemId + "/images/" + firstImageId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerA.token())))
                .andExpect(status().isNoContent());

        verify(objectStorageService).deleteObject(deletedKey);
        assertThat(rentalItemImageRepository.countByRentalItemId(itemId)).isEqualTo(1);
    }

    private Long firstActiveCategoryId() {
        return itemCategoryRepository.findAllByActiveTrueOrderByNameAsc().get(0).getId();
    }

    private Map<String, Object> shopItemPayload(UUID shopId, UUID locationId, Long categoryId, String name) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("ownerType", "SHOP");
        payload.put("shopId", shopId.toString());
        if (locationId != null) {
            payload.put("shopLocationId", locationId.toString());
        }
        payload.put("categoryId", categoryId);
        payload.put("name", name);
        payload.put("description", "Well-maintained professional equipment available for short-term rentals.");
        payload.put("rentalRate", 8500.00);
        payload.put("rentalRateUnit", "DAILY");
        payload.put("refundableDeposit", 25000.00);
        payload.put("totalQuantity", 2);
        return payload;
    }

    private Map<String, Object> lenderItemPayload(Long categoryId, String name) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("ownerType", "INDIVIDUAL_LENDER");
        payload.put("categoryId", categoryId);
        payload.put("name", name);
        payload.put("description", "Personal gear kept in great condition and ready for weekend rental.");
        payload.put("rentalRate", 1800.00);
        payload.put("rentalRateUnit", "DAILY");
        payload.put("refundableDeposit", 5000.00);
        payload.put("totalQuantity", 1);
        return payload;
    }

    private UUID createShopAndTrack(String token, String name) throws Exception {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("name", name);
        payload.put("description", "Rental shop description.");
        payload.put("contactPhone", "+94 11 234 5678");
        payload.put("contactEmail", "shop@lendivo.lk");
        payload.put("rentalTerms", "Valid NIC and refundable deposit required.");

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

    private UUID createShopLocation(String token, UUID shopId, String locationName) throws Exception {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("locationName", locationName);
        payload.put("addressLine", "55 Galle Road");
        payload.put("city", "Colombo");
        payload.put("district", "Colombo");
        payload.put("contactPhone", "+94 11 299 8877");
        payload.put("operatingHours", "Mon-Sat 08:30-18:00");
        payload.put("primaryLocation", true);

        MvcResult result = mockMvc.perform(post("/api/shops/" + shopId + "/locations")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(payload)))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(
                objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText());
    }

    private TestAccount createApprovedShopOwner(String fullName) throws Exception {
        TestAccount account = registerAndLogin(fullName, "SHOP_OWNER");
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("providerType", "SHOP_OWNER");
        payload.put("displayName", fullName + " Shop");
        payload.put("contactPersonName", fullName);
        payload.put("contactEmail", "owner@shop.lk");
        payload.put("contactPhone", "+94 77 123 4567");
        payload.put("addressLine", "10 Main Street");
        payload.put("city", "Colombo");
        payload.put("district", "Colombo");

        mockMvc.perform(post("/api/providers/profile")
                        .header(HttpHeaders.AUTHORIZATION, bearer(account.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(payload)))
                .andExpect(status().isCreated());

        approveProviderProfile(account.userId(), "SHOP_OWNER");
        return account;
    }

    private TestAccount createApprovedIndividualLender(String fullName, String city, String district) throws Exception {
        TestAccount account = registerAndLogin(fullName, "INDIVIDUAL_LENDER");
        createIndividualLenderProfile(account.token(), city, district);
        approveProviderProfile(account.userId(), "INDIVIDUAL_LENDER");
        return account;
    }

    private void createIndividualLenderProfile(String token, String city, String district) throws Exception {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("providerType", "INDIVIDUAL_LENDER");
        payload.put("displayName", "Personal Lender");
        payload.put("contactEmail", "lender@example.lk");
        payload.put("contactPhone", "+94 71 987 6543");
        payload.put("addressLine", "22 Lake Road");
        payload.put("city", city);
        payload.put("district", district);
        payload.put("nicNumber", "199812345678");

        mockMvc.perform(post("/api/providers/profile")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(payload)))
                .andExpect(status().isCreated());
    }

    private void approveProviderProfile(UUID userId, String providerType) throws Exception {
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(
                     "UPDATE provider_profiles SET verification_status = 'APPROVED' "
                             + "WHERE user_id = ? AND provider_type = ?")) {
            ps.setObject(1, userId);
            ps.setString(2, providerType);
            assertThat(ps.executeUpdate()).isEqualTo(1);
        }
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
