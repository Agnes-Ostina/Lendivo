package lk.lendivo.marketplace;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.startsWith;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.sql.DataSource;
import lk.lendivo.catalogue.domain.ItemCategory;
import lk.lendivo.catalogue.repository.ItemCategoryRepository;
import lk.lendivo.catalogue.repository.RentalItemRepository;
import lk.lendivo.identity.repository.UserRepository;
import lk.lendivo.shop.repository.ShopLocationRepository;
import lk.lendivo.shop.repository.ShopRepository;
import lk.lendivo.storage.ObjectStorageService;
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
class MarketplaceDiscoveryIntegrationTests {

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
    private ShopRepository shopRepository;

    @Autowired
    private ShopLocationRepository shopLocationRepository;

    @Autowired
    private ItemCategoryRepository itemCategoryRepository;

    @Autowired
    private RentalItemRepository rentalItemRepository;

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
    void publicCategoriesEndpointIsAccessibleWithoutAuthentication() throws Exception {
        mockMvc.perform(get("/api/marketplace/categories"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(greaterThanOrEqualTo(8))))
                .andExpect(jsonPath("$[0].id").isNumber())
                .andExpect(jsonPath("$[0].name").isNotEmpty());
    }

    @Test
    void searchFilterSortAndPaginationWorkAcrossShopsAndIndividualLenders() throws Exception {
        String tag = "mkt" + UUID.randomUUID().toString().replace("-", "").substring(0, 6);
        List<ItemCategory> categories = itemCategoryRepository.findAllByActiveTrueOrderByNameAsc();
        Long categoryA = categories.get(0).getId();
        Long categoryB = categories.get(1).getId();

        // Approved Shop Owner in Colombo
        TestAccount shopOwner = createApprovedShopOwner("Colombo Rentals");
        UUID shopId = createShopAndTrack(shopOwner.token(), "Colombo Pro Gear");
        UUID colomboBranch = createShopLocation(shopOwner.token(), shopId, "Colombo 03 Hub", "Colombo", "Colombo");

        // Approved Individual Lender in Kandy
        TestAccount kandyLender = createApprovedIndividualLender("Kandy Lender", "Kandy", "Kandy");
        // Approved Individual Lender in Colombo
        TestAccount colomboLender = createApprovedIndividualLender("Colombo Lender", "Colombo", "Colombo");

        // Item 1: Shop item in Colombo, Category A, 9500
        UUID item1 = createAndPublishShopItem(
                shopOwner.token(), shopId, colomboBranch, categoryA,
                "Sony Alpha " + tag + " Camera",
                "Cinema mirrorless camera kit with stabilizer gimbal " + tag,
                new BigDecimal("9500.00"), new BigDecimal("25000.00"), 3
        );
        // Item 2: Individual Lender item in Kandy, Category A, 3200
        UUID item2 = createAndPublishLenderItem(
                kandyLender.token(), categoryA,
                "Canon EOS " + tag + " Kit",
                "Travel photography kit with tripod and memory cards " + tag,
                new BigDecimal("3200.00"), new BigDecimal("8000.00"), 1
        );
        // Item 3: Individual Lender item in Colombo, Category B, 5400
        UUID item3 = createAndPublishLenderItem(
                colomboLender.token(), categoryB,
                "Bosch Rotary " + tag + " Drill",
                "Heavy-duty cordless drill with masonry bits and gimbal case " + tag,
                new BigDecimal("5400.00"), new BigDecimal("10000.00"), 2
        );

        // 1. Search by item name (case-insensitive partial match) without auth
        mockMvc.perform(get("/api/marketplace/items").param("q", "sony alpha " + tag))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.items[0].id").value(item1.toString()))
                .andExpect(jsonPath("$.items[0].provider.providerType").value("SHOP"))
                .andExpect(jsonPath("$.items[0].provider.displayName").value("Colombo Pro Gear"));

        // 2. Search by description keyword ("gimbal") returns BOTH Shop and Individual Lender items, no duplicates
        mockMvc.perform(get("/api/marketplace/items").param("q", "gimbal"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].id", containsInAnyOrder(item1.toString(), item3.toString())));

        // 3. Search shared tag returns both SHOP and INDIVIDUAL_LENDER listings together
        mockMvc.perform(get("/api/marketplace/items").param("q", tag))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.items", hasSize(3)))
                .andExpect(jsonPath("$.items[*].provider.providerType",
                        containsInAnyOrder("SHOP", "INDIVIDUAL_LENDER", "INDIVIDUAL_LENDER")));

        // 4. Category filter
        mockMvc.perform(get("/api/marketplace/items")
                        .param("q", tag)
                        .param("categoryId", categoryA.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.items[*].id", containsInAnyOrder(item1.toString(), item2.toString())));

        // 5. Provider type filter (SHOP vs INDIVIDUAL_LENDER)
        mockMvc.perform(get("/api/marketplace/items")
                        .param("q", tag)
                        .param("providerType", "SHOP"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].id").value(item1.toString()));

        mockMvc.perform(get("/api/marketplace/items")
                        .param("q", tag)
                        .param("providerType", "INDIVIDUAL_LENDER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.items[*].id", containsInAnyOrder(item2.toString(), item3.toString())));

        // 6. Location filter across both shop branches and individual lenders ("colombo" -> item1 & item3; "kandy" -> item2)
        mockMvc.perform(get("/api/marketplace/items")
                        .param("q", tag)
                        .param("location", "colombo"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.items[*].id", containsInAnyOrder(item1.toString(), item3.toString())));

        mockMvc.perform(get("/api/marketplace/items")
                        .param("q", tag)
                        .param("location", "KANDY"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].id").value(item2.toString()));

        // 7. Min & Max price range filtering
        mockMvc.perform(get("/api/marketplace/items")
                        .param("q", tag)
                        .param("minPrice", "4000")
                        .param("maxPrice", "6000"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].id").value(item3.toString()));

        // 8. Combined filters
        mockMvc.perform(get("/api/marketplace/items")
                        .param("q", tag)
                        .param("categoryId", categoryA.toString())
                        .param("providerType", "SHOP")
                        .param("location", "Colombo")
                        .param("minPrice", "5000")
                        .param("maxPrice", "10000"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].id").value(item1.toString()));

        // 9. Price sorting: Low to High (3200 -> 5400 -> 9500) and High to Low (9500 -> 5400 -> 3200)
        mockMvc.perform(get("/api/marketplace/items")
                        .param("q", tag)
                        .param("sort", "PRICE_ASC"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].id").value(item2.toString()))
                .andExpect(jsonPath("$.items[1].id").value(item3.toString()))
                .andExpect(jsonPath("$.items[2].id").value(item1.toString()));

        mockMvc.perform(get("/api/marketplace/items")
                        .param("q", tag)
                        .param("sort", "PRICE_DESC"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].id").value(item1.toString()))
                .andExpect(jsonPath("$.items[1].id").value(item3.toString()))
                .andExpect(jsonPath("$.items[2].id").value(item2.toString()));

        // 10. Pagination & total counts (size=2 -> page 0 has 2 items, hasNext=true; page 1 has 1 item, hasPrevious=true)
        mockMvc.perform(get("/api/marketplace/items")
                        .param("q", tag)
                        .param("sort", "PRICE_ASC")
                        .param("page", "0")
                        .param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.hasNext").value(true))
                .andExpect(jsonPath("$.hasPrevious").value(false))
                .andExpect(jsonPath("$.items", hasSize(2)))
                .andExpect(jsonPath("$.items[0].id").value(item2.toString()));

        mockMvc.perform(get("/api/marketplace/items")
                        .param("q", tag)
                        .param("sort", "PRICE_ASC")
                        .param("page", "1")
                        .param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.hasNext").value(false))
                .andExpect(jsonPath("$.hasPrevious").value(true))
                .andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.items[0].id").value(item1.toString()));
    }

    @Test
    void enforcesVisibilityRulesAndExcludesDraftUnpublishedInactiveAndUnapprovedListings() throws Exception {
        String tag = "vis" + UUID.randomUUID().toString().replace("-", "").substring(0, 6);
        Long categoryId = itemCategoryRepository.findAllByActiveTrueOrderByNameAsc().get(0).getId();

        // 1. Eligible published shop item
        TestAccount activeOwner = createApprovedShopOwner("Visible Owner");
        UUID activeShop = createShopAndTrack(activeOwner.token(), "Visible Shop");
        UUID visibleItem = createAndPublishShopItem(
                activeOwner.token(), activeShop, null, categoryId,
                "Visible " + tag + " Speaker", "Eligible public listing " + tag,
                new BigDecimal("4000.00"), new BigDecimal("5000.00"), 2
        );

        // 2. DRAFT item (not published)
        UUID draftItem = createShopDraftItem(
                activeOwner.token(), activeShop, null, categoryId,
                "Draft " + tag + " Speaker", "Still a draft " + tag,
                new BigDecimal("4000.00"), new BigDecimal("5000.00"), 1
        );

        // 3. UNPUBLISHED item
        UUID unpublishedItem = createAndPublishShopItem(
                activeOwner.token(), activeShop, null, categoryId,
                "Unpublished " + tag + " Speaker", "Was unpublished " + tag,
                new BigDecimal("4000.00"), new BigDecimal("5000.00"), 1
        );
        mockMvc.perform(patch("/api/catalogue/items/" + unpublishedItem + "/unpublish")
                        .header(HttpHeaders.AUTHORIZATION, bearer(activeOwner.token())))
                .andExpect(status().isOk());

        // 4. Item belonging to a DEACTIVATED shop
        UUID deactivatedShop = createShopAndTrack(activeOwner.token(), "Closing Shop " + tag);
        UUID deactivatedShopItem = createAndPublishShopItem(
                activeOwner.token(), deactivatedShop, null, categoryId,
                "ClosedShop " + tag + " Speaker", "Shop will be deactivated " + tag,
                new BigDecimal("4000.00"), new BigDecimal("5000.00"), 1
        );
        mockMvc.perform(patch("/api/shops/" + deactivatedShop + "/deactivate")
                        .header(HttpHeaders.AUTHORIZATION, bearer(activeOwner.token())))
                .andExpect(status().isOk());

        // 5. Item belonging to a SUSPENDED/INACTIVE user account
        TestAccount suspendedLender = createApprovedIndividualLender("Suspended Lender", "Galle", "Galle");
        UUID suspendedLenderItem = createAndPublishLenderItem(
                suspendedLender.token(), categoryId,
                "Suspended " + tag + " Speaker", "Account will be suspended " + tag,
                new BigDecimal("3500.00"), new BigDecimal("4000.00"), 1
        );
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(
                     "UPDATE users SET account_status = 'SUSPENDED' WHERE id = ?")) {
            ps.setObject(1, suspendedLender.userId());
            ps.executeUpdate();
        }

        // 6. Item belonging to an UNAPPROVED (PENDING) provider (even if DB status were PUBLISHED)
        TestAccount unapprovedLender = createApprovedIndividualLender("Revoked Lender", "Matara", "Matara");
        UUID unapprovedLenderItem = createAndPublishLenderItem(
                unapprovedLender.token(), categoryId,
                "Unapproved " + tag + " Speaker", "Provider approval revoked " + tag,
                new BigDecimal("3500.00"), new BigDecimal("4000.00"), 1
        );
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(
                     "UPDATE provider_profiles SET verification_status = 'PENDING' WHERE user_id = ?")) {
            ps.setObject(1, unapprovedLender.userId());
            ps.executeUpdate();
        }

        // Public search must return ONLY the single eligible listing
        mockMvc.perform(get("/api/marketplace/items").param("q", tag))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.items[0].id").value(visibleItem.toString()));

        // Direct item detail calls to every ineligible listing MUST return 404 MARKETPLACE_ITEM_NOT_FOUND
        for (UUID hiddenId : List.of(
                draftItem,
                unpublishedItem,
                deactivatedShopItem,
                suspendedLenderItem,
                unapprovedLenderItem,
                UUID.randomUUID()
        )) {
            mockMvc.perform(get("/api/marketplace/items/" + hiddenId))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("MARKETPLACE_ITEM_NOT_FOUND"));
        }
    }

    @Test
    void publicItemDetailReturnsImagesConditionAndSafeProviderDataWithoutPrivateFields() throws Exception {
        Long categoryId = itemCategoryRepository.findAllByActiveTrueOrderByNameAsc().get(0).getId();
        TestAccount shopOwner = createApprovedShopOwner("Detail Owner");
        UUID shopId = createShopAndTrack(shopOwner.token(), "Island Audio & Lights");
        UUID branchId = createShopLocation(shopOwner.token(), shopId, "Dehiwala Branch", "Dehiwala", "Colombo");

        Map<String, Object> createPayload = new LinkedHashMap<>();
        createPayload.put("ownerType", "SHOP");
        createPayload.put("shopId", shopId.toString());
        createPayload.put("shopLocationId", branchId.toString());
        createPayload.put("categoryId", categoryId);
        createPayload.put("name", "JBL EON715 PA System");
        createPayload.put("description", "15-inch powered PA speaker pair with stands and XLR cables.");
        createPayload.put("rentalRate", 11000.00);
        createPayload.put("rentalRateUnit", "DAILY");
        createPayload.put("refundableDeposit", 30000.00);
        createPayload.put("totalQuantity", 4);
        createPayload.put("condition", Map.of(
                "preExistingDamage", "Minor scuff on left speaker handle.",
                "wearAndTear", "Normal event wear on stands.",
                "missingAccessories", "None",
                "specialNotes", "Store upright during transport."
        ));

        MvcResult createRes = mockMvc.perform(post("/api/catalogue/items")
                        .header(HttpHeaders.AUTHORIZATION, bearer(shopOwner.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createPayload)))
                .andExpect(status().isCreated())
                .andReturn();
        UUID itemId = UUID.fromString(
                objectMapper.readTree(createRes.getResponse().getContentAsString()).get("id").asText());
        createdItemIds.add(itemId);

        // Upload 2 images
        MockMultipartFile img1 = new MockMultipartFile("files", "pa-front.png", "image/png", VALID_PNG_BYTES);
        MockMultipartFile img2 = new MockMultipartFile("files", "pa-side.jpg", "image/jpeg", VALID_JPEG_BYTES);
        mockMvc.perform(multipart("/api/catalogue/items/" + itemId + "/images")
                        .file(img1)
                        .file(img2)
                        .header(HttpHeaders.AUTHORIZATION, bearer(shopOwner.token())))
                .andExpect(status().isCreated());

        // Publish item
        mockMvc.perform(patch("/api/catalogue/items/" + itemId + "/publish")
                        .header(HttpHeaders.AUTHORIZATION, bearer(shopOwner.token())))
                .andExpect(status().isOk());

        // Public detail endpoint returns full safe data without auth
        MvcResult detailRes = mockMvc.perform(get("/api/marketplace/items/" + itemId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(itemId.toString()))
                .andExpect(jsonPath("$.name").value("JBL EON715 PA System"))
                .andExpect(jsonPath("$.rentalRate").value(11000.0))
                .andExpect(jsonPath("$.rentalRateUnit").value("DAILY"))
                .andExpect(jsonPath("$.refundableDeposit").value(30000.0))
                .andExpect(jsonPath("$.listedQuantity").value(4))
                .andExpect(jsonPath("$.availabilityNote").isNotEmpty())
                .andExpect(jsonPath("$.itemLocation").value("Dehiwala Branch (Dehiwala, Colombo)"))
                .andExpect(jsonPath("$.images", hasSize(2)))
                .andExpect(jsonPath("$.images[0].accessUrl",
                        startsWith("https://silo.local.test/presigned/rental-items/" + itemId + "/")))
                .andExpect(jsonPath("$.condition.hasConditionNotes").value(true))
                .andExpect(jsonPath("$.condition.preExistingDamage").value("Minor scuff on left speaker handle."))
                .andExpect(jsonPath("$.condition.specialNotes").value("Store upright during transport."))
                .andExpect(jsonPath("$.provider.providerType").value("SHOP"))
                .andExpect(jsonPath("$.provider.displayName").value("Island Audio & Lights"))
                .andExpect(jsonPath("$.provider.branchName").value("Dehiwala Branch"))
                .andExpect(jsonPath("$.provider.operatingHours").value("Mon-Sat 08:30-18:00"))
                .andExpect(jsonPath("$.provider.rentalTerms").value("Valid NIC and refundable deposit required."))
                .andExpect(jsonPath("$.provider.verified").value(true))
                .andReturn();

        // Ensure private/internal fields are never leaked in public JSON
        String rawBody = detailRes.getResponse().getContentAsString();
        assertThat(rawBody).doesNotContain("nicNumber");
        assertThat(rawBody).doesNotContain("passwordHash");
        assertThat(rawBody).doesNotContain("objectKey");
        assertThat(rawBody).doesNotContain(shopOwner.email());
    }

    @Test
    void rejectsInvalidSearchAndFilterParametersWithClearValidationErrors() throws Exception {
        // minPrice > maxPrice
        mockMvc.perform(get("/api/marketplace/items")
                        .param("minPrice", "5000")
                        .param("maxPrice", "1000"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors.maxPrice").isNotEmpty());

        // Negative minPrice, invalid providerType, invalid sort, negative page, oversized page size, invalid categoryId
        mockMvc.perform(get("/api/marketplace/items")
                        .param("categoryId", "0")
                        .param("providerType", "INVALID_TYPE")
                        .param("minPrice", "-10")
                        .param("sort", "DISTANCE_FAKE")
                        .param("page", "-1")
                        .param("size", "100"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors.categoryId").isNotEmpty())
                .andExpect(jsonPath("$.fieldErrors.providerType").isNotEmpty())
                .andExpect(jsonPath("$.fieldErrors.minPrice").isNotEmpty())
                .andExpect(jsonPath("$.fieldErrors.sort").isNotEmpty())
                .andExpect(jsonPath("$.fieldErrors.page").isNotEmpty())
                .andExpect(jsonPath("$.fieldErrors.size").isNotEmpty());
    }

    private UUID createShopDraftItem(
            String token,
            UUID shopId,
            UUID locationId,
            Long categoryId,
            String name,
            String description,
            BigDecimal rate,
            BigDecimal deposit,
            int quantity
    ) throws Exception {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("ownerType", "SHOP");
        payload.put("shopId", shopId.toString());
        if (locationId != null) {
            payload.put("shopLocationId", locationId.toString());
        }
        payload.put("categoryId", categoryId);
        payload.put("name", name);
        payload.put("description", description);
        payload.put("rentalRate", rate);
        payload.put("rentalRateUnit", "DAILY");
        payload.put("refundableDeposit", deposit);
        payload.put("totalQuantity", quantity);

        MvcResult res = mockMvc.perform(post("/api/catalogue/items")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(payload)))
                .andExpect(status().isCreated())
                .andReturn();
        UUID id = UUID.fromString(
                objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asText());
        createdItemIds.add(id);
        return id;
    }

    private UUID createAndPublishShopItem(
            String token,
            UUID shopId,
            UUID locationId,
            Long categoryId,
            String name,
            String description,
            BigDecimal rate,
            BigDecimal deposit,
            int quantity
    ) throws Exception {
        UUID id = createShopDraftItem(token, shopId, locationId, categoryId, name, description, rate, deposit, quantity);
        mockMvc.perform(patch("/api/catalogue/items/" + id + "/publish")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk());
        return id;
    }

    private UUID createAndPublishLenderItem(
            String token,
            Long categoryId,
            String name,
            String description,
            BigDecimal rate,
            BigDecimal deposit,
            int quantity
    ) throws Exception {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("ownerType", "INDIVIDUAL_LENDER");
        payload.put("categoryId", categoryId);
        payload.put("name", name);
        payload.put("description", description);
        payload.put("rentalRate", rate);
        payload.put("rentalRateUnit", "DAILY");
        payload.put("refundableDeposit", deposit);
        payload.put("totalQuantity", quantity);

        MvcResult res = mockMvc.perform(post("/api/catalogue/items")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(payload)))
                .andExpect(status().isCreated())
                .andReturn();
        UUID id = UUID.fromString(
                objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asText());
        createdItemIds.add(id);

        mockMvc.perform(patch("/api/catalogue/items/" + id + "/publish")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk());
        return id;
    }

    private UUID createShopAndTrack(String token, String name) throws Exception {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("name", name);
        payload.put("description", "Trusted local equipment rental shop.");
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

    private UUID createShopLocation(
            String token,
            UUID shopId,
            String locationName,
            String city,
            String district
    ) throws Exception {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("locationName", locationName);
        payload.put("addressLine", "55 Galle Road");
        payload.put("city", city);
        payload.put("district", district);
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
        payload.put("displayName", fullName + " Business");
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
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("providerType", "INDIVIDUAL_LENDER");
        payload.put("displayName", fullName);
        payload.put("contactEmail", "lender@example.lk");
        payload.put("contactPhone", "+94 71 987 6543");
        payload.put("addressLine", "22 Private Lane");
        payload.put("city", city);
        payload.put("district", district);
        payload.put("nicNumber", "199812345678");

        mockMvc.perform(post("/api/providers/profile")
                        .header(HttpHeaders.AUTHORIZATION, bearer(account.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(payload)))
                .andExpect(status().isCreated());

        approveProviderProfile(account.userId(), "INDIVIDUAL_LENDER");
        return account;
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
