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
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import lk.lendivo.payment.domain.CallbackProcessingStatus;
import lk.lendivo.payment.domain.PaymentStatus;
import lk.lendivo.payment.repository.PaymentGatewayCallbackRepository;
import lk.lendivo.payment.repository.PaymentTransactionRepository;
import lk.lendivo.provider.domain.ProviderProfile;
import lk.lendivo.provider.repository.ProviderProfileRepository;
import lk.lendivo.reservation.repository.ReservationRepository;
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
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/**
 * Authoritative Phase 2 Security, IDOR, Image Storage Security, Single-Unit Concurrency,
 * and Concurrent PayHere Callback Idempotency verification suite (Issue #17).
 */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "lendivo.notifications.mail.enabled=false",
        "lendivo.notifications.scheduler.enabled=false",
        "lendivo.payment.payhere.sandbox=true",
        "lendivo.payment.payhere.merchant-id=1228888",
        "lendivo.payment.payhere.merchant-secret=phase2-sec-payhere-sandbox-secret"
})
class Phase2SecurityAndConcurrencyIntegrationTests {

    private static final String MERCHANT_ID = "1228888";
    private static final String MERCHANT_SECRET = "phase2-sec-payhere-sandbox-secret";
    private static final byte[] VALID_PNG_BYTES = new byte[]{
            (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00, 0x00, 0x00, 0x0D
    };

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ProviderProfileRepository providerProfileRepository;

    @Autowired
    private ReservationRepository reservationRepository;

    @Autowired
    private PaymentTransactionRepository paymentTransactionRepository;

    @Autowired
    private PaymentGatewayCallbackRepository callbackRepository;

    @MockitoBean
    private ObjectStorageService objectStorageService;

    @MockitoBean
    private JavaMailSender javaMailSender;

    @BeforeEach
    void setUp() {
        doNothing().when(javaMailSender).send(any(SimpleMailMessage.class));
        doNothing().when(objectStorageService).putObject(any(), any(), any());
        when(objectStorageService.generatePresignedGetUrl(any()))
                .thenReturn("https://silo.local/lendivo-uploads/private-signed-url");
    }

    @Test
    void crossUserIdorAndRoleBoundariesAreEnforcedAcrossAllModules() throws Exception {
        // Invalid / tampered tokens rejected with 401
        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer invalid.jwt.token"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/dashboard/summary"))
                .andExpect(status().isUnauthorized());

        // Create Shop Owner A & Shop Owner B
        String shopAEmail = uniqueEmail("idor-shop-a");
        registerUser("Shop Owner A", shopAEmail, "StrongPass123!", "SHOP_OWNER");
        String shopAToken = login(shopAEmail, "StrongPass123!");
        UUID shopAProfileId = createAndApproveProvider(shopAToken, "SHOP_OWNER", "Shop A Hub");
        UUID shopAId = createShop(shopAToken, "Shop A");
        UUID locAId = createShopLocation(shopAToken, shopAId);
        long categoryId = getFirstCategoryId(shopAToken);
        UUID itemAId = createAndPublishItem(shopAToken, shopAId, locAId, categoryId, 2);

        String shopBEmail = uniqueEmail("idor-shop-b");
        registerUser("Shop Owner B", shopBEmail, "StrongPass123!", "SHOP_OWNER");
        String shopBToken = login(shopBEmail, "StrongPass123!");
        createAndApproveProvider(shopBToken, "SHOP_OWNER", "Shop B Hub");

        // Create Customer A & Customer B
        String custAEmail = uniqueEmail("idor-cust-a");
        registerUser("Customer A", custAEmail, "StrongPass123!", "CUSTOMER");
        String custAToken = login(custAEmail, "StrongPass123!");

        String custBEmail = uniqueEmail("idor-cust-b");
        registerUser("Customer B", custBEmail, "StrongPass123!", "CUSTOMER");
        String custBToken = login(custBEmail, "StrongPass123!");

        // Create Relocation Seller A & Seller B
        String sellerAEmail = uniqueEmail("idor-seller-a");
        registerUser("Seller A", sellerAEmail, "StrongPass123!", "RELOCATION_SELLER");
        String sellerAToken = login(sellerAEmail, "StrongPass123!");
        createProviderProfile(sellerAToken, "RELOCATION_SELLER", "Seller A Profile");

