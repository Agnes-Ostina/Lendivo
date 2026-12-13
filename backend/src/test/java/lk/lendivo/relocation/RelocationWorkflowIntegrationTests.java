package lk.lendivo.relocation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import javax.sql.DataSource;
import lk.lendivo.catalogue.repository.ItemCategoryRepository;
import lk.lendivo.catalogue.repository.RentalItemRepository;
import lk.lendivo.identity.repository.UserRepository;
import lk.lendivo.relocation.repository.RelocationSubmissionRepository;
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
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
class RelocationWorkflowIntegrationTests {

    private static final byte[] VALID_PNG_BYTES = new byte[]{
            (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
            0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52
    };

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private RelocationSubmissionRepository submissionRepository;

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
    private Flyway flyway;

    @Autowired
    private DataSource dataSource;

    @MockitoBean
    private ObjectStorageService objectStorageService;

    private final List<UUID> createdSubmissionIds = new ArrayList<>();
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
        if (!createdSubmissionIds.isEmpty()) {
            submissionRepository.deleteAllById(createdSubmissionIds);
            createdSubmissionIds.clear();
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
    void flywayV9AppliesCleanlyAndSubmissionValidationOwnershipAndImagesAreEnforced() throws Exception {
        MigrationInfo[] applied = flyway.info().applied();
        assertThat(applied)
                .anySatisfy(info -> {
                    assertThat(info.getVersion().getVersion()).isEqualTo("9");
                    assertThat(info.getScript()).isEqualTo("V9__create_relocation_sell_to_shop.sql");
                    assertThat(info.getState()).isEqualTo(MigrationState.SUCCESS);
                });

        String isolatedSchema = "rel_v9_" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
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
                assertThat(result.migrationsExecuted).isGreaterThanOrEqualTo(9);
            } finally {
                stmt.execute("DROP SCHEMA IF EXISTS " + isolatedSchema + " CASCADE");
            }
        }

        AuthSession shopOwner1 = registerAndLogin("Colombo Shop Owner", "SHOP_OWNER");
        createAndApproveShopOwnerProfile(shopOwner1, "Colombo Home Shop");
        UUID shop1Id = createShop(shopOwner1.token(), "Colombo Relocations Shop");

        AuthSession shopOwner2 = registerAndLogin("Kandy Shop Owner", "SHOP_OWNER");
        createAndApproveShopOwnerProfile(shopOwner2, "Kandy Home Shop");
        createShop(shopOwner2.token(), "Kandy Relocations Shop");

        AuthSession seller1 = registerAndLogin("Kavindi Silva", "RELOCATION_SELLER");
        AuthSession seller2 = registerAndLogin("Ruwan Fernando", "RELOCATION_SELLER");
        AuthSession customer = registerAndLogin("Plain Customer", "CUSTOMER");
        Long categoryId = itemCategoryRepository.findAllByActiveTrueOrderByNameAsc().get(0).getId();

        // Participating shops endpoint returns eligible active approved shops
        mockMvc.perform(get("/api/relocation/participating-shops")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + seller1.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.shopId=='" + shop1Id + "')].shopName").isNotEmpty());

