package lk.lendivo.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import lk.lendivo.identity.domain.Role;
import lk.lendivo.identity.domain.RoleCode;
import lk.lendivo.identity.domain.User;
import lk.lendivo.identity.repository.RoleRepository;
import lk.lendivo.identity.repository.UserRepository;
import lk.lendivo.storage.ObjectStorageService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/**
 * End-to-End cross-module Phase 2 journey tests covering:
 * - Workflow A (Customer Rental Journey) & Workflow B (Shop Owner Journey)
 * - Workflow C (Individual Lender Journey)
 * - Workflow D (Relocation Seller & Shop Journey)
 * - Workflow E (Admin Platform Management & Audit Journey)
 */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "lendivo.notifications.mail.enabled=true",
        "lendivo.notifications.mail.from=no-reply@lendivo.test",
        "lendivo.notifications.scheduler.enabled=false",
        "lendivo.payment.payhere.sandbox=true",
        "lendivo.payment.payhere.merchant-id=1227777",
        "lendivo.payment.payhere.merchant-secret=phase2-e2e-payhere-sandbox-secret"
})
class Phase2EndToEndJourneysIntegrationTests {

    private static final String MERCHANT_ID = "1227777";
    private static final String MERCHANT_SECRET = "phase2-e2e-payhere-sandbox-secret";
    private static final byte[] VALID_PNG_BYTES = new byte[]{
            (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00, 0x00, 0x00, 0x0D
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
    private PasswordEncoder passwordEncoder;

    @MockitoBean
    private ObjectStorageService objectStorageService;

    @MockitoBean
    private JavaMailSender javaMailSender;

    @BeforeEach
    void setUp() {
        doNothing().when(javaMailSender).send(any(SimpleMailMessage.class));
        doNothing().when(objectStorageService).putObject(any(), any(), any());
        when(objectStorageService.generatePresignedGetUrl(any()))
                .thenReturn("https://silo.local/lendivo-uploads/signed-e2e-photo");
    }

    @Test
    void workflowAAndB_customerAndShopOwnerEndToEndRentalInspectionSettlementPaymentJourney() throws Exception {
        String adminToken = seedAdminAndLogin();

        // 1. Shop Owner registers, creates profile, and gets approved by Admin
        String shopOwnerEmail = uniqueEmail("e2e-shop-owner");
        registerUser("Tharindu Shop", shopOwnerEmail, "ShopPass123!", "SHOP_OWNER");
        String shopToken = login(shopOwnerEmail, "ShopPass123!");

        UUID shopProfileId = createProviderProfile(shopToken, "SHOP_OWNER", "Lanka Cine Hub", null);
        mockMvc.perform(post("/api/admin/providers/{id}/approve", shopProfileId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("reason", "Verified shop docs"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verificationStatus").value("APPROVED"));

        // 2. Shop Owner configures shop, location, pricing rule (25% advance), payment settings, catalogue item + photo
        UUID shopId = createShop(shopToken, "Lanka Cine Studio");
        UUID locationId = createShopLocation(shopToken, shopId, "Colombo 07 Branch", "Colombo");
        long categoryId = getFirstCategoryId(shopToken);

        mockMvc.perform(post("/api/provider/pricing-rules")
                        .header("Authorization", "Bearer " + shopToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.ofEntries(
                                Map.entry("shopId", shopId),
                                Map.entry("ruleName", "Cinema Daily Rule"),
                                Map.entry("rentalRate", 10000),
                                Map.entry("rentalRateUnit", "DAILY"),
                                Map.entry("minRentalDuration", 1),
                                Map.entry("advancePaymentType", "PERCENTAGE"),
                                Map.entry("advancePaymentValue", 25),
                                Map.entry("refundableDeposit", 20000),
                                Map.entry("lateFeeAmount", 1500),
                                Map.entry("lateFeeUnit", "DAILY"),
                                Map.entry("additionalChargeAmount", 500),
                                Map.entry("additionalChargeDescription", "Sensor cleaning")
                        ))))
                .andExpect(status().isCreated());

        mockMvc.perform(put("/api/provider/payment-settings")
                        .header("Authorization", "Bearer " + shopToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "providerProfileId", shopProfileId,
                                "onlinePaymentEnabled", true,
                                "payAtShopEnabled", true
                        ))))
                .andExpect(status().isOk());

        String uniqueItemName = "RED Komodo E2E " + UUID.randomUUID().toString().substring(0, 6);
        UUID itemId = createShopItem(shopToken, shopId, locationId, categoryId, uniqueItemName, 10000, 20000, 2);

        // Upload photo to catalogue item
        MockMultipartFile itemPhoto = new MockMultipartFile("files", "komodo.png", "image/png", VALID_PNG_BYTES);
        mockMvc.perform(multipart("/api/catalogue/items/{id}/images", itemId)
                        .file(itemPhoto)
                        .header("Authorization", "Bearer " + shopToken))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.length()").value(1));

        // Unpublished item must NOT appear in public marketplace
        mockMvc.perform(get("/api/marketplace/items/{id}", itemId))
                .andExpect(status().isNotFound());

        // Publish listing -> now visible in public marketplace discovery
        mockMvc.perform(patch("/api/catalogue/items/{id}/publish", itemId)
                        .header("Authorization", "Bearer " + shopToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.listingStatus").value("PUBLISHED"));

        // 3. Customer registers, discovers item via search/filter, checks availability, creates reservation
        String custEmail = uniqueEmail("e2e-cust");
        registerUser("Malith Customer", custEmail, "CustPass123!", "CUSTOMER");
        String custToken = login(custEmail, "CustPass123!");

        mockMvc.perform(get("/api/marketplace/items")
                        .param("q", uniqueItemName)
                        .param("categoryId", String.valueOf(categoryId))
                        .param("providerType", "SHOP")
                        .param("location", "Colombo")
                        .param("minPrice", "5000")
                        .param("maxPrice", "15000"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].id").value(itemId.toString()));

        mockMvc.perform(get("/api/marketplace/items/{id}", itemId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value(uniqueItemName));

        LocalDate start = LocalDate.now().plusDays(2);
        LocalDate end = LocalDate.now().plusDays(4); // 3 days

        mockMvc.perform(get("/api/rental-items/{id}/availability", itemId)
                        .param("startDate", start.toString())
                        .param("endDate", end.toString())
                        .param("quantity", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.available").value(true))
                .andExpect(jsonPath("$.availableQuantity").value(2));

        UUID reservationId = createReservation(custToken, itemId, start, end, 1);

        // Verify persisted charge breakdown snapshot
        mockMvc.perform(get("/api/reservations/{id}/charge-breakdown", reservationId)
                        .header("Authorization", "Bearer " + custToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.advanceAmountDue").isNumber())
                .andExpect(jsonPath("$.refundableDeposit").value(20000.0));

        // 4. Advance Payment via PayHere Sandbox verified callback -> advances reservation to ADVANCE_PAID
        MvcResult initAdv = mockMvc.perform(post("/api/payments/initiate")
                        .header("Authorization", "Bearer " + custToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "reservationId", reservationId,
                                "paymentPurpose", "ADVANCE_PAYMENT",
                                "paymentMethod", "PAYHERE_ONLINE"
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.payHereCheckout.merchantId").value(MERCHANT_ID))
                .andReturn();
        JsonNode advTx = objectMapper.readTree(initAdv.getResponse().getContentAsString()).get("transaction");
        String advRef = advTx.get("internalReference").asText();
        String advAmt = formatAmount(new BigDecimal(advTx.get("amount").asText()));
        sendVerifiedPayHereCallback(advRef, "PH-E2E-ADV-" + UUID.randomUUID().toString().substring(0, 6), advAmt, "2");

        mockMvc.perform(get("/api/reservations/{id}", reservationId)
                        .header("Authorization", "Bearer " + custToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ADVANCE_PAID"));

        // 5. Pickup Inspection + Evidence + Both Acknowledgements
        UUID pickupInspId = completeInspectionWithEvidenceAndAcks(
                shopToken, custToken, reservationId, itemId, "pickup", "Factory clean pickup");

        // 6. Remaining Pickup Payment via Pay-at-Shop -> advances reservation to RENTED
        MvcResult initRem = mockMvc.perform(post("/api/payments/initiate")
                        .header("Authorization", "Bearer " + custToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "reservationId", reservationId,
                                "paymentPurpose", "REMAINING_PICKUP",
                                "paymentMethod", "PAY_AT_SHOP"
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode remTx = objectMapper.readTree(initRem.getResponse().getContentAsString()).get("transaction");
        mockMvc.perform(post("/api/payments/pay-at-shop/confirm")
                        .header("Authorization", "Bearer " + shopToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "transactionId", remTx.get("id").asText(),
                                "confirmedAmount", new BigDecimal(remTx.get("amount").asText()),
                                "currency", "LKR",
                                "receiptReference", "RCPT-E2E-" + UUID.randomUUID().toString().substring(0, 8)
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCEEDED"));

        mockMvc.perform(get("/api/reservations/{id}", reservationId)
                        .header("Authorization", "Bearer " + shopToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RENTED"));

        // 7. Return Inspection + Settlement Calculation & Finalization
        mockMvc.perform(patch("/api/reservations/{id}/status", reservationId)
                        .header("Authorization", "Bearer " + shopToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("targetStatus", "RETURNED", "note", "Returned on time"))))
                .andExpect(status().isOk());

        UUID returnInspId = completeInspectionWithEvidenceAndAcks(
                shopToken, custToken, reservationId, itemId, "return", "Minor lens cap scuff");
        assertThat(pickupInspId).isNotEqualTo(returnInspId);

        mockMvc.perform(post("/api/reservations/{id}/settlement/damage-deductions", reservationId)
                        .header("Authorization", "Bearer " + shopToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "rentalItemId", itemId,
                                "inspectionId", returnInspId,
                                "amount", 1000,
                                "reason", "Replacement lens cap"
                        ))))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/reservations/{id}/settlement/calculate", reservationId)
                        .header("Authorization", "Bearer " + shopToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("finalizeSettlement", true))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FINALIZED"))
                .andExpect(jsonPath("$.damageDeductionsTotal").value(1000.0))
                .andExpect(jsonPath("$.finalRefundableAmount").value(19000.0));

        // 8. Verify Notifications created for BOTH customer and shop owner
        mockMvc.perform(get("/api/notifications")
                        .header("Authorization", "Bearer " + custToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(org.hamcrest.Matchers.greaterThanOrEqualTo(5)));

        mockMvc.perform(get("/api/notifications")
                        .header("Authorization", "Bearer " + shopToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(org.hamcrest.Matchers.greaterThanOrEqualTo(5)));
    }

    @Test
    void workflowC_individualLenderApprovalListingReservationPaymentAndSettlementJourney() throws Exception {
        String adminToken = seedAdminAndLogin();

        String lenderEmail = uniqueEmail("e2e-lender");
        registerUser("Ishara Lender", lenderEmail, "LendPass123!", "INDIVIDUAL_LENDER");
        String lenderToken = login(lenderEmail, "LendPass123!");

        UUID lenderProfileId = createProviderProfile(lenderToken, "INDIVIDUAL_LENDER", "Ishara Studio Gear", "199412345678");
        long categoryId = getFirstCategoryId(lenderToken);

        String itemName = "DJI Mavic E2E " + UUID.randomUUID().toString().substring(0, 6);
        MvcResult createItemRes = mockMvc.perform(post("/api/catalogue/items")
                        .header("Authorization", "Bearer " + lenderToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "ownerType", "INDIVIDUAL_LENDER",
                                "categoryId", categoryId,
                                "name", itemName,
                                "description", "4K folding drone with 3 batteries",
                                "rentalRate", 6000,
                                "rentalRateUnit", "DAILY",
                                "refundableDeposit", 10000,
                                "totalQuantity", 1
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        UUID itemId = UUID.fromString(objectMapper.readTree(createItemRes.getResponse().getContentAsString()).get("id").asText());

        // Pending lender CANNOT publish yet -> 403 PROVIDER_NOT_APPROVED
        mockMvc.perform(patch("/api/catalogue/items/{id}/publish", itemId)
                        .header("Authorization", "Bearer " + lenderToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("PROVIDER_NOT_APPROVED"));

        // Admin approves Individual Lender -> now publishing succeeds & appears in unified marketplace
        mockMvc.perform(post("/api/admin/providers/{id}/approve", lenderProfileId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("reason", "NIC reviewed"))))
                .andExpect(status().isOk());

        mockMvc.perform(patch("/api/catalogue/items/{id}/publish", itemId)
                        .header("Authorization", "Bearer " + lenderToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.listingStatus").value("PUBLISHED"));

        mockMvc.perform(get("/api/marketplace/items")
                        .param("q", itemName)
                        .param("providerType", "INDIVIDUAL_LENDER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1));

        // Customer reserves, pays remaining pickup via verified PayHere, lender settles
        String custEmail = uniqueEmail("e2e-lender-cust");
        registerUser("Roshini Customer", custEmail, "CustPass123!", "CUSTOMER");
        String custToken = login(custEmail, "CustPass123!");

        UUID reservationId = createReservation(custToken, itemId, LocalDate.now().plusDays(1), LocalDate.now().plusDays(2), 1);

        MvcResult initPay = mockMvc.perform(post("/api/payments/initiate")
                        .header("Authorization", "Bearer " + custToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "reservationId", reservationId,
                                "paymentPurpose", "REMAINING_PICKUP",
                                "paymentMethod", "PAYHERE_ONLINE"
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode tx = objectMapper.readTree(initPay.getResponse().getContentAsString()).get("transaction");
        sendVerifiedPayHereCallback(
                tx.get("internalReference").asText(),
                "PH-E2E-IND-" + UUID.randomUUID().toString().substring(0, 6),
                formatAmount(new BigDecimal(tx.get("amount").asText())),
                "2"
        );

        mockMvc.perform(post("/api/reservations/{id}/settlement/calculate", reservationId)
                        .header("Authorization", "Bearer " + lenderToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("finalizeSettlement", true))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FINALIZED"));

        mockMvc.perform(get("/api/notifications")
                        .header("Authorization", "Bearer " + lenderToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(org.hamcrest.Matchers.greaterThanOrEqualTo(4)));
    }

    @Test
    void workflowD_relocationSellerAndShopExplicitOfferAcceptanceAndDraftConversionJourney() throws Exception {
        String adminToken = seedAdminAndLogin();

        // Setup approved Shop Owner + active Shop + Location
        String shopEmail = uniqueEmail("e2e-rel-shop");
        registerUser("Gayan Shop", shopEmail, "ShopPass123!", "SHOP_OWNER");
        String shopToken = login(shopEmail, "ShopPass123!");
        UUID shopProfileId = createProviderProfile(shopToken, "SHOP_OWNER", "Kandy Buyback Hub", null);
        mockMvc.perform(post("/api/admin/providers/{id}/approve", shopProfileId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("reason", "Approved"))))
                .andExpect(status().isOk());
        UUID shopId = createShop(shopToken, "Kandy Buyback Shop");
        UUID locationId = createShopLocation(shopToken, shopId, "Kandy Central", "Kandy");
        long categoryId = getFirstCategoryId(shopToken);

        // Relocation Seller registers & completes NOT_REQUIRED onboarding
        String sellerEmail = uniqueEmail("e2e-rel-seller");
        registerUser("Nadeeka Seller", sellerEmail, "SellPass123!", "RELOCATION_SELLER");
        String sellerToken = login(sellerEmail, "SellPass123!");
        createProviderProfile(sellerToken, "RELOCATION_SELLER", "Nadeeka Household Move", null);

        // Seller submits household item + uploads photos
        MvcResult createSub = mockMvc.perform(post("/api/relocation/submissions")
                        .header("Authorization", "Bearer " + sellerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.ofEntries(
                                Map.entry("assignedShopId", shopId),
                                Map.entry("categoryId", categoryId),
                                Map.entry("itemTitle", "Teak Study Desk E2E"),
                                Map.entry("itemDescription", "Solid teak desk in excellent condition"),
                                Map.entry("itemCondition", "LIKE_NEW"),
                                Map.entry("expectedSellingPrice", 38000),
                                Map.entry("contactName", "Nadeeka Seller"),
                                Map.entry("contactPhone", "+94772223344"),
                                Map.entry("preferredContactMethod", "PHONE"),
                                Map.entry("collectionAddress", "18 Hill Street"),
                                Map.entry("collectionCity", "Kandy")
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        UUID subId = UUID.fromString(objectMapper.readTree(createSub.getResponse().getContentAsString()).get("id").asText());

        MockMultipartFile subPhoto = new MockMultipartFile("files", "desk.png", "image/png", VALID_PNG_BYTES);
        mockMvc.perform(multipart("/api/relocation/submissions/{id}/images", subId)
                        .file(subPhoto)
                        .header("Authorization", "Bearer " + sellerToken))
                .andExpect(status().isCreated());

        // Shop reviews -> requests info -> seller responds -> shop offers -> seller accepts -> shop explicitly accepts -> explicit convert to DRAFT
        mockMvc.perform(post("/api/relocation/submissions/{id}/start-review", subId)
                        .header("Authorization", "Bearer " + shopToken))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/relocation/submissions/{id}/request-info", subId)
                        .header("Authorization", "Bearer " + shopToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("message", "Confirm drawer count"))))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/relocation/submissions/{id}/respond-info", subId)
                        .header("Authorization", "Bearer " + sellerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("responseMessage", "3 drawers, keys included"))))
                .andExpect(status().isOk());

        MvcResult offerRes = mockMvc.perform(post("/api/relocation/submissions/{id}/offers", subId)
                        .header("Authorization", "Bearer " + shopToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("offerAmount", 35000, "offerNotes", "Pickup included"))))
                .andExpect(status().isCreated())
                .andReturn();
        UUID offerId = UUID.fromString(
                objectMapper.readTree(offerRes.getResponse().getContentAsString()).get("offers").get(0).get("id").asText());

        mockMvc.perform(post("/api/relocation/submissions/{subId}/offers/{offerId}/accept", subId, offerId)
                        .header("Authorization", "Bearer " + sellerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("responseNote", "Agreed"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.convertedRentalItemId").isEmpty()); // Never auto-converted!

        mockMvc.perform(post("/api/relocation/submissions/{id}/shop-accept", subId)
                        .header("Authorization", "Bearer " + shopToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("reason", "Acquired at pickup"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SHOP_ACCEPTED"));

        MvcResult convRes = mockMvc.perform(post("/api/relocation/submissions/{id}/convert-to-inventory", subId)
                        .header("Authorization", "Bearer " + shopToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "shopLocationId", locationId,
                                "rentalRate", 1800,
                                "rentalRateUnit", "DAILY",
                                "refundableDeposit", 4000,
                                "totalQuantity", 1
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.submission.status").value("COMPLETED"))
                .andExpect(jsonPath("$.createdRentalItem.listingStatus").value("DRAFT"))
                .andReturn();

        UUID convertedItemId = UUID.fromString(
                objectMapper.readTree(convRes.getResponse().getContentAsString()).get("createdRentalItem").get("id").asText());

        // Converted item MUST remain DRAFT (hidden from public marketplace until explicitly published)
        mockMvc.perform(get("/api/marketplace/items/{id}", convertedItemId))
                .andExpect(status().isNotFound());
    }

    @Test
    void workflowE_adminDashboardModerationDisablePreservesHistoryAndWritesAuditLogs() throws Exception {
        String adminToken = seedAdminAndLogin();

        // Setup Shop Owner + Customer + Published Item + Reservation
        String shopEmail = uniqueEmail("e2e-adm-shop");
        registerUser("AdminMod Shop", shopEmail, "ShopPass123!", "SHOP_OWNER");
        String shopToken = login(shopEmail, "ShopPass123!");
        UUID shopProfileId = createProviderProfile(shopToken, "SHOP_OWNER", "Moderation Hub", null);

        mockMvc.perform(post("/api/admin/providers/{id}/approve", shopProfileId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("reason", "Approved for test"))))
                .andExpect(status().isOk());

        UUID shopId = createShop(shopToken, "Moderation Shop");
        UUID locationId = createShopLocation(shopToken, shopId, "Galle Branch", "Galle");
        long categoryId = getFirstCategoryId(shopToken);
        UUID itemId = createShopItem(shopToken, shopId, locationId, categoryId, "Moderated Tent E2E", 3000, 5000, 2);

        mockMvc.perform(patch("/api/catalogue/items/{id}/publish", itemId)
                        .header("Authorization", "Bearer " + shopToken))
                .andExpect(status().isOk());

        String custEmail = uniqueEmail("e2e-adm-cust");
        UUID custId = registerUser("Moderation Customer", custEmail, "CustPass123!", "CUSTOMER");
        String custToken = login(custEmail, "CustPass123!");
        UUID reservationId = createReservation(custToken, itemId, LocalDate.now().plusDays(5), LocalDate.now().plusDays(6), 1);

        // 1. Admin dashboard summary & search
        mockMvc.perform(get("/api/admin/dashboard/summary")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalUsers").isNumber())
                .andExpect(jsonPath("$.totalListings").isNumber());

        // 2. Admin deactivates published listing -> immediately hidden from marketplace & provider cannot republish
        mockMvc.perform(post("/api/admin/listings/{id}/deactivate", itemId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("reason", "Safety recall check"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.listingStatus").value("DEACTIVATED"));

        mockMvc.perform(get("/api/marketplace/items/{id}", itemId))
                .andExpect(status().isNotFound());

        mockMvc.perform(patch("/api/catalogue/items/{id}/publish", itemId)
                        .header("Authorization", "Bearer " + shopToken))
                .andExpect(status().isBadRequest());

        // Reactivate listing -> returns to UNPUBLISHED (never auto-published)
        mockMvc.perform(post("/api/admin/listings/{id}/reactivate", itemId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("reason", "Safety verified"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.listingStatus").value("UNPUBLISHED"));

        // 3. Admin disables customer account -> login & existing token blocked, historical reservation intact
        mockMvc.perform(patch("/api/admin/users/{id}/status", custId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "targetStatus", "DISABLED",
                                "reason", "Policy violation"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accountStatus").value("DISABLED"));

        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + custToken))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/admin/reservations/{id}", reservationId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(reservationId.toString()));

        // 4. Verify Audit Logs captured provider approval, listing moderation, and account disable
        mockMvc.perform(get("/api/admin/audit-logs")
                        .header("Authorization", "Bearer " + adminToken)
                        .param("size", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(org.hamcrest.Matchers.greaterThanOrEqualTo(4)));
    }

    // ==================== HELPERS ====================

    private UUID completeInspectionWithEvidenceAndAcks(
            String shopToken,
            String custToken,
            UUID reservationId,
            UUID itemId,
            String stagePath,
            String notes
    ) throws Exception {
        MvcResult createRes = mockMvc.perform(post("/api/reservations/{id}/inspections/" + stagePath, reservationId)
                        .header("Authorization", "Bearer " + shopToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "rentalItemId", itemId,
                                "observedCondition", notes,
                                "conditionNotes", notes
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        UUID inspId = UUID.fromString(objectMapper.readTree(createRes.getResponse().getContentAsString()).get("id").asText());

        MockMultipartFile photo = new MockMultipartFile("files", stagePath + ".png", "image/png", VALID_PNG_BYTES);
        mockMvc.perform(multipart("/api/reservations/{resId}/inspections/{inspId}/evidence", reservationId, inspId)
                        .file(photo)
                        .header("Authorization", "Bearer " + shopToken))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/reservations/{resId}/inspections/{inspId}/complete", reservationId, inspId)
                        .header("Authorization", "Bearer " + shopToken))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/reservations/{resId}/inspections/{inspId}/acknowledge/provider", reservationId, inspId)
                        .header("Authorization", "Bearer " + shopToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("note", "Provider confirmed"))))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/reservations/{resId}/inspections/{inspId}/acknowledge/customer", reservationId, inspId)
                        .header("Authorization", "Bearer " + custToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("note", "Customer confirmed"))))
                .andExpect(status().isOk());

        return inspId;
    }

    private void sendVerifiedPayHereCallback(String orderRef, String paymentId, String amount, String statusCode) throws Exception {
        String sig = computePayHereSig(MERCHANT_ID, orderRef, amount, "LKR", statusCode, MERCHANT_SECRET);
        mockMvc.perform(post("/api/payments/payhere/notify")
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("merchant_id", MERCHANT_ID)
                        .param("order_id", orderRef)
                        .param("payment_id", paymentId)
                        .param("payhere_amount", amount)
                        .param("payhere_currency", "LKR")
                        .param("status_code", statusCode)
                        .param("md5sig", sig)
                        .param("status_message", "Verified"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.processingStatus").value("PROCESSED"));
    }

    private String seedAdminAndLogin() throws Exception {
        String email = uniqueEmail("e2e-admin");
        Role adminRole = roleRepository.findByRoleCode(RoleCode.ADMIN).orElseThrow();
        User admin = new User("E2E Admin", email, passwordEncoder.encode("AdminPass123!"), "+94770000017");
        admin.addRole(adminRole);
        userRepository.saveAndFlush(admin);
        return login(email, "AdminPass123!");
    }

    private UUID registerUser(String name, String email, String password, String role) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "fullName", name,
                                "email", email,
                                "password", password,
                                "phoneNumber", "+94771234567",
                                "role", role
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asText());
    }

    private String login(String email, String password) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("email", email, "password", password))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("accessToken").asText();
    }

    private UUID createProviderProfile(String token, String type, String displayName, String nic) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("providerType", type);
        body.put("displayName", displayName);
        body.put("contactPersonName", "Operations Lead");
        body.put("contactEmail", uniqueEmail("contact"));
        body.put("contactPhone", "+94771112233");
        body.put("addressLine", "55 Galle Road");
        body.put("city", "Colombo");
        body.put("district", "Colombo");
        if (nic != null) {
            body.put("nicNumber", nic);
        }
        MvcResult res = mockMvc.perform(post("/api/providers/profile")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asText());
    }

    private UUID createShop(String token, String name) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/shops")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", name + " " + UUID.randomUUID().toString().substring(0, 5),
                                "description", "E2E verified shop",
                                "contactPhone", "+94112223344",
                                "contactEmail", uniqueEmail("shop")
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asText());
    }

    private UUID createShopLocation(String token, UUID shopId, String locationName, String city) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/shops/{shopId}/locations", shopId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "locationName", locationName,
                                "addressLine", "100 Main Road",
                                "city", city,
                                "district", city,
                                "operatingHours", "09:00-18:00",
                                "primaryLocation", true
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asText());
    }

    private long getFirstCategoryId(String token) throws Exception {
        MvcResult res = mockMvc.perform(get("/api/catalogue/categories")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get(0).get("id").asLong();
    }

    private UUID createShopItem(
            String token, UUID shopId, UUID locationId, long categoryId,
            String name, int rate, int deposit, int qty
    ) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/catalogue/items")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "ownerType", "SHOP",
                                "shopId", shopId,
                                "shopLocationId", locationId,
                                "categoryId", categoryId,
                                "name", name,
                                "description", "E2E test rental equipment",
                                "rentalRate", rate,
                                "rentalRateUnit", "DAILY",
                                "refundableDeposit", deposit,
                                "totalQuantity", qty
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asText());
    }

    private UUID createReservation(String token, UUID itemId, LocalDate start, LocalDate end, int qty) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/reservations")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "items", List.of(Map.of("rentalItemId", itemId, "quantity", qty)),
                                "startDate", start.toString(),
                                "endDate", end.toString()
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asText());
    }

    private static String formatAmount(BigDecimal amount) {
        return String.format(Locale.ROOT, "%.2f", amount);
    }

    private static String computePayHereSig(
            String merchantId, String orderId, String amount, String currency, String statusCode, String secret
    ) throws Exception {
        String secretHash = md5Upper(secret);
        return md5Upper(merchantId + orderId + amount + currency + statusCode + secretHash);
    }

    private static String md5Upper(String input) throws Exception {
        MessageDigest md = MessageDigest.getInstance("MD5");
        return HexFormat.of().withUpperCase().formatHex(md.digest(input.getBytes(StandardCharsets.UTF_8)));
    }

    private static String uniqueEmail(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().substring(0, 8) + "@lendivo.test";
    }
}