        String sellerBEmail = uniqueEmail("idor-seller-b");
        registerUser("Seller B", sellerBEmail, "StrongPass123!", "RELOCATION_SELLER");
        String sellerBToken = login(sellerBEmail, "StrongPass123!");
        createProviderProfile(sellerBToken, "RELOCATION_SELLER", "Seller B Profile");

        // Customer A creates reservation, payment, and Shop A creates pickup inspection + evidence
        UUID resAId = createReservation(custAToken, itemAId, LocalDate.now().plusDays(3), LocalDate.now().plusDays(4));
        MvcResult initPayA = mockMvc.perform(post("/api/payments/initiate")
                        .header("Authorization", "Bearer " + custAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "reservationId", resAId,
                                "paymentPurpose", "REMAINING_PICKUP",
                                "paymentMethod", "PAYHERE_ONLINE"
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        UUID txAId = UUID.fromString(
                objectMapper.readTree(initPayA.getResponse().getContentAsString()).get("transaction").get("id").asText());

        MvcResult inspARes = mockMvc.perform(post("/api/reservations/{id}/inspections/pickup", resAId)
                        .header("Authorization", "Bearer " + shopAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "rentalItemId", itemAId,
                                "observedCondition", "Clean",
                                "conditionNotes", "Verified"
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        UUID inspAId = UUID.fromString(objectMapper.readTree(inspARes.getResponse().getContentAsString()).get("id").asText());

        // Seller A creates relocation submission assigned to Shop A
        UUID subAId = createRelocationSubmission(sellerAToken, shopAId, categoryId);

        // Fetch Customer A's notification ID
        MvcResult custANotifs = mockMvc.perform(get("/api/notifications")
                        .header("Authorization", "Bearer " + custAToken))
                .andExpect(status().isOk())
                .andReturn();
        UUID custANotifId = UUID.fromString(
                objectMapper.readTree(custANotifs.getResponse().getContentAsString()).get("items").get(0).get("id").asText());

        // ---- IDOR MATRIX: Customer B attacking Customer A's private records ----
        mockMvc.perform(get("/api/reservations/{id}", resAId)
                        .header("Authorization", "Bearer " + custBToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/reservations/{id}/cancel", resAId)
                        .header("Authorization", "Bearer " + custBToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("reason", "IDOR cancel"))))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/payments/{id}", txAId)
                        .header("Authorization", "Bearer " + custBToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/reservations/{id}/payments", resAId)
                        .header("Authorization", "Bearer " + custBToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/payments/initiate")
                        .header("Authorization", "Bearer " + custBToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "reservationId", resAId,
                                "paymentPurpose", "REMAINING_PICKUP",
                                "paymentMethod", "PAYHERE_ONLINE"
                        ))))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/reservations/{id}/charge-breakdown", resAId)
                        .header("Authorization", "Bearer " + custBToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/reservations/{resId}/inspections/{inspId}/evidence", resAId, inspAId)
                        .header("Authorization", "Bearer " + custBToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/notifications/{id}/read", custANotifId)
                        .header("Authorization", "Bearer " + custBToken))
                .andExpect(status().isForbidden());

        // ---- IDOR MATRIX: Shop Owner B attacking Shop Owner A's shops, items, reservations, relocations ----
        mockMvc.perform(put("/api/shops/{id}", shopAId)
                        .header("Authorization", "Bearer " + shopBToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "Hijacked Shop",
                                "contactPhone", "+94112223344"
                        ))))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/catalogue/items/{id}/unpublish", itemAId)
                        .header("Authorization", "Bearer " + shopBToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/relocation/submissions/{id}", subAId)
                        .header("Authorization", "Bearer " + shopBToken))
                .andExpect(status().isForbidden());

        // ---- IDOR MATRIX: Relocation Seller B attacking Seller A's submission ----
        mockMvc.perform(get("/api/relocation/submissions/{id}", subAId)
                        .header("Authorization", "Bearer " + sellerBToken))
                .andExpect(status().isForbidden());

        // ---- RBAC MATRIX: All non-admin roles rejected from /api/admin/** ----
        for (String nonAdminToken : List.of(custAToken, shopAToken, sellerAToken)) {
            mockMvc.perform(get("/api/admin/dashboard/summary")
                            .header("Authorization", "Bearer " + nonAdminToken))
                    .andExpect(status().isForbidden());
        }
        assertThat(shopAProfileId).isNotNull();
    }

    @Test
    void imageUploadValidationAndPrivateEvidenceAccessControlsEnforced() throws Exception {
        String shopEmail = uniqueEmail("img-shop");
        registerUser("Img Shop", shopEmail, "StrongPass123!", "SHOP_OWNER");
        String shopToken = login(shopEmail, "StrongPass123!");
        createAndApproveProvider(shopToken, "SHOP_OWNER", "Image Sec Shop");
        UUID shopId = createShop(shopToken, "Img Shop");
        UUID locId = createShopLocation(shopToken, shopId);
        long categoryId = getFirstCategoryId(shopToken);
        UUID itemId = createAndPublishItem(shopToken, shopId, locId, categoryId, 2);

        String custEmail = uniqueEmail("img-cust");
        registerUser("Img Customer", custEmail, "StrongPass123!", "CUSTOMER");
        String custToken = login(custEmail, "StrongPass123!");

        // 1. Disallowed MIME type rejected (400)
        MockMultipartFile txtFile = new MockMultipartFile(
                "files", "script.txt", "text/plain", "not an image".getBytes(StandardCharsets.UTF_8));
        mockMvc.perform(multipart("/api/catalogue/items/{id}/images", itemId)
                        .file(txtFile)
                        .header("Authorization", "Bearer " + shopToken))
                .andExpect(status().isBadRequest());

        // 2. Spoofed image/png MIME with non-PNG magic bytes rejected (400)
        MockMultipartFile spoofedPng = new MockMultipartFile(
                "files", "fake.png", "image/png", "<html>not png bytes</html>".getBytes(StandardCharsets.UTF_8));
        mockMvc.perform(multipart("/api/catalogue/items/{id}/images", itemId)
                        .file(spoofedPng)
                        .header("Authorization", "Bearer " + shopToken))
                .andExpect(status().isBadRequest());

        // 3. Empty file rejected (400)
        MockMultipartFile emptyFile = new MockMultipartFile("files", "empty.png", "image/png", new byte[0]);
        mockMvc.perform(multipart("/api/catalogue/items/{id}/images", itemId)
                        .file(emptyFile)
                        .header("Authorization", "Bearer " + shopToken))
                .andExpect(status().isBadRequest());

        // 4. Customer unauthorized to upload catalogue images (403)
        MockMultipartFile validPng = new MockMultipartFile("files", "real.png", "image/png", VALID_PNG_BYTES);
        mockMvc.perform(multipart("/api/catalogue/items/{id}/images", itemId)
                        .file(validPng)
                        .header("Authorization", "Bearer " + custToken))
                .andExpect(status().isForbidden());

        // 5. Private inspection evidence access: 401 unauthenticated, 403 unrelated user, 200 participant
        UUID resId = createReservation(custToken, itemId, LocalDate.now().plusDays(2), LocalDate.now().plusDays(3));
        MvcResult inspRes = mockMvc.perform(post("/api/reservations/{id}/inspections/pickup", resId)
                        .header("Authorization", "Bearer " + shopToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "rentalItemId", itemId,
                                "observedCondition", "Clean",
                                "conditionNotes", "Private photo check"
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        UUID inspId = UUID.fromString(objectMapper.readTree(inspRes.getResponse().getContentAsString()).get("id").asText());

        mockMvc.perform(multipart("/api/reservations/{resId}/inspections/{inspId}/evidence", resId, inspId)
                        .file(validPng)
                        .header("Authorization", "Bearer " + shopToken))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$[0].accessUrl").value("https://silo.local/lendivo-uploads/private-signed-url"));

        mockMvc.perform(get("/api/reservations/{resId}/inspections/{inspId}/evidence", resId, inspId))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/reservations/{resId}/inspections/{inspId}/evidence", resId, inspId)
                        .header("Authorization", "Bearer " + custToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void twoCustomersConcurrentSingleUnitBookingPreventsDoubleBookingAndAllowsNonOverlappingDates() throws Exception {
        String shopEmail = uniqueEmail("conc-shop");
        registerUser("Conc Shop", shopEmail, "StrongPass123!", "SHOP_OWNER");
        String shopToken = login(shopEmail, "StrongPass123!");
        createAndApproveProvider(shopToken, "SHOP_OWNER", "Concurrency Shop");
        UUID shopId = createShop(shopToken, "Concurrency Rentals");
        UUID locId = createShopLocation(shopToken, shopId);
        long categoryId = getFirstCategoryId(shopToken);
        // Single available unit (totalQuantity = 1)
        UUID singleUnitItemId = createAndPublishItem(shopToken, shopId, locId, categoryId, 1);

        String c1Email = uniqueEmail("conc-c1");
        String c2Email = uniqueEmail("conc-c2");
        registerUser("Concurrent C1", c1Email, "StrongPass123!", "CUSTOMER");
        registerUser("Concurrent C2", c2Email, "StrongPass123!", "CUSTOMER");
        String c1Token = login(c1Email, "StrongPass123!");
        String c2Token = login(c2Email, "StrongPass123!");

        LocalDate start = LocalDate.now().plusDays(10);
        LocalDate end = LocalDate.now().plusDays(12);

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch go = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        List<Future<Integer>> futures = new ArrayList<>();

        for (String token : List.of(c1Token, c2Token)) {
            futures.add(pool.submit(() -> {
                ready.countDown();
                go.await(5, TimeUnit.SECONDS);
                return mockMvc.perform(post("/api/reservations")
                                .header("Authorization", "Bearer " + token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(Map.of(
                                        "items", List.of(Map.of("rentalItemId", singleUnitItemId, "quantity", 1)),
                                        "startDate", start.toString(),
                                        "endDate", end.toString()
                                ))))
                        .andReturn()
                        .getResponse()
                        .getStatus();
            }));
        }

        assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
        go.countDown();

        List<Integer> statuses = new ArrayList<>();
        for (Future<Integer> f : futures) {
            statuses.add(f.get(15, TimeUnit.SECONDS));
        }
        pool.shutdownNow();

        // Exactly ONE booking succeeds (201) and ONE fails with conflict (409)
        assertThat(statuses).containsExactlyInAnyOrder(201, 409);

        // Non-overlapping date range for the exact same single-unit item MUST succeed (201)
        mockMvc.perform(post("/api/reservations")
                        .header("Authorization", "Bearer " + c2Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "items", List.of(Map.of("rentalItemId", singleUnitItemId, "quantity", 1)),
                                "startDate", start.plusDays(5).toString(),
                                "endDate", end.plusDays(5).toString()
                        ))))
                .andExpect(status().isCreated());
        assertThat(reservationRepository.count()).isGreaterThanOrEqualTo(2);
    }

    @Test
    void payHereCallbackIdempotencyConcurrencyAndInvalidInputsPreventDuplicateTransactions() throws Exception {
        String shopEmail = uniqueEmail("pay-idem-shop");
        registerUser("Idem Shop", shopEmail, "StrongPass123!", "SHOP_OWNER");
        String shopToken = login(shopEmail, "StrongPass123!");
        createAndApproveProvider(shopToken, "SHOP_OWNER", "Idem Rentals");
        UUID shopId = createShop(shopToken, "Idem Rentals Shop");
        UUID locId = createShopLocation(shopToken, shopId);
        long categoryId = getFirstCategoryId(shopToken);
        UUID itemId = createAndPublishItem(shopToken, shopId, locId, categoryId, 2);

        String custEmail = uniqueEmail("pay-idem-cust");
        registerUser("Idem Customer", custEmail, "StrongPass123!", "CUSTOMER");
        String custToken = login(custEmail, "StrongPass123!");

        UUID resId = createReservation(custToken, itemId, LocalDate.now().plusDays(4), LocalDate.now().plusDays(5));

        MvcResult initRes = mockMvc.perform(post("/api/payments/initiate")
                        .header("Authorization", "Bearer " + custToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "reservationId", resId,
                                "paymentPurpose", "REMAINING_PICKUP",
                                "paymentMethod", "PAYHERE_ONLINE"
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode txNode = objectMapper.readTree(initRes.getResponse().getContentAsString()).get("transaction");
        UUID txId = UUID.fromString(txNode.get("id").asText());
        String orderRef = txNode.get("internalReference").asText();
        String amount = formatAmount(new BigDecimal(txNode.get("amount").asText()));
        String gwRef = "PH-IDEM-" + UUID.randomUUID().toString().substring(0, 8);

        // 1. Invalid signature -> 400, transaction stays PENDING
        mockMvc.perform(post("/api/payments/payhere/notify")
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("merchant_id", MERCHANT_ID)
                        .param("order_id", orderRef)
                        .param("payment_id", gwRef)
                        .param("payhere_amount", amount)
                        .param("payhere_currency", "LKR")
                        .param("status_code", "2")
                        .param("md5sig", "BADSIGNATURE00000000000000000000"))
                .andExpect(status().isBadRequest());
        assertThat(paymentTransactionRepository.findById(txId).orElseThrow().getStatus())
                .isEqualTo(PaymentStatus.PENDING);

        // 2. Unknown order reference -> 404
        String unknownSig = computePayHereSig(MERCHANT_ID, "LDV-UNKNOWN-999999", amount, "LKR", "2", MERCHANT_SECRET);
        mockMvc.perform(post("/api/payments/payhere/notify")
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("merchant_id", MERCHANT_ID)
                        .param("order_id", "LDV-UNKNOWN-999999")
                        .param("payment_id", "PH-UNK-1")
                        .param("payhere_amount", amount)
                        .param("payhere_currency", "LKR")
                        .param("status_code", "2")
                        .param("md5sig", unknownSig))
                .andExpect(status().isNotFound());

        // 3. Three concurrent identical verified success callbacks -> 1 PROCESSED, 2 DUPLICATE_IGNORED
        String validSig = computePayHereSig(MERCHANT_ID, orderRef, amount, "LKR", "2", MERCHANT_SECRET);
        CountDownLatch ready = new CountDownLatch(3);
        CountDownLatch go = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(3);
        List<Future<String>> results = new ArrayList<>();

        for (int i = 0; i < 3; i++) {
            Callable<String> call = () -> {
                ready.countDown();
                go.await(5, TimeUnit.SECONDS);
                MvcResult r = mockMvc.perform(post("/api/payments/payhere/notify")
                                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                                .param("merchant_id", MERCHANT_ID)
                                .param("order_id", orderRef)
                                .param("payment_id", gwRef)
                                .param("payhere_amount", amount)
                                .param("payhere_currency", "LKR")
                                .param("status_code", "2")
                                .param("md5sig", validSig)
                                .param("status_message", "Success"))
                        .andExpect(status().isOk())
                        .andReturn();
                return objectMapper.readTree(r.getResponse().getContentAsString()).get("processingStatus").asText();
            };
            results.add(pool.submit(call));
        }
        assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
        go.countDown();

        List<String> procStatuses = new ArrayList<>();
        for (Future<String> f : results) {
            procStatuses.add(f.get(15, TimeUnit.SECONDS));
        }
        pool.shutdownNow();

        assertThat(procStatuses).containsExactlyInAnyOrder("PROCESSED", "DUPLICATE_IGNORED", "DUPLICATE_IGNORED");
        assertThat(paymentTransactionRepository.findById(txId).orElseThrow().getStatus())
                .isEqualTo(PaymentStatus.SUCCEEDED);

        // 4. Late failure callback AFTER final SUCCEEDED state -> IGNORED_ALREADY_SUCCEEDED, status stays SUCCEEDED
        String lateFailSig = computePayHereSig(MERCHANT_ID, orderRef, amount, "LKR", "-2", MERCHANT_SECRET);
        mockMvc.perform(post("/api/payments/payhere/notify")
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("merchant_id", MERCHANT_ID)
                        .param("order_id", orderRef)
                        .param("payment_id", gwRef + "-LATE")
                        .param("payhere_amount", amount)
                        .param("payhere_currency", "LKR")
                        .param("status_code", "-2")
                        .param("md5sig", lateFailSig))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.processingStatus").value("IGNORED_ALREADY_SUCCEEDED"))
                .andExpect(jsonPath("$.transactionStatus").value("SUCCEEDED"));

        assertThat(paymentTransactionRepository.findById(txId).orElseThrow().getStatus())
                .isEqualTo(PaymentStatus.SUCCEEDED);
        assertThat(callbackRepository.findAllByTransactionIdOrderByReceivedAtDesc(txId))
                .anyMatch(cb -> cb.getProcessingStatus() == CallbackProcessingStatus.PROCESSED)
                .anyMatch(cb -> cb.getProcessingStatus() == CallbackProcessingStatus.DUPLICATE_IGNORED)
                .anyMatch(cb -> cb.getProcessingStatus() == CallbackProcessingStatus.IGNORED_ALREADY_SUCCEEDED);
    }

    // ==================== HELPERS ====================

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

    private UUID createProviderProfile(String token, String type, String displayName) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/providers/profile")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "providerType", type,
                                "displayName", displayName,
                                "contactPersonName", "Owner",
                                "contactEmail", uniqueEmail("prov"),
                                "contactPhone", "+94771112233",
                                "addressLine", "10 Road",
                                "city", "Colombo",
                                "district", "Colombo"
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asText());
    }

    private UUID createAndApproveProvider(String token, String type, String displayName) throws Exception {
        UUID id = createProviderProfile(token, type, displayName);
        ProviderProfile profile = providerProfileRepository.findById(id).orElseThrow();
        profile.approveVerification(null, "Test approval");
        providerProfileRepository.saveAndFlush(profile);
        return id;
    }

    private UUID createShop(String token, String name) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/shops")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", name + " " + UUID.randomUUID().toString().substring(0, 5),
                                "description", "Test shop",
                                "contactPhone", "+94112223344",
                                "contactEmail", uniqueEmail("shop")
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asText());
    }

    private UUID createShopLocation(String token, UUID shopId) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/shops/{shopId}/locations", shopId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "locationName", "Main Branch",
                                "addressLine", "10 Main St",
                                "city", "Colombo",
                                "district", "Colombo",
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

    private UUID createAndPublishItem(String token, UUID shopId, UUID locId, long catId, int qty) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/catalogue/items")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "ownerType", "SHOP",
                                "shopId", shopId,
                                "shopLocationId", locId,
                                "categoryId", catId,
                                "name", "SecTest Item " + UUID.randomUUID().toString().substring(0, 5),
                                "description", "Test rental item",
                                "rentalRate", 4000,
                                "rentalRateUnit", "DAILY",
                                "refundableDeposit", 8000,
                                "totalQuantity", qty
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        UUID itemId = UUID.fromString(objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asText());
        mockMvc.perform(patch("/api/catalogue/items/{id}/publish", itemId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
        return itemId;
    }

    private UUID createReservation(String token, UUID itemId, LocalDate start, LocalDate end) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/reservations")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "items", List.of(Map.of("rentalItemId", itemId, "quantity", 1)),
                                "startDate", start.toString(),
                                "endDate", end.toString()
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asText());
    }

    private UUID createRelocationSubmission(String token, UUID shopId, long categoryId) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/relocation/submissions")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.ofEntries(
                                Map.entry("assignedShopId", shopId),
                                Map.entry("categoryId", categoryId),
                                Map.entry("itemTitle", "IDOR Relocation Item"),
                                Map.entry("itemDescription", "Private household submission"),
                                Map.entry("itemCondition", "GOOD"),
                                Map.entry("expectedSellingPrice", 20000),
                                Map.entry("contactName", "Seller A"),
                                Map.entry("contactPhone", "+94775556677"),
                                Map.entry("preferredContactMethod", "PHONE"),
                                Map.entry("collectionAddress", "12 Private Lane"),
                                Map.entry("collectionCity", "Colombo")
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
        return md5Upper(merchantId + orderId + amount + currency + statusCode + md5Upper(secret));
    }

    private static String md5Upper(String input) throws Exception {
        MessageDigest md = MessageDigest.getInstance("MD5");
        return HexFormat.of().withUpperCase().formatHex(md.digest(input.getBytes(StandardCharsets.UTF_8)));
    }

    private static String uniqueEmail(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().substring(0, 8) + "@lendivo.test";
    }
}