        // Customer (unauthorized role) cannot create a relocation submission (403)
        mockMvc.perform(post("/api/relocation/submissions")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customer.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                buildSubmissionPayload(shop1Id, categoryId, new BigDecimal("25000.00")))))
                .andExpect(status().isForbidden());

        // Missing required fields & invalid negative price rejected (400)
        Map<String, Object> invalidPayload = buildSubmissionPayload(shop1Id, categoryId, new BigDecimal("-50.00"));
        invalidPayload.put("itemTitle", "");
        mockMvc.perform(post("/api/relocation/submissions")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + seller1.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalidPayload)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.itemTitle").exists())
                .andExpect(jsonPath("$.fieldErrors.expectedSellingPrice").exists());

        // Spoofed sellerUserId rejected (403)
        Map<String, Object> spoofed = buildSubmissionPayload(shop1Id, categoryId, new BigDecimal("25000.00"));
        spoofed.put("sellerUserId", seller2.userId().toString());
        mockMvc.perform(post("/api/relocation/submissions")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + seller1.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(spoofed)))
                .andExpect(status().isForbidden());

        // Valid creation by seller1
        UUID subId = createSubmissionAndTrack(seller1.token(), shop1Id, categoryId, new BigDecimal("45000.00"));

        // Upload valid PNG photo to Silo
        MockMultipartFile png = new MockMultipartFile("files", "fridge.png", "image/png", VALID_PNG_BYTES);
        mockMvc.perform(multipart("/api/relocation/submissions/{id}/images", subId)
                        .file(png)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + seller1.token()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].accessUrl").value(org.hamcrest.Matchers.containsString("presigned")));

        // Seller1 lists only their own submissions; seller2 sees none and gets 403 on detail & images
        mockMvc.perform(get("/api/relocation/submissions/my")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + seller1.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].imageCount").value(1));

        mockMvc.perform(get("/api/relocation/submissions/my")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + seller2.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));

        mockMvc.perform(get("/api/relocation/submissions/{id}", subId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + seller2.token()))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/relocation/submissions/{id}/images", subId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + seller2.token()))
                .andExpect(status().isForbidden());

        // Unrelated shopOwner2 cannot view shop1's submission, images, or shop1's queue
        mockMvc.perform(get("/api/relocation/submissions/{id}", subId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + shopOwner2.token()))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/relocation/shop/submissions")
                        .param("shopId", shop1Id.toString())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + shopOwner2.token()))
                .andExpect(status().isForbidden());

        // Assigned shopOwner1 can view submission & private presigned image URLs
        mockMvc.perform(get("/api/relocation/submissions/{id}", subId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + shopOwner1.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUBMITTED"))
                .andExpect(jsonPath("$.images", hasSize(1)));

        // Seller cannot invoke shop decision endpoints (403)
        mockMvc.perform(post("/api/relocation/submissions/{id}/start-review", subId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + seller1.token()))
                .andExpect(status().isForbidden());
    }

    @Test
    void fullReviewInfoRequestOfferNegotiationShopAcceptanceAndDraftInventoryConversionWorkflow()
            throws Exception {
        AuthSession shopOwner = registerAndLogin("Acquisition Shop Owner", "SHOP_OWNER");
        createAndApproveShopOwnerProfile(shopOwner, "Metro Acquisition Shop");
        UUID shopId = createShop(shopOwner.token(), "Metro Relocation Hub");
        AuthSession seller = registerAndLogin("Dinusha Perera", "RELOCATION_SELLER");
        AuthSession otherSeller = registerAndLogin("Other Seller", "RELOCATION_SELLER");
        Long categoryId = itemCategoryRepository.findAllByActiveTrueOrderByNameAsc().get(0).getId();

        UUID subId = createSubmissionAndTrack(seller.token(), shopId, categoryId, new BigDecimal("60000.00"));

        // 1. Shop starts review: SUBMITTED -> UNDER_REVIEW
        mockMvc.perform(post("/api/relocation/submissions/{id}/start-review", subId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + shopOwner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("reason", "Inspecting item photos"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UNDER_REVIEW"))
                .andExpect(jsonPath("$.decisions", hasSize(1)))
                .andExpect(jsonPath("$.decisions[0].decidedByName").value("Acquisition Shop Owner"));

        // 2. Shop requests more info: UNDER_REVIEW -> MORE_INFORMATION_REQUIRED
        mockMvc.perform(post("/api/relocation/submissions/{id}/request-info", subId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + shopOwner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("message", "Please share purchase year"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("MORE_INFORMATION_REQUIRED"))
                .andExpect(jsonPath("$.latestInfoRequest").value("Please share purchase year"));

        // 3. Seller updates permitted details and responds: MORE_INFORMATION_REQUIRED -> INFORMATION_PROVIDED
        Map<String, Object> updateBody = buildSubmissionPayload(shopId, categoryId, new BigDecimal("58000.00"));
        updateBody.remove("assignedShopId");
        mockMvc.perform(put("/api/relocation/submissions/{id}", subId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateBody)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.expectedSellingPrice").value(58000.00));

        mockMvc.perform(post("/api/relocation/submissions/{id}/respond-info", subId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "responseMessage", "Purchased in 2024 with original invoice"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("INFORMATION_PROVIDED"))
                .andExpect(jsonPath("$.latestSellerResponse").value("Purchased in 2024 with original invoice"));

        // 4. Invalid offer amount rejected (400)
        mockMvc.perform(post("/api/relocation/submissions/{id}/offers", subId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + shopOwner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("offerAmount", new BigDecimal("0.00")))))
                .andExpect(status().isBadRequest());

        // 5. Shop makes Offer #1 -> OFFER_MADE; seller declines -> OFFER_DECLINED
        MvcResult offer1Res = mockMvc.perform(post("/api/relocation/submissions/{id}/offers", subId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + shopOwner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "offerAmount", new BigDecimal("42000.00"),
                                "offerNotes", "Initial valuation",
                                "expiresAt", Instant.now().plus(3, ChronoUnit.DAYS).toString()
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("OFFER_MADE"))
                .andExpect(jsonPath("$.offers", hasSize(1)))
                .andReturn();
        String offer1Id = objectMapper.readTree(offer1Res.getResponse().getContentAsString())
                .get("offers").get(0).get("id").asText();

        // Unauthorized seller cannot respond to offer (403)
        mockMvc.perform(post("/api/relocation/submissions/{id}/offers/{offerId}/accept", subId, offer1Id)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + otherSeller.token()))
                .andExpect(status().isForbidden());

        // Shop cannot respond on behalf of seller (403)
        mockMvc.perform(post("/api/relocation/submissions/{id}/offers/{offerId}/accept", subId, offer1Id)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + shopOwner.token()))
                .andExpect(status().isForbidden());

        // Seller declines offer #1
        mockMvc.perform(post("/api/relocation/submissions/{id}/offers/{offerId}/decline", subId, offer1Id)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("responseNote", "Too low"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("OFFER_DECLINED"))
                .andExpect(jsonPath("$.offers[0].status").value("DECLINED"));

        // 6. Shop makes improved Offer #2 -> OFFER_MADE; concurrent accept -> exactly 1 succeeds (200), 1 fails (409)
        MvcResult offer2Res = mockMvc.perform(post("/api/relocation/submissions/{id}/offers", subId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + shopOwner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "offerAmount", new BigDecimal("52000.00"),
                                "offerNotes", "Revised final offer",
                                "expiresAt", Instant.now().plus(2, ChronoUnit.DAYS).toString()
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.offers", hasSize(2)))
                .andReturn();
        String offer2Id = objectMapper.readTree(offer2Res.getResponse().getContentAsString())
                .get("offers").get(0).get("id").asText();

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch go = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Callable<Integer> acceptCall = () -> {
                ready.countDown();
                go.await();
                return mockMvc.perform(post("/api/relocation/submissions/{id}/offers/{offerId}/accept", subId, offer2Id)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + seller.token())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(Map.of("responseNote", "Deal!"))))
                        .andReturn()
                        .getResponse()
                        .getStatus();
            };
            Future<Integer> f1 = pool.submit(acceptCall);
            Future<Integer> f2 = pool.submit(acceptCall);
            ready.await();
            go.countDown();
            assertThat(List.of(f1.get(), f2.get())).containsExactlyInAnyOrder(200, 409);
        } finally {
            pool.shutdownNow();
        }

        // Seller accepting offer must NOT create inventory or allow direct conversion before SHOP_ACCEPTED!
        mockMvc.perform(post("/api/relocation/submissions/{id}/convert-to-inventory", subId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + shopOwner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "rentalRate", new BigDecimal("2500.00"),
                                "rentalRateUnit", "DAILY",
                                "refundableDeposit", new BigDecimal("5000.00"),
                                "totalQuantity", 1
                        ))))
                .andExpect(status().isConflict());

        // Seller cannot withdraw after OFFER_ACCEPTED (409)
        mockMvc.perform(post("/api/relocation/submissions/{id}/withdraw", subId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + seller.token()))
                .andExpect(status().isConflict());

        // 7. Explicit shop acceptance: OFFER_ACCEPTED -> SHOP_ACCEPTED
        mockMvc.perform(post("/api/relocation/submissions/{id}/shop-accept", subId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + shopOwner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("reason", "Collection arranged and confirmed"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SHOP_ACCEPTED"))
                .andExpect(jsonPath("$.convertibleToInventory").value(true));

        // 8. Missing required catalogue fields rejected (400)
        mockMvc.perform(post("/api/relocation/submissions/{id}/convert-to-inventory", subId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + shopOwner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("totalQuantity", 1))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.rentalRate").exists());

        // Unauthorized seller cannot initiate inventory conversion (403)
        mockMvc.perform(post("/api/relocation/submissions/{id}/convert-to-inventory", subId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "rentalRate", new BigDecimal("2500.00"),
                                "rentalRateUnit", "DAILY",
                                "refundableDeposit", new BigDecimal("5000.00"),
                                "totalQuantity", 1
                        ))))
                .andExpect(status().isForbidden());

        // 9. Authorized conversion creates DRAFT shop RentalItem (NOT published!) & marks COMPLETED
        MvcResult convRes = mockMvc.perform(post("/api/relocation/submissions/{id}/convert-to-inventory", subId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + shopOwner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "rentalRate", new BigDecimal("2500.00"),
                                "rentalRateUnit", "DAILY",
                                "refundableDeposit", new BigDecimal("5000.00"),
                                "totalQuantity", 1,
                                "conversionNote", "Added to Colombo warehouse draft inventory"
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.submission.status").value("COMPLETED"))
                .andExpect(jsonPath("$.submission.convertedRentalItemId").isNotEmpty())
                .andExpect(jsonPath("$.submission.convertedByName").value("Acquisition Shop Owner"))
                .andExpect(jsonPath("$.createdRentalItem.listingStatus").value("DRAFT"))
                .andExpect(jsonPath("$.createdRentalItem.shopId").value(shopId.toString()))
                .andReturn();

        JsonNode convJson = objectMapper.readTree(convRes.getResponse().getContentAsString());
        UUID createdItemId = UUID.fromString(convJson.get("createdRentalItem").get("id").asText());
        createdItemIds.add(createdItemId);

        // Duplicate conversion is strictly blocked (409)
        mockMvc.perform(post("/api/relocation/submissions/{id}/convert-to-inventory", subId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + shopOwner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "rentalRate", new BigDecimal("2500.00"),
                                "rentalRateUnit", "DAILY",
                                "refundableDeposit", new BigDecimal("5000.00"),
                                "totalQuantity", 1
                        ))))
                .andExpect(status().isConflict());
    }

    @Test
    void rejectedWithdrawnAndExpiredOfferRestrictionsAreEnforced() throws Exception {
        AuthSession shopOwner = registerAndLogin("Policy Shop Owner", "SHOP_OWNER");
        createAndApproveShopOwnerProfile(shopOwner, "Policy Shop");
        UUID shopId = createShop(shopOwner.token(), "Policy Relocation Shop");
        AuthSession seller = registerAndLogin("Saman Kumara", "RELOCATION_SELLER");
        Long categoryId = itemCategoryRepository.findAllByActiveTrueOrderByNameAsc().get(0).getId();

        // Case A: Rejected submission cannot be converted to inventory or modified
        UUID rejectedSubId = createSubmissionAndTrack(seller.token(), shopId, categoryId, new BigDecimal("15000.00"));
        mockMvc.perform(post("/api/relocation/submissions/{id}/reject", rejectedSubId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + shopOwner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("reason", "Outside our current stock category"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"));

        mockMvc.perform(post("/api/relocation/submissions/{id}/convert-to-inventory", rejectedSubId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + shopOwner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "rentalRate", new BigDecimal("1000.00"),
                                "rentalRateUnit", "DAILY",
                                "refundableDeposit", new BigDecimal("2000.00"),
                                "totalQuantity", 1
                        ))))
                .andExpect(status().isConflict());

        // Case B: Expired offer cannot be accepted by seller
        UUID expSubId = createSubmissionAndTrack(seller.token(), shopId, categoryId, new BigDecimal("30000.00"));
        mockMvc.perform(post("/api/relocation/submissions/{id}/start-review", expSubId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + shopOwner.token()))
                .andExpect(status().isOk());
        MvcResult offerRes = mockMvc.perform(post("/api/relocation/submissions/{id}/offers", expSubId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + shopOwner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "offerAmount", new BigDecimal("22000.00"),
                                "expiresAt", Instant.now().plus(1, ChronoUnit.HOURS).toString()
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        UUID expOfferId = UUID.fromString(
                objectMapper.readTree(offerRes.getResponse().getContentAsString())
                        .get("offers").get(0).get("id").asText());

        // Force offer expiry into the past via SQL to simulate expiration deterministically
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(
                     "UPDATE relocation_offers SET expires_at = CURRENT_TIMESTAMP - INTERVAL '5 minutes' WHERE id = ?")) {
            ps.setObject(1, expOfferId);
            ps.executeUpdate();
        }

        mockMvc.perform(post("/api/relocation/submissions/{id}/offers/{offerId}/accept", expSubId, expOfferId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + seller.token()))
                .andExpect(status().isConflict());

        // Case C: Seller withdraws submission cleanly while allowed -> terminal WITHDRAWN
        UUID withdrawSubId = createSubmissionAndTrack(seller.token(), shopId, categoryId, new BigDecimal("18000.00"));
        mockMvc.perform(post("/api/relocation/submissions/{id}/withdraw", withdrawSubId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("reason", "Gave item to relative"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("WITHDRAWN"));

        mockMvc.perform(post("/api/relocation/submissions/{id}/start-review", withdrawSubId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + shopOwner.token()))
                .andExpect(status().isConflict());
    }

    private UUID createSubmissionAndTrack(
            String sellerToken,
            UUID shopId,
            Long categoryId,
            BigDecimal expectedPrice
    ) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/relocation/submissions")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + sellerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                buildSubmissionPayload(shopId, categoryId, expectedPrice))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("SUBMITTED"))
                .andReturn();
        UUID id = UUID.fromString(
                objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asText());
        createdSubmissionIds.add(id);
        return id;
    }

    private Map<String, Object> buildSubmissionPayload(
            UUID shopId,
            Long categoryId,
            BigDecimal expectedPrice
    ) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("assignedShopId", shopId.toString());
        map.put("categoryId", categoryId);
        map.put("itemTitle", "LG Inverter Double-Door Refrigerator");
        map.put("itemDescription", "Well-maintained 310L inverter refrigerator, relocating overseas.");
        map.put("brandOrModel", "LG GN-B312SLCB");
        map.put("itemCondition", "LIKE_NEW");
        map.put("existingDefects", "Minor hairline scratch on right panel");
        map.put("conditionNotes", "Cools quickly, includes all glass shelves");
        map.put("expectedSellingPrice", expectedPrice);
        map.put("contactName", "Kavindi Silva");
        map.put("contactPhone", "+94771234567");
        map.put("preferredContactMethod", "WHATSAPP");
        map.put("collectionAddress", "14 Barnes Place, Colombo 07");
        map.put("collectionCity", "Colombo");
        map.put("collectionInstructions", "Available weekdays after 5 PM");
        map.put("additionalNotes", "Relocation date is end of month");
        return map;
    }

    private AuthSession registerAndLogin(String fullName, String role) throws Exception {
        String email = "rel_" + UUID.randomUUID().toString().substring(0, 8) + "@lendivo.test";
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

    private void createAndApproveShopOwnerProfile(AuthSession session, String displayName) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("providerType", "SHOP_OWNER");
        body.put("displayName", displayName);
        body.put("contactPersonName", "Shop Manager");
        body.put("contactEmail", session.email());
        body.put("contactPhone", "+94771234567");
        body.put("addressLine", "22 Galle Road");
        body.put("city", "Colombo");
        body.put("district", "Colombo");

        MvcResult res = mockMvc.perform(post("/api/providers/profile")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isCreated())
                .andReturn();
        UUID profileId = UUID.fromString(
                objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asText());

        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(
                     "UPDATE provider_profiles SET verification_status = 'APPROVED' WHERE id = ?")) {
            ps.setObject(1, profileId);
            ps.executeUpdate();
        }
    }

    private UUID createShop(String token, String name) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/shops")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", name,
                                "description", "Participating relocation acquisition shop",
                                "contactPhone", "+94112345678",
                                "contactEmail", "shop@lendivo.test",
                                "rentalTerms", "Standard rental terms"
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        UUID shopId = UUID.fromString(
                objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asText());
        createdShopIds.add(shopId);
        return shopId;
    }

    private record AuthSession(UUID userId, String email, String token) {
    }
}
