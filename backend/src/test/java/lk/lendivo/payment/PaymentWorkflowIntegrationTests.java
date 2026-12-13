package lk.lendivo.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HexFormat;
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
import lk.lendivo.payment.repository.PaymentGatewayCallbackRepository;
import lk.lendivo.payment.repository.PaymentTransactionRepository;
import lk.lendivo.payment.repository.PhysicalPaymentConfirmationRepository;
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
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "lendivo.payment.default-currency=LKR",
        "lendivo.payment.payhere.sandbox=true",
        "lendivo.payment.payhere.merchant-id=1229999",
        "lendivo.payment.payhere.merchant-secret=TestPayHereSandboxSecret_Issue13_Key",
        "lendivo.payment.payhere.checkout-url=https://sandbox.payhere.lk/pay/checkout",
        "lendivo.payment.payhere.notify-url=http://localhost:8080/api/payments/payhere/notify",
        "lendivo.payment.payhere.return-url=http://localhost:5173/payments/return",
        "lendivo.payment.payhere.cancel-url=http://localhost:5173/payments/cancel"
})
class PaymentWorkflowIntegrationTests {

    private static final String TEST_MERCHANT_ID = "1229999";
    private static final String TEST_MERCHANT_SECRET = "TestPayHereSandboxSecret_Issue13_Key";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private PhysicalPaymentConfirmationRepository physicalConfirmationRepository;

    @Autowired
    private PaymentGatewayCallbackRepository callbackRepository;

    @Autowired
    private PaymentTransactionRepository transactionRepository;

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
    private final List<String> createdCallbackOrderRefs = new ArrayList<>();

    @BeforeEach
    void setUpStorageStub() {
        reset(objectStorageService);
        when(objectStorageService.generatePresignedGetUrl(anyString()))
                .thenAnswer(inv -> "https://silo.local.test/presigned/" + inv.getArgument(0, String.class));
    }

    @AfterEach
    void cleanUp() throws Exception {
        for (UUID resId : createdReservationIds) {
            var txs = transactionRepository.findAllByReservationIdOrderByCreatedAtDesc(resId);
            for (var tx : txs) {
                physicalConfirmationRepository.findByTransactionId(tx.getId())
                        .ifPresent(physicalConfirmationRepository::delete);
                callbackRepository.deleteAll(
                        callbackRepository.findAllByTransactionIdOrderByReceivedAtDesc(tx.getId()));
            }
            transactionRepository.deleteAll(txs);
        }
        if (!createdCallbackOrderRefs.isEmpty()) {
            try (Connection conn = dataSource.getConnection();
                 PreparedStatement ps = conn.prepareStatement(
                         "DELETE FROM payment_gateway_callbacks WHERE order_reference = ?")) {
                for (String orderRef : createdCallbackOrderRefs) {
                    ps.setString(1, orderRef);
                    ps.executeUpdate();
                }
            }
            createdCallbackOrderRefs.clear();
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
    void flywayV8MigrationAppliesCleanlyInIsolatedSchemaAndPaymentInitiationValidatesRulesAndOwnership()
            throws Exception {
        MigrationInfo[] applied = flyway.info().applied();
        assertThat(applied)
                .anySatisfy(info -> {
                    assertThat(info.getVersion().getVersion()).isEqualTo("8");
                    assertThat(info.getScript()).isEqualTo("V8__create_payment_workflow_and_transactions.sql");
                    assertThat(info.getState()).isEqualTo(MigrationState.SUCCESS);
                });

        String isolatedSchema = "pay_v8_" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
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
                assertThat(result.migrationsExecuted).isGreaterThanOrEqualTo(8);
            } finally {
                stmt.execute("DROP SCHEMA IF EXISTS " + isolatedSchema + " CASCADE");
            }
        }

        // Provision shop owner (with 30% advance pricing rule) + 2 customers
        TestFixture fx = provisionShopReservationFixture(
                new BigDecimal("30.00"),
                new BigDecimal("2000.00"),
                new BigDecimal("5000.00")
        );
        AuthSession otherCustomer = registerAndLogin("Other Customer", "CUSTOMER");

        // Verify provider default settings: online=true, payAtShop=false
        mockMvc.perform(get("/api/provider/payment-settings")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + fx.owner().token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.onlinePaymentEnabled").value(true))
                .andExpect(jsonPath("$.payAtShopEnabled").value(false));

        // Disabling both payment methods must be rejected
        mockMvc.perform(put("/api/provider/payment-settings")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + fx.owner().token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "onlinePaymentEnabled", false,
                                "payAtShopEnabled", false
                        ))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        // Other customer cannot initiate payment for someone else's reservation
        mockMvc.perform(post("/api/payments/initiate")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + otherCustomer.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "reservationId", fx.reservationId(),
                                "paymentPurpose", "ADVANCE_PAYMENT",
                                "paymentMethod", "PAYHERE_ONLINE"
                        ))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("PAYMENT_ACCESS_DENIED"));

        // Pay-at-shop rejected when provider has disabled it
        mockMvc.perform(post("/api/payments/initiate")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + fx.customer().token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "reservationId", fx.reservationId(),
                                "paymentPurpose", "ADVANCE_PAYMENT",
                                "paymentMethod", "PAY_AT_SHOP"
                        ))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.paymentMethod").exists());

        // Invalid currency rejected
        mockMvc.perform(post("/api/payments/initiate")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + fx.customer().token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "reservationId", fx.reservationId(),
                                "paymentPurpose", "ADVANCE_PAYMENT",
                                "paymentMethod", "PAYHERE_ONLINE",
                                "currency", "USD"
                        ))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.currency").exists());

        // Manipulated expectedAmount rejected (authoritative advance = 30% of 6000 = 1800.00)
        mockMvc.perform(post("/api/payments/initiate")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + fx.customer().token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "reservationId", fx.reservationId(),
                                "paymentPurpose", "ADVANCE_PAYMENT",
                                "paymentMethod", "PAYHERE_ONLINE",
                                "expectedAmount", new BigDecimal("10.00")
                        ))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.expectedAmount").exists());

        // Invalid reservation state for FINAL_SETTLEMENT before return
        mockMvc.perform(post("/api/payments/initiate")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + fx.customer().token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "reservationId", fx.reservationId(),
                                "paymentPurpose", "FINAL_SETTLEMENT",
                                "paymentMethod", "PAYHERE_ONLINE"
                        ))))
                .andExpect(status().isConflict());

        // Valid initiation creates PENDING tx, attempt #1, and signed sandbox checkout payload without secret
        MvcResult firstInit = mockMvc.perform(post("/api/payments/initiate")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + fx.customer().token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "reservationId", fx.reservationId(),
                                "paymentPurpose", "ADVANCE_PAYMENT",
                                "paymentMethod", "PAYHERE_ONLINE"
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.transaction.status").value("PENDING"))
                .andExpect(jsonPath("$.transaction.amount").value(1800.00))
                .andExpect(jsonPath("$.transaction.currency").value("LKR"))
                .andExpect(jsonPath("$.transaction.attempts", hasSize(1)))
                .andExpect(jsonPath("$.payHereCheckout.sandbox").value(true))
                .andExpect(jsonPath("$.payHereCheckout.checkoutUrl").value("https://sandbox.payhere.lk/pay/checkout"))
                .andExpect(jsonPath("$.payHereCheckout.merchantId").value(TEST_MERCHANT_ID))
                .andExpect(jsonPath("$.payHereCheckout.amount").value("1800.00"))
                .andExpect(jsonPath("$.payHereCheckout.hash").isNotEmpty())
                .andReturn();

        assertThat(firstInit.getResponse().getContentAsString()).doesNotContain(TEST_MERCHANT_SECRET);
        String txId = objectMapper.readTree(firstInit.getResponse().getContentAsString())
                .get("transaction").get("id").asText();

        // Re-initiating unpaid pending online payment reuses same tx idempotently and adds attempt #2
        mockMvc.perform(post("/api/payments/initiate")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + fx.customer().token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "reservationId", fx.reservationId(),
                                "paymentPurpose", "ADVANCE_PAYMENT",
                                "paymentMethod", "PAYHERE_ONLINE"
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.transaction.id").value(txId))
                .andExpect(jsonPath("$.transaction.attempts", hasSize(2)))
                .andExpect(jsonPath("$.transaction.attempts[0].attemptNumber").value(1))
                .andExpect(jsonPath("$.transaction.attempts[1].attemptNumber").value(2));
    }

    @Test
    void payHereCallbackEnforcesSignatureMerchantAmountCurrencyIdempotencyAndAdvancesReservationSafely()
            throws Exception {
        TestFixture fx = provisionShopReservationFixture(
                new BigDecimal("30.00"),
                new BigDecimal("2000.00"),
                new BigDecimal("5000.00")
        );
        AuthSession unrelatedCustomer = registerAndLogin("Unrelated Customer", "CUSTOMER");

        // Initiate online advance payment (1800.00 LKR)
        MvcResult initRes = mockMvc.perform(post("/api/payments/initiate")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + fx.customer().token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "reservationId", fx.reservationId(),
                                "paymentPurpose", "ADVANCE_PAYMENT",
                                "paymentMethod", "PAYHERE_ONLINE"
                        ))))
                .andExpect(status().isCreated())
                .andReturn();

        JsonNode initJson = objectMapper.readTree(initRes.getResponse().getContentAsString());
        String tx1Id = initJson.get("transaction").get("id").asText();
        String order1 = initJson.get("transaction").get("internalReference").asText();
        createdCallbackOrderRefs.add(order1);

        // 1. Invalid merchant_id rejected (400)
        sendPayHereCallback("9999999", order1, "PH-BAD-MERCH", "1800.00", "LKR", "2",
                computeMd5Sig("9999999", order1, "1800.00", "LKR", "2"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_MERCHANT_ID"));

        // 2. Invalid signature rejected (400)
        sendPayHereCallback(TEST_MERCHANT_ID, order1, "PH-BAD-SIG", "1800.00", "LKR", "2", "TAMPERED_SIG")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_CALLBACK_SIGNATURE"));

        // 3. Unknown transaction reference rejected (404)
        String unknownOrder = "PAY-UNKNOWN-" + UUID.randomUUID().toString().substring(0, 8);
        createdCallbackOrderRefs.add(unknownOrder);
        sendPayHereCallback(TEST_MERCHANT_ID, unknownOrder, "PH-UNK", "1800.00", "LKR", "2",
                computeMd5Sig(TEST_MERCHANT_ID, unknownOrder, "1800.00", "LKR", "2"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("UNKNOWN_PAYMENT_REFERENCE"));

        // 4. Amount mismatch rejected (400)
        sendPayHereCallback(TEST_MERCHANT_ID, order1, "PH-BAD-AMT", "100.00", "LKR", "2",
                computeMd5Sig(TEST_MERCHANT_ID, order1, "100.00", "LKR", "2"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("CALLBACK_AMOUNT_MISMATCH"));

        // 5. Currency mismatch rejected (400)
        sendPayHereCallback(TEST_MERCHANT_ID, order1, "PH-BAD-CUR", "1800.00", "USD", "2",
                computeMd5Sig(TEST_MERCHANT_ID, order1, "1800.00", "USD", "2"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("CALLBACK_CURRENCY_MISMATCH"));

        // Reservation must STILL be RESERVED after all rejected callbacks
        mockMvc.perform(get("/api/reservations/{id}", fx.reservationId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + fx.customer().token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RESERVED"));

        // 6. Pending callback (status_code=0) keeps tx PENDING and does NOT advance reservation
        sendPayHereCallback(TEST_MERCHANT_ID, order1, "PH-PEND-1", "1800.00", "LKR", "0",
                computeMd5Sig(TEST_MERCHANT_ID, order1, "1800.00", "LKR", "0"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.processingStatus").value("PROCESSED"))
                .andExpect(jsonPath("$.transactionStatus").value("PENDING"));

        mockMvc.perform(get("/api/reservations/{id}", fx.reservationId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + fx.customer().token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RESERVED"));

        // 7. Failed callback (status_code=-2) marks tx FAILED, does NOT advance reservation; duplicate ignored
        String failSig = computeMd5Sig(TEST_MERCHANT_ID, order1, "1800.00", "LKR", "-2");
        sendPayHereCallback(TEST_MERCHANT_ID, order1, "PH-FAIL-1", "1800.00", "LKR", "-2", failSig)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.processingStatus").value("PROCESSED"))
                .andExpect(jsonPath("$.transactionStatus").value("FAILED"));

        sendPayHereCallback(TEST_MERCHANT_ID, order1, "PH-FAIL-1", "1800.00", "LKR", "-2", failSig)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.processingStatus").value("DUPLICATE_IGNORED"))
                .andExpect(jsonPath("$.transactionStatus").value("FAILED"));

        mockMvc.perform(get("/api/reservations/{id}", fx.reservationId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + fx.customer().token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RESERVED"));

        // 8. Customer retries advance payment -> creates NEW transaction preserving failed tx1
        MvcResult retryRes = mockMvc.perform(post("/api/payments/initiate")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + fx.customer().token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "reservationId", fx.reservationId(),
                                "paymentPurpose", "ADVANCE_PAYMENT",
                                "paymentMethod", "PAYHERE_ONLINE"
                        ))))
                .andExpect(status().isCreated())
                .andReturn();

        JsonNode retryJson = objectMapper.readTree(retryRes.getResponse().getContentAsString());
        String tx2Id = retryJson.get("transaction").get("id").asText();
        String order2 = retryJson.get("transaction").get("internalReference").asText();
        assertThat(tx2Id).isNotEqualTo(tx1Id);

        // 9. Valid successful callback (status_code=2) marks tx2 SUCCEEDED & advances RESERVED -> ADVANCE_PAID
        String okSig = computeMd5Sig(TEST_MERCHANT_ID, order2, "1800.00", "LKR", "2");
        sendPayHereCallback(TEST_MERCHANT_ID, order2, "PH-OK-200", "1800.00", "LKR", "2", okSig)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.processingStatus").value("PROCESSED"))
                .andExpect(jsonPath("$.transactionStatus").value("SUCCEEDED"));

        mockMvc.perform(get("/api/reservations/{id}", fx.reservationId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + fx.customer().token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ADVANCE_PAID"))
                .andExpect(jsonPath("$.statusHistory", hasSize(2)));

        // 10. Duplicate successful callback ignored idempotently -> statusHistory stays size 2!
        sendPayHereCallback(TEST_MERCHANT_ID, order2, "PH-OK-200", "1800.00", "LKR", "2", okSig)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.processingStatus").value("DUPLICATE_IGNORED"))
                .andExpect(jsonPath("$.transactionStatus").value("SUCCEEDED"));

        mockMvc.perform(get("/api/reservations/{id}", fx.reservationId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + fx.customer().token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ADVANCE_PAID"))
                .andExpect(jsonPath("$.statusHistory", hasSize(2)));

        // 11. Late failed callback after verified success must NEVER overwrite SUCCEEDED
        String lateFailSig = computeMd5Sig(TEST_MERCHANT_ID, order2, "1800.00", "LKR", "-2");
        sendPayHereCallback(TEST_MERCHANT_ID, order2, "PH-LATE-FAIL", "1800.00", "LKR", "-2", lateFailSig)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.processingStatus").value("IGNORED_ALREADY_SUCCEEDED"))
                .andExpect(jsonPath("$.transactionStatus").value("SUCCEEDED"));

        // 12. Remaining pickup payment (4200.00 LKR) + verified success advances ADVANCE_PAID -> RENTED
        MvcResult remInit = mockMvc.perform(post("/api/payments/initiate")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + fx.customer().token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "reservationId", fx.reservationId(),
                                "paymentPurpose", "REMAINING_PICKUP",
                                "paymentMethod", "PAYHERE_ONLINE"
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.transaction.amount").value(4200.00))
                .andReturn();
        String remOrder = objectMapper.readTree(remInit.getResponse().getContentAsString())
                .get("transaction").get("internalReference").asText();

        sendPayHereCallback(TEST_MERCHANT_ID, remOrder, "PH-REM-300", "4200.00", "LKR", "2",
                computeMd5Sig(TEST_MERCHANT_ID, remOrder, "4200.00", "LKR", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.transactionStatus").value("SUCCEEDED"));

        mockMvc.perform(get("/api/reservations/{id}", fx.reservationId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + fx.customer().token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RENTED"));

        // 13. Transaction & history access control
        mockMvc.perform(get("/api/payments/{id}", tx2Id)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + unrelatedCustomer.token()))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/reservations/{id}/payments", fx.reservationId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + fx.customer().token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.advancePaid").value(true))
                .andExpect(jsonPath("$.remainingPickupPaid").value(true))
                .andExpect(jsonPath("$.totalVerifiedPaid").value(6000.00))
                .andExpect(jsonPath("$.transactions", hasSize(3)));

        mockMvc.perform(get("/api/payments/customer/history")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + fx.customer().token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(3)));

        mockMvc.perform(get("/api/payments/provider/history")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + fx.owner().token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(3)));
    }

    @Test
    void payAtShopConfirmationEnforcesProviderAuthorityAmountValidationAndIntegratesIssue12FinalSettlement()
            throws Exception {
        TestFixture fx = provisionShopReservationFixture(
                new BigDecimal("30.00"),
                new BigDecimal("2000.00"),
                new BigDecimal("3000.00")
        );
        AuthSession otherProvider = registerAndLogin("Other Shop Owner", "SHOP_OWNER");

        // Owning provider enables pay-at-shop
        mockMvc.perform(put("/api/provider/payment-settings")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + fx.owner().token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "onlinePaymentEnabled", true,
                                "payAtShopEnabled", true
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.payAtShopEnabled").value(true));

        // Customer selects pay-at-shop for advance payment (1800.00 LKR)
        MvcResult shopInit = mockMvc.perform(post("/api/payments/initiate")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + fx.customer().token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "reservationId", fx.reservationId(),
                                "paymentPurpose", "ADVANCE_PAYMENT",
                                "paymentMethod", "PAY_AT_SHOP"
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.transaction.status").value("PENDING"))
                .andExpect(jsonPath("$.transaction.paymentMethod").value("PAY_AT_SHOP"))
                .andExpect(jsonPath("$.payHereCheckout").isEmpty())
                .andReturn();
        String shopTxId = objectMapper.readTree(shopInit.getResponse().getContentAsString())
                .get("transaction").get("id").asText();

        // Customer cannot confirm their own physical payment (403)
        mockMvc.perform(post("/api/payments/pay-at-shop/confirm")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + fx.customer().token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "transactionId", shopTxId,
                                "confirmedAmount", new BigDecimal("1800.00")
                        ))))
                .andExpect(status().isForbidden());

        // Another provider cannot confirm this provider's payment (403)
        mockMvc.perform(post("/api/payments/pay-at-shop/confirm")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + otherProvider.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "transactionId", shopTxId,
                                "confirmedAmount", new BigDecimal("1800.00")
                        ))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("PAYMENT_ACCESS_DENIED"));

        // Partial/mismatched physical amount rejected (400)
        mockMvc.perform(post("/api/payments/pay-at-shop/confirm")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + fx.owner().token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "transactionId", shopTxId,
                                "confirmedAmount", new BigDecimal("1000.00"),
                                "receiptReference", "RCP-PARTIAL"
                        ))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.confirmedAmount").exists());

        // Owning provider confirms exact physical amount -> SUCCEEDED + audit actor + ADVANCE_PAID
        mockMvc.perform(post("/api/payments/pay-at-shop/confirm")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + fx.owner().token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "transactionId", shopTxId,
                                "confirmedAmount", new BigDecimal("1800.00"),
                                "receiptReference", "RCP-2026-001",
                                "notes", "Received cash at Colombo counter"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.reservationStatus").value("ADVANCE_PAID"))
                .andExpect(jsonPath("$.physicalConfirmation.confirmedAmount").value(1800.00))
                .andExpect(jsonPath("$.physicalConfirmation.confirmedByName").value("Payment Shop Owner"))
                .andExpect(jsonPath("$.physicalConfirmation.receiptReference").value("RCP-2026-001"))
                .andExpect(jsonPath("$.physicalConfirmation.confirmedAt").isNotEmpty());

        // Duplicate physical confirmation rejected (409)
        mockMvc.perform(post("/api/payments/pay-at-shop/confirm")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + fx.owner().token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "transactionId", shopTxId,
                                "confirmedAmount", new BigDecimal("1800.00")
                        ))))
                .andExpect(status().isConflict());

        // Advance reservation to QUALITY_TEST and create Issue #12 settlement with late fee + damage deduction
        transitionStatus(fx.owner().token(), fx.reservationId(), "RENTED");
        transitionStatus(fx.owner().token(), fx.reservationId(), "RETURNED");
        transitionStatus(fx.owner().token(), fx.reservationId(), "QUALITY_TEST");

        // Deposit is 3000.00. Add 4500.00 damage deduction -> finalAdditionalAmountDue = 1500.00
        mockMvc.perform(post("/api/reservations/{id}/settlement/damage-deductions", fx.reservationId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + fx.owner().token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "amount", new BigDecimal("4500.00"),
                                "reason", "Cracked lens hood verified on return"
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.finalAdditionalAmountDue").value(1500.00));

        // Customer initiates FINAL_SETTLEMENT payment -> backend uses Issue #12's authoritative 1500.00
        MvcResult settleInit = mockMvc.perform(post("/api/payments/initiate")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + fx.customer().token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "reservationId", fx.reservationId(),
                                "paymentPurpose", "FINAL_SETTLEMENT",
                                "paymentMethod", "PAY_AT_SHOP"
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.transaction.amount").value(1500.00))
                .andReturn();
        String settleTxId = objectMapper.readTree(settleInit.getResponse().getContentAsString())
                .get("transaction").get("id").asText();

        // Provider confirms final settlement physical payment -> reservation advances QUALITY_TEST -> FINAL_SETTLEMENT
        mockMvc.perform(post("/api/payments/pay-at-shop/confirm")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + fx.owner().token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "transactionId", settleTxId,
                                "confirmedAmount", new BigDecimal("1500.00"),
                                "receiptReference", "RCP-SETTLE-001"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.reservationStatus").value("FINAL_SETTLEMENT"));
    }

    @Test
    void concurrentDuplicatePayHereSuccessCallbacksResultInSingleTransitionAndNoDuplicateSuccess()
            throws Exception {
        TestFixture fx = provisionShopReservationFixture(
                new BigDecimal("25.00"),
                new BigDecimal("2000.00"),
                new BigDecimal("4000.00")
        );

        MvcResult initRes = mockMvc.perform(post("/api/payments/initiate")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + fx.customer().token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "reservationId", fx.reservationId(),
                                "paymentPurpose", "ADVANCE_PAYMENT",
                                "paymentMethod", "PAYHERE_ONLINE"
                        ))))
                .andExpect(status().isCreated())
                .andReturn();

        String orderId = objectMapper.readTree(initRes.getResponse().getContentAsString())
                .get("transaction").get("internalReference").asText();
        String sig = computeMd5Sig(TEST_MERCHANT_ID, orderId, "1500.00", "LKR", "2");

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch go = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Callable<String> task = () -> {
                ready.countDown();
                go.await();
                MvcResult res = sendPayHereCallback(
                        TEST_MERCHANT_ID, orderId, "PH-CONC-99", "1500.00", "LKR", "2", sig)
                        .andExpect(status().isOk())
                        .andReturn();
                return objectMapper.readTree(res.getResponse().getContentAsString())
                        .get("processingStatus").asText();
            };

            Future<String> f1 = pool.submit(task);
            Future<String> f2 = pool.submit(task);
            ready.await();
            go.countDown();

            List<String> outcomes = List.of(f1.get(), f2.get());
            assertThat(outcomes).containsExactlyInAnyOrder("PROCESSED", "DUPLICATE_IGNORED");
        } finally {
            pool.shutdownNow();
        }

        mockMvc.perform(get("/api/reservations/{id}", fx.reservationId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + fx.customer().token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ADVANCE_PAID"))
                .andExpect(jsonPath("$.statusHistory", hasSize(2)));
    }

    private org.springframework.test.web.servlet.ResultActions sendPayHereCallback(
            String merchantId,
            String orderId,
            String paymentId,
            String amount,
            String currency,
            String statusCode,
            String md5sig
    ) throws Exception {
        return mockMvc.perform(post("/api/payments/payhere/notify")
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .param("merchant_id", merchantId)
                .param("order_id", orderId)
                .param("payment_id", paymentId)
                .param("payhere_amount", amount)
                .param("payhere_currency", currency)
                .param("status_code", statusCode)
                .param("md5sig", md5sig)
                .param("status_message", "Sandbox callback"));
    }

    private static String computeMd5Sig(
            String merchantId,
            String orderId,
            String amount,
            String currency,
            String statusCode
    ) throws Exception {
        String secretHash = md5Upper(TEST_MERCHANT_SECRET);
        return md5Upper(merchantId + orderId + amount + currency + statusCode + secretHash);
    }

    private static String md5Upper(String input) throws Exception {
        MessageDigest md = MessageDigest.getInstance("MD5");
        return HexFormat.of().withUpperCase().formatHex(md.digest(input.getBytes(StandardCharsets.UTF_8)));
    }

    private TestFixture provisionShopReservationFixture(
            BigDecimal advancePercent,
            BigDecimal dailyRate,
            BigDecimal deposit
    ) throws Exception {
        AuthSession owner = registerAndLogin("Payment Shop Owner", "SHOP_OWNER");
        UUID profileId = createAndApproveProviderProfile(owner, "SHOP_OWNER", "Colombo Gear Rentals");
        UUID shopId = createShop(owner.token(), "Colombo Gear Hub");
        Long categoryId = itemCategoryRepository.findAllByActiveTrueOrderByNameAsc().get(0).getId();

        // Create pricing rule with configured advance percentage
        Map<String, Object> rulePayload = new LinkedHashMap<>();
        rulePayload.put("shopId", shopId);
        rulePayload.put("ruleName", "Standard Advance Rule");
        rulePayload.put("rentalRateUnit", "DAILY");
        rulePayload.put("rentalRate", dailyRate);
        rulePayload.put("minRentalDuration", 1);
        rulePayload.put("advancePaymentType", "PERCENTAGE");
        rulePayload.put("advancePaymentValue", advancePercent);
        rulePayload.put("refundableDeposit", deposit);
        rulePayload.put("lateFeeAmount", new BigDecimal("500.00"));
        rulePayload.put("lateFeeUnit", "DAILY");
        rulePayload.put("additionalChargeAmount", BigDecimal.ZERO);

        MvcResult ruleRes = mockMvc.perform(post("/api/provider/pricing-rules")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(rulePayload)))
                .andExpect(status().isCreated())
                .andReturn();
        createdRuleIds.add(UUID.fromString(
                objectMapper.readTree(ruleRes.getResponse().getContentAsString()).get("id").asText()));

        // Create & publish rental item (3 days * dailyRate = 6000.00)
        Map<String, Object> itemPayload = new LinkedHashMap<>();
        itemPayload.put("ownerType", "SHOP");
        itemPayload.put("name", "Sony FX3 Cinema Rig");
        itemPayload.put("description", "Full-frame cinema camera kit for rental");
        itemPayload.put("categoryId", categoryId);
        itemPayload.put("shopId", shopId.toString());
        itemPayload.put("rentalRate", dailyRate);
        itemPayload.put("rentalRateUnit", "DAILY");
        itemPayload.put("refundableDeposit", deposit);
        itemPayload.put("totalQuantity", 3);
        MvcResult itemRes = mockMvc.perform(post("/api/catalogue/items")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(itemPayload)))
                .andExpect(status().isCreated())
                .andReturn();
        UUID itemId = UUID.fromString(
                objectMapper.readTree(itemRes.getResponse().getContentAsString()).get("id").asText());
        createdItemIds.add(itemId);

        mockMvc.perform(patch("/api/catalogue/items/{id}/publish", itemId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token()))
                .andExpect(status().isOk());

        AuthSession customer = registerAndLogin("Nimal Perera", "CUSTOMER");
        LocalDate start = LocalDate.now(ZoneOffset.UTC).plusDays(4);
        LocalDate end = start.plusDays(3);

        MvcResult resResult = mockMvc.perform(post("/api/reservations")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customer.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "startDate", start.toString(),
                                "endDate", end.toString(),
                                "items", List.of(Map.of("rentalItemId", itemId, "quantity", 1))
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        UUID reservationId = UUID.fromString(
                objectMapper.readTree(resResult.getResponse().getContentAsString()).get("id").asText());
        createdReservationIds.add(reservationId);

        return new TestFixture(owner, customer, profileId, shopId, itemId, reservationId);
    }

    private void transitionStatus(String token, UUID reservationId, String targetStatus) throws Exception {
        mockMvc.perform(patch("/api/reservations/{id}/status", reservationId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("targetStatus", targetStatus))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(targetStatus));
    }

    private AuthSession registerAndLogin(String fullName, String role) throws Exception {
        String email = "pay_" + UUID.randomUUID().toString().substring(0, 8) + "@lendivo.test";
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

    private UUID createAndApproveProviderProfile(
            AuthSession session,
            String providerType,
            String displayName
    ) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("providerType", providerType);
        body.put("displayName", displayName);
        body.put("contactPersonName", "Manager");
        body.put("contactEmail", session.email());
        body.put("contactPhone", "+94771234567");
        body.put("addressLine", "45 Galle Road");
        body.put("city", "Colombo");
        body.put("district", "Colombo");
        body.put("postalCode", "00300");

        MvcResult res = mockMvc.perform(post("/api/providers/profile")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isCreated())
                .andReturn();
        UUID profileId = UUID.fromString(
                objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asText());
        createdProviderProfileIds.add(profileId);

        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(
                     "UPDATE provider_profiles SET verification_status = 'APPROVED' WHERE id = ?")) {
            ps.setObject(1, profileId);
            ps.executeUpdate();
        }
        return profileId;
    }

    private UUID createShop(String token, String name) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/shops")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", name,
                                "description", "Pro equipment rental shop",
                                "contactPhone", "+94112345678",
                                "contactEmail", "shop@lendivo.test",
                                "rentalTerms", "Return in clean condition"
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

    private record TestFixture(
            AuthSession owner,
            AuthSession customer,
            UUID providerProfileId,
            UUID shopId,
            UUID itemId,
            UUID reservationId
    ) {
    }
}
