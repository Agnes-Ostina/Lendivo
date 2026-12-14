package lk.lendivo.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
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
import java.sql.Connection;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.sql.DataSource;
import lk.lendivo.identity.domain.Role;
import lk.lendivo.identity.domain.RoleCode;
import lk.lendivo.identity.domain.User;
import lk.lendivo.identity.repository.RoleRepository;
import lk.lendivo.identity.repository.UserRepository;
import lk.lendivo.notification.domain.NotificationChannel;
import lk.lendivo.notification.domain.NotificationDeliveryStatus;
import lk.lendivo.notification.domain.NotificationEntityType;
import lk.lendivo.notification.domain.NotificationRecord;
import lk.lendivo.notification.domain.NotificationType;
import lk.lendivo.notification.repository.NotificationRepository;
import lk.lendivo.notification.service.EmailDeliveryService;
import lk.lendivo.notification.service.NotificationIntentEvent;
import lk.lendivo.notification.service.ReservationReminderScheduler;
import lk.lendivo.notification.service.WorkflowNotificationPublisher;
import lk.lendivo.payment.gateway.PayHereGatewayService;
import lk.lendivo.provider.domain.ProviderProfile;
import lk.lendivo.provider.domain.ProviderType;
import lk.lendivo.provider.domain.VerificationStatus;
import lk.lendivo.provider.repository.ProviderProfileRepository;
import lk.lendivo.reservation.domain.Reservation;
import lk.lendivo.reservation.domain.ReservationStatus;
import lk.lendivo.reservation.repository.ReservationRepository;
import lk.lendivo.storage.ObjectStorageService;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "lendivo.notifications.mail.enabled=true",
        "lendivo.notifications.mail.from=no-reply@lendivo.test",
        "lendivo.notifications.mail.max-retry-attempts=3",
        "lendivo.notifications.reminders.pickup-days-before=2",
        "lendivo.notifications.reminders.return-days-before=2",
        "lendivo.notifications.scheduler.enabled=false",
        "lendivo.payment.payhere.sandbox=true",
        "lendivo.payment.payhere.merchant-id=1229999",
        "lendivo.payment.payhere.merchant-secret=test-payhere-sandbox-secret-key"
})
class NotificationWorkflowIntegrationTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private ProviderProfileRepository providerProfileRepository;

    @Autowired
    private ReservationRepository reservationRepository;

    @Autowired
    private NotificationRepository notificationRepository;

    @Autowired
    private WorkflowNotificationPublisher notificationPublisher;

    @Autowired
    private EmailDeliveryService emailDeliveryService;

    @Autowired
    private ReservationReminderScheduler reminderScheduler;

    @Autowired
    private PayHereGatewayService payHereGatewayService;

    @MockitoBean
    private ObjectStorageService objectStorageService;

    @MockitoBean
    private JavaMailSender javaMailSender;

    @BeforeEach
    void setUp() {
        reset(javaMailSender);
        doNothing().when(javaMailSender).send(any(SimpleMailMessage.class));
        when(objectStorageService.generatePresignedGetUrl(any()))
                .thenReturn("https://silo.local/signed-evidence-url");
    }

    @Test
    void v11NotificationMigrationAppliesCleanlyToFreshSchema() throws Exception {
        String isolatedSchema = "notif_v11_" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        try (Connection conn = dataSource.getConnection(); Statement stmt = conn.createStatement()) {
            stmt.execute("CREATE SCHEMA " + isolatedSchema);
        }

        try {
            Flyway flyway = Flyway.configure()
                    .dataSource(dataSource)
                    .schemas(isolatedSchema)
                    .locations("classpath:db/migration")
                    .load();

            var result = flyway.migrate();
            assertThat(result.migrationsExecuted).isGreaterThanOrEqualTo(12);
            assertThat(flyway.info().current().getVersion().getVersion()).isEqualTo("12");
        } finally {
            try (Connection conn = dataSource.getConnection(); Statement stmt = conn.createStatement()) {
                stmt.execute("DROP SCHEMA IF EXISTS " + isolatedSchema + " CASCADE");
            }
        }
    }

    @Test
    void notificationApisEnforceAuthenticationOwnershipAndReadUnreadLifecycle() throws Exception {
        // 1. Unauthenticated requests must return 401
        mockMvc.perform(get("/api/notifications")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/notifications/unread-count")).andExpect(status().isUnauthorized());
        mockMvc.perform(patch("/api/notifications/read-all")).andExpect(status().isUnauthorized());

        // 2. Register two users -> each receives ACCOUNT_REGISTERED in-app + email notification
        String userAEmail = uniqueEmail("notif-user-a");
        String userBEmail = uniqueEmail("notif-user-b");
        UUID userAId = registerUser("Amaya Silva", userAEmail, "StrongPass123!", "CUSTOMER");
        registerUser("Bimal Perera", userBEmail, "StrongPass123!", "CUSTOMER");

        String tokenA = loginAndGetToken(userAEmail, "StrongPass123!");
        String tokenB = loginAndGetToken(userBEmail, "StrongPass123!");

        // Verify email was sent via mocked JavaMailSender
        ArgumentCaptor<SimpleMailMessage> mailCaptor = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(javaMailSender, atLeastOnce()).send(mailCaptor.capture());
        assertThat(mailCaptor.getAllValues())
                .anySatisfy(msg -> {
                    assertThat(msg.getTo()).containsExactly(userAEmail);
                    assertThat(msg.getSubject()).contains("Welcome to Lendivo");
                });

        // 3. User A sees their unread notification and count == 1
        mockMvc.perform(get("/api/notifications/unread-count")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount").value(1));

        MvcResult listResult = mockMvc.perform(get("/api/notifications")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].notificationType").value("ACCOUNT_REGISTERED"))
                .andExpect(jsonPath("$.items[0].read").value(false))
                .andExpect(jsonPath("$.unreadCount").value(1))
                .andReturn();

        UUID userANotifId = UUID.fromString(
                objectMapper.readTree(listResult.getResponse().getContentAsString())
                        .get("items").get(0).get("id").asText()
        );

        // 4. User B CANNOT mark User A's notification as read -> 403
        mockMvc.perform(patch("/api/notifications/{id}/read", userANotifId)
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("NOTIFICATION_ACCESS_DENIED"));

        // 5. User A marks their notification as read -> unreadCount becomes 0
        mockMvc.perform(patch("/api/notifications/{id}/read", userANotifId)
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.read").value(true))
                .andExpect(jsonPath("$.readAt").isNotEmpty());

        mockMvc.perform(get("/api/notifications/unread-count")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount").value(0));

        // 6. Publish two more notifications to User A and verify pagination & mark-all-read
        notificationPublisher.publish(NotificationIntentEvent.bothChannels(
                userAId, NotificationType.RESERVATION_CREATED, "TEST_BATCH_1:" + userAId,
                "Update 1", "First update", NotificationEntityType.RESERVATION, UUID.randomUUID(), "/reservations"));
        notificationPublisher.publish(NotificationIntentEvent.bothChannels(
                userAId, NotificationType.PAYMENT_SUCCEEDED, "TEST_BATCH_2:" + userAId,
                "Update 2", "Second update", NotificationEntityType.PAYMENT_TRANSACTION, UUID.randomUUID(), "/reservations"));

        mockMvc.perform(get("/api/notifications?page=0&size=2")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.hasNext").value(true))
                .andExpect(jsonPath("$.unreadCount").value(2));

        mockMvc.perform(patch("/api/notifications/read-all")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.updatedCount").value(2))
                .andExpect(jsonPath("$.unreadCount").value(0));
    }

    @Test
    void workflowEventsGenerateExpectedNotificationsAcrossAllModules() throws Exception {
        // Admin seed
        String adminEmail = uniqueEmail("notif-admin");
        createAdminUser(adminEmail, "AdminPass123!");
        String adminToken = loginAndGetToken(adminEmail, "AdminPass123!");

        // Shop Owner + Rejected Lender + Customer + Relocation Seller
        String shopEmail = uniqueEmail("notif-shop");
        UUID shopOwnerId = registerUser("Nimal Shop", shopEmail, "StrongPass123!", "SHOP_OWNER");
        String shopToken = loginAndGetToken(shopEmail, "StrongPass123!");

        String lenderEmail = uniqueEmail("notif-lender");
        UUID lenderId = registerUser("Kamal Lender", lenderEmail, "StrongPass123!", "INDIVIDUAL_LENDER");
        String lenderToken = loginAndGetToken(lenderEmail, "StrongPass123!");

        String customerEmail = uniqueEmail("notif-cust");
        UUID customerId = registerUser("Sahan Customer", customerEmail, "StrongPass123!", "CUSTOMER");
        String customerToken = loginAndGetToken(customerEmail, "StrongPass123!");

        String sellerEmail = uniqueEmail("notif-seller");
        UUID sellerId = registerUser("Dilani Seller", sellerEmail, "StrongPass123!", "RELOCATION_SELLER");
        String sellerToken = loginAndGetToken(sellerEmail, "StrongPass123!");

        // --- A. Provider Onboarding Submission + Admin Approval / Rejection ---
        UUID shopProfileId = createProviderProfile(shopToken, "SHOP_OWNER", "Colombo Pro Rentals", null);
        UUID lenderProfileId = createProviderProfile(lenderToken, "INDIVIDUAL_LENDER", "Kamal Gear", "199212345678");
        createProviderProfile(sellerToken, "RELOCATION_SELLER", "Dilani Relocation", null);

        assertUserHasNotificationType(shopOwnerId, NotificationType.PROVIDER_PROFILE_SUBMITTED);

        mockMvc.perform(post("/api/admin/providers/{id}/approve", shopProfileId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("reason", "Business verified"))))
                .andExpect(status().isOk());
        assertUserHasNotificationType(shopOwnerId, NotificationType.PROVIDER_APPROVED);

        mockMvc.perform(post("/api/admin/providers/{id}/reject", lenderProfileId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("reason", "Unverifiable NIC"))))
                .andExpect(status().isOk());
        assertUserHasNotificationType(lenderId, NotificationType.PROVIDER_REJECTED);

        // Setup Shop, Location, Published Rental Item
        UUID shopId = createShop(shopToken, "Colombo Pro Shop");
        UUID locationId = createShopLocation(shopToken, shopId);
        long categoryId = getFirstCategoryId(shopToken);
        UUID itemId = createAndPublishItem(shopToken, shopId, locationId, categoryId);

        // --- B. Reservation Creation + Cancellation ---
        LocalDate start = LocalDate.now().plusDays(1);
        LocalDate end = LocalDate.now().plusDays(3);
        UUID resToCancelId = createReservation(customerToken, itemId, start.plusDays(15), end.plusDays(15));
        assertUserHasNotificationType(customerId, NotificationType.RESERVATION_CREATED);
        assertUserHasNotificationType(shopOwnerId, NotificationType.RESERVATION_CREATED);

        mockMvc.perform(post("/api/reservations/{id}/cancel", resToCancelId)
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("reason", "Schedule changed"))))
                .andExpect(status().isOk());
        assertUserHasNotificationType(shopOwnerId, NotificationType.RESERVATION_CANCELLED);

        // --- C. Payments (Pay-at-Shop pending + confirm, PayHere failed + succeeded) ---
        mockMvc.perform(post("/api/provider/pricing-rules")
                        .header("Authorization", "Bearer " + shopToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.ofEntries(
                                Map.entry("shopId", shopId),
                                Map.entry("ruleName", "Standard Daily Advance"),
                                Map.entry("rentalRate", 8000),
                                Map.entry("rentalRateUnit", "DAILY"),
                                Map.entry("minRentalDuration", 1),
                                Map.entry("advancePaymentType", "PERCENTAGE"),
                                Map.entry("advancePaymentValue", 30),
                                Map.entry("refundableDeposit", 15000),
                                Map.entry("lateFeeAmount", 1000),
                                Map.entry("lateFeeUnit", "DAILY"),
                                Map.entry("additionalChargeAmount", 0)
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

        UUID activeResId = createReservation(customerToken, itemId, start, end);

        // Initiate PAY_AT_SHOP for ADVANCE_PAYMENT -> triggers PAYMENT_PENDING
        MvcResult initShopPay = mockMvc.perform(post("/api/payments/initiate")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "reservationId", activeResId,
                                "paymentPurpose", "ADVANCE_PAYMENT",
                                "paymentMethod", "PAY_AT_SHOP"
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode shopPayNode = objectMapper.readTree(initShopPay.getResponse().getContentAsString()).get("transaction");
        UUID shopPayTxId = UUID.fromString(shopPayNode.get("id").asText());
        BigDecimal shopPayAmount = new BigDecimal(shopPayNode.get("amount").asText());

        assertUserHasNotificationType(customerId, NotificationType.PAYMENT_PENDING);
        assertUserHasNotificationType(shopOwnerId, NotificationType.PAYMENT_PENDING);

        // Confirm PAY_AT_SHOP -> triggers PAY_AT_SHOP_CONFIRMED
        mockMvc.perform(post("/api/payments/pay-at-shop/confirm")
                        .header("Authorization", "Bearer " + shopToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "transactionId", shopPayTxId,
                                "confirmedAmount", shopPayAmount,
                                "currency", "LKR",
                                "receiptReference", "RCPT-NOTIF-" + UUID.randomUUID().toString().substring(0, 8)
                        ))))
                .andExpect(status().isOk());
        assertUserHasNotificationType(customerId, NotificationType.PAY_AT_SHOP_CONFIRMED);

        // Initiate PayHere ONLINE for REMAINING_PICKUP -> simulate verified FAILED then SUCCEEDED callback
        MvcResult initOnline = mockMvc.perform(post("/api/payments/initiate")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "reservationId", activeResId,
                                "paymentPurpose", "REMAINING_PICKUP",
                                "paymentMethod", "PAYHERE_ONLINE"
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode onlineTx = objectMapper.readTree(initOnline.getResponse().getContentAsString()).get("transaction");
        String orderRef = onlineTx.get("internalReference").asText();
        String formattedAmount = String.format(java.util.Locale.ROOT, "%.2f", new BigDecimal(onlineTx.get("amount").asText()));

        // Verified PayHere FAILED (-2)
        String failSig = computeTestPayHereSig("1229999", orderRef, formattedAmount, "LKR", "-2", "test-payhere-sandbox-secret-key");
        mockMvc.perform(post("/api/payments/payhere/notify")
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("merchant_id", "1229999")
                        .param("order_id", orderRef)
                        .param("payment_id", "PH-FAIL-" + UUID.randomUUID().toString().substring(0, 8))
                        .param("payhere_amount", formattedAmount)
                        .param("payhere_currency", "LKR")
                        .param("status_code", "-2")
                        .param("md5sig", failSig)
                        .param("status_message", "Card declined"))
                .andExpect(status().isOk());
        assertUserHasNotificationType(customerId, NotificationType.PAYMENT_FAILED);

        // Re-initiate online payment and send verified PayHere SUCCEEDED (2)
        MvcResult initOnline2 = mockMvc.perform(post("/api/payments/initiate")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "reservationId", activeResId,
                                "paymentPurpose", "REMAINING_PICKUP",
                                "paymentMethod", "PAYHERE_ONLINE"
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        String orderRef2 = objectMapper.readTree(initOnline2.getResponse().getContentAsString())
                .get("transaction").get("internalReference").asText();
        String okSig = computeTestPayHereSig("1229999", orderRef2, formattedAmount, "LKR", "2", "test-payhere-sandbox-secret-key");
        mockMvc.perform(post("/api/payments/payhere/notify")
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("merchant_id", "1229999")
                        .param("order_id", orderRef2)
                        .param("payment_id", "PH-OK-" + UUID.randomUUID().toString().substring(0, 8))
                        .param("payhere_amount", formattedAmount)
                        .param("payhere_currency", "LKR")
                        .param("status_code", "2")
                        .param("md5sig", okSig)
                        .param("status_message", "Successfully received"))
                .andExpect(status().isOk());
        assertUserHasNotificationType(customerId, NotificationType.PAYMENT_SUCCEEDED);
        assertUserHasNotificationType(shopOwnerId, NotificationType.PAYMENT_SUCCEEDED);

        // --- E. Inspection Acknowledgement ---
        MvcResult createInsp = mockMvc.perform(post("/api/reservations/{id}/inspections/pickup", activeResId)
                        .header("Authorization", "Bearer " + shopToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "rentalItemId", itemId,
                                "observedCondition", "Clean condition",
                                "conditionNotes", "No scratches"
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        UUID inspectionId = UUID.fromString(
                objectMapper.readTree(createInsp.getResponse().getContentAsString()).get("id").asText()
        );
        MockMultipartFile photo = new MockMultipartFile(
                "files", "pickup.png", "image/png", new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1, 2});
        mockMvc.perform(multipart("/api/reservations/{resId}/inspections/{inspId}/evidence", activeResId, inspectionId)
                        .file(photo)
                        .header("Authorization", "Bearer " + shopToken))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/reservations/{resId}/inspections/{inspId}/complete", activeResId, inspectionId)
                        .header("Authorization", "Bearer " + shopToken))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/reservations/{resId}/inspections/{inspId}/acknowledge/customer", activeResId, inspectionId)
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("note", "Confirmed"))))
                .andExpect(status().isOk());

        assertUserHasNotificationType(shopOwnerId, NotificationType.INSPECTION_ACKNOWLEDGED);
        // Ensure private inspection evidence URL is never leaked in notification message
        List<NotificationRecord> shopInApp = notificationRepository
                .findAllByRecipientUserIdAndChannelOrderByCreatedAtDesc(shopOwnerId, NotificationChannel.IN_APP);
        assertThat(shopInApp).noneMatch(n -> n.getMessage().contains("signed-evidence-url"));

        // --- F. Rental Settlement Finalization ---
        mockMvc.perform(post("/api/reservations/{id}/settlement/calculate", activeResId)
                        .header("Authorization", "Bearer " + shopToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("finalizeSettlement", true))))
                .andExpect(status().isOk());
        assertUserHasNotificationType(customerId, NotificationType.SETTLEMENT_COMPLETED);
        assertUserHasNotificationType(shopOwnerId, NotificationType.SETTLEMENT_COMPLETED);

        // --- G. Relocation Decisions & Offers ---
        UUID sub1Id = createRelocationSubmission(sellerToken, shopId, categoryId, "Oak Dining Table");
        mockMvc.perform(post("/api/relocation/submissions/{id}/start-review", sub1Id)
                        .header("Authorization", "Bearer " + shopToken))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/relocation/submissions/{id}/request-info", sub1Id)
                        .header("Authorization", "Bearer " + shopToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("message", "Share leg dimensions"))))
                .andExpect(status().isOk());
        assertUserHasNotificationType(sellerId, NotificationType.RELOCATION_INFO_REQUESTED);

        mockMvc.perform(post("/api/relocation/submissions/{id}/respond-info", sub1Id)
                        .header("Authorization", "Bearer " + sellerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("responseMessage", "Height is 75cm"))))
                .andExpect(status().isOk());
        assertUserHasNotificationType(shopOwnerId, NotificationType.RELOCATION_INFO_PROVIDED);

        MvcResult offerRes = mockMvc.perform(post("/api/relocation/submissions/{id}/offers", sub1Id)
                        .header("Authorization", "Bearer " + shopToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "offerAmount", 42000,
                                "offerNotes", "Fair resale price"
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        assertUserHasNotificationType(sellerId, NotificationType.RELOCATION_OFFER_MADE);
        UUID offerId = UUID.fromString(
                objectMapper.readTree(offerRes.getResponse().getContentAsString())
                        .get("offers").get(0).get("id").asText()
        );

        mockMvc.perform(post("/api/relocation/submissions/{subId}/offers/{offerId}/accept", sub1Id, offerId)
                        .header("Authorization", "Bearer " + sellerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("responseNote", "Deal!"))))
                .andExpect(status().isOk());
        assertUserHasNotificationType(shopOwnerId, NotificationType.RELOCATION_OFFER_ACCEPTED);

        mockMvc.perform(post("/api/relocation/submissions/{id}/shop-accept", sub1Id)
                        .header("Authorization", "Bearer " + shopToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("reason", "Confirmed"))))
                .andExpect(status().isOk());
        assertUserHasNotificationType(sellerId, NotificationType.RELOCATION_SHOP_ACCEPTED);

        mockMvc.perform(post("/api/relocation/submissions/{id}/convert-to-inventory", sub1Id)
                        .header("Authorization", "Bearer " + shopToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "shopLocationId", locationId,
                                "rentalRate", 2500,
                                "rentalRateUnit", "DAILY",
                                "refundableDeposit", 5000,
                                "totalQuantity", 1
                        ))))
                .andExpect(status().isCreated());
        assertUserHasNotificationType(sellerId, NotificationType.RELOCATION_COMPLETED);

        // Second submission rejected -> RELOCATION_REJECTED
        UUID sub2Id = createRelocationSubmission(sellerToken, shopId, categoryId, "Broken Chair");
        mockMvc.perform(post("/api/relocation/submissions/{id}/start-review", sub2Id)
                        .header("Authorization", "Bearer " + shopToken))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/relocation/submissions/{id}/reject", sub2Id)
                        .header("Authorization", "Bearer " + shopToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("reason", "Structural damage"))))
                .andExpect(status().isOk());
        assertUserHasNotificationType(sellerId, NotificationType.RELOCATION_REJECTED);
    }

    @Test
    void idempotencyRemindersAndSmtpFailureIsolationWorkReliably() throws Exception {
        String shopEmail = uniqueEmail("rel-shop");
        UUID shopOwnerId = registerUser("Rel Shop", shopEmail, "StrongPass123!", "SHOP_OWNER");
        String shopToken = loginAndGetToken(shopEmail, "StrongPass123!");
        UUID shopProfileId = createProviderProfile(shopToken, "SHOP_OWNER", "Reliability Rentals", null);

        // Approve provider directly in DB for concise test setup
        ProviderProfile profile = providerProfileRepository.findById(shopProfileId).orElseThrow();
        profile.approveVerification(null, "Test approval");
        providerProfileRepository.saveAndFlush(profile);

        UUID shopId = createShop(shopToken, "Reliability Shop");
        UUID locationId = createShopLocation(shopToken, shopId);
        long categoryId = getFirstCategoryId(shopToken);
        UUID itemId = createAndPublishItem(shopToken, shopId, locationId, categoryId);

        String custEmail = uniqueEmail("rel-cust");
        UUID customerId = registerUser("Rel Customer", custEmail, "StrongPass123!", "CUSTOMER");
        String custToken = loginAndGetToken(custEmail, "StrongPass123!");

        // 1. Duplicate event publishing creates only ONE IN_APP and ONE EMAIL record
        String dupKey = "DUP_EVENT:" + UUID.randomUUID();
        NotificationIntentEvent event = NotificationIntentEvent.bothChannels(
                customerId, NotificationType.RESERVATION_CREATED, dupKey,
                "Idempotent Test", "Should only persist once",
                NotificationEntityType.RESERVATION, UUID.randomUUID(), "/reservations"
        );
        reset(javaMailSender);
        doNothing().when(javaMailSender).send(any(SimpleMailMessage.class));

        notificationPublisher.publish(event);
        notificationPublisher.publish(event);

        List<NotificationRecord> persisted = notificationRepository
                .findAllByIdempotencyKeyAndRecipientUserId(dupKey, customerId);
        assertThat(persisted).hasSize(2); // exactly 1 IN_APP + 1 EMAIL
        verify(javaMailSender, times(1)).send(any(SimpleMailMessage.class));

        // 2. SMTP Failure Isolation: Reservation and Payment MUST STILL SUCCEED when SMTP throws!
        reset(javaMailSender);
        doThrow(new MailSendException("SMTP connection failed password=super-secret-smtp-pass"))
                .when(javaMailSender).send(any(SimpleMailMessage.class));

        LocalDate today = LocalDate.now();
        UUID resId = createReservation(custToken, itemId, today.plusDays(1), today.plusDays(3));
        assertThat(reservationRepository.findById(resId)).isPresent();

        // Confirm failed email outbox record was tracked with sanitized reason (no secret leaked!)
        String resKey = "RESERVATION_CREATED:" + resId;
        NotificationRecord failedEmail = notificationRepository
                .findAllByIdempotencyKeyAndRecipientUserId(resKey, customerId)
                .stream()
                .filter(n -> n.getChannel() == NotificationChannel.EMAIL)
                .findFirst()
                .orElseThrow();
        assertThat(failedEmail.getDeliveryStatus()).isEqualTo(NotificationDeliveryStatus.FAILED);
        assertThat(failedEmail.getAttemptCount()).isEqualTo(1);
        assertThat(failedEmail.getFailureReason()).contains("[REDACTED]");
        assertThat(failedEmail.getFailureReason()).doesNotContain("super-secret-smtp-pass");

        // 3. Safe Email Retry: restore SMTP -> retry succeeds once, second retry sends ZERO duplicates
        reset(javaMailSender);
        doNothing().when(javaMailSender).send(any(SimpleMailMessage.class));

        int retried = emailDeliveryService.retryPendingAndFailedEmails();
        assertThat(retried).isGreaterThanOrEqualTo(1);

        NotificationRecord afterRetry = notificationRepository.findById(failedEmail.getId()).orElseThrow();
        assertThat(afterRetry.getDeliveryStatus()).isEqualTo(NotificationDeliveryStatus.SENT);
        assertThat(afterRetry.getAttemptCount()).isEqualTo(2);

        // Retry again -> already SENT records must not be re-sent
        reset(javaMailSender);
        emailDeliveryService.retryPendingAndFailedEmails();
        NotificationRecord afterSecondRetry = notificationRepository.findById(failedEmail.getId()).orElseThrow();
        assertThat(afterSecondRetry.getAttemptCount()).isEqualTo(2);

        // 4. Scheduled Pickup & Return Reminders + Cancelled Reservation Exclusion + Duplicate Prevention
        UUID cancelledResId = createReservation(custToken, itemId, today.plusDays(1), today.plusDays(2));
        mockMvc.perform(post("/api/reservations/{id}/cancel", cancelledResId)
                        .header("Authorization", "Bearer " + custToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("reason", "Not needed"))))
                .andExpect(status().isOk());

        // Move active reservation into RENTED for return reminder test using a second reservation
        UUID rentedResId = createReservation(custToken, itemId, today, today.plusDays(1));
        Reservation rentedEntity = reservationRepository.findById(rentedResId).orElseThrow();
        rentedEntity.transitionTo(ReservationStatus.RENTED);
        reservationRepository.saveAndFlush(rentedEntity);

        // Run reminder scheduler TWICE
        reminderScheduler.sendUpcomingReminders(today);
        reminderScheduler.sendUpcomingReminders(today);

        // Pickup reminder exists ONCE for active reservation (resId), ZERO for cancelledResId
        String activePickupKey = "REMINDER:PICKUP:" + resId + ":" + today.plusDays(1);
        assertThat(notificationRepository.findAllByIdempotencyKeyAndRecipientUserId(activePickupKey, customerId))
                .hasSize(2); // 1 IN_APP + 1 EMAIL (no duplicates!)
        assertThat(notificationRepository.findAllByIdempotencyKeyAndRecipientUserId(activePickupKey, shopOwnerId))
                .hasSize(2);

        String cancelledPickupKey = "REMINDER:PICKUP:" + cancelledResId + ":" + today.plusDays(1);
        assertThat(notificationRepository.findAllByIdempotencyKeyAndRecipientUserId(cancelledPickupKey, customerId))
                .isEmpty();

        // Return reminder exists ONCE for rentedResId
        String returnKey = "REMINDER:RETURN:" + rentedResId + ":" + today.plusDays(1);
        assertThat(notificationRepository.findAllByIdempotencyKeyAndRecipientUserId(returnKey, customerId))
                .hasSize(2);
        assertThat(notificationRepository.findAllByIdempotencyKeyAndRecipientUserId(returnKey, shopOwnerId))
                .hasSize(2);
    }

    // ==================== HELPERS ====================

    private void assertUserHasNotificationType(UUID userId, NotificationType expectedType) {
        List<NotificationRecord> records = notificationRepository
                .findAllByRecipientUserIdAndChannelOrderByCreatedAtDesc(userId, NotificationChannel.IN_APP);
        assertThat(records)
                .as("Expected user %s to have IN_APP notification %s", userId, expectedType)
                .anyMatch(r -> r.getNotificationType() == expectedType);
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

    private void createAdminUser(String email, String password) {
        Role adminRole = roleRepository.findByRoleCode(RoleCode.ADMIN).orElseThrow();
        User admin = new User("Notif Admin", email, passwordEncoder.encode(password), "+94770000016");
        admin.addRole(adminRole);
        userRepository.saveAndFlush(admin);
    }

    private String loginAndGetToken(String email, String password) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", email,
                                "password", password
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("accessToken").asText();
    }

    private UUID createProviderProfile(String token, String type, String displayName, String nic) throws Exception {
        Map<String, Object> body = new java.util.LinkedHashMap<>();
        body.put("providerType", type);
        body.put("displayName", displayName);
        body.put("contactPersonName", "Contact Person");
        body.put("contactEmail", uniqueEmail("provider-contact"));
        body.put("contactPhone", "+94771112233");
        body.put("addressLine", "100 Galle Road");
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
                                "description", "Verified rental shop",
                                "contactPhone", "+94112223344",
                                "contactEmail", uniqueEmail("shop-info")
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
                                "addressLine", "100 Galle Road",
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

    private UUID createAndPublishItem(String token, UUID shopId, UUID locationId, long categoryId) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/catalogue/items")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "ownerType", "SHOP",
                                "shopId", shopId,
                                "shopLocationId", locationId,
                                "categoryId", categoryId,
                                "name", "Canon R5 Camera Kit",
                                "description", "Professional mirrorless camera kit",
                                "rentalRate", 8000,
                                "rentalRateUnit", "DAILY",
                                "refundableDeposit", 15000,
                                "totalQuantity", 5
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

    private UUID createRelocationSubmission(String token, UUID shopId, long categoryId, String title) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/relocation/submissions")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.ofEntries(
                                Map.entry("assignedShopId", shopId),
                                Map.entry("categoryId", categoryId),
                                Map.entry("itemTitle", title),
                                Map.entry("itemDescription", "Well-maintained household item for relocation sale"),
                                Map.entry("itemCondition", "GOOD"),
                                Map.entry("expectedSellingPrice", 45000),
                                Map.entry("contactName", "Dilani Seller"),
                                Map.entry("contactPhone", "+94779998877"),
                                Map.entry("preferredContactMethod", "PHONE"),
                                Map.entry("collectionAddress", "12 Flower Road"),
                                Map.entry("collectionCity", "Colombo")
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asText());
    }

    private static String computeTestPayHereSig(
            String merchantId,
            String orderId,
            String amount,
            String currency,
            String statusCode,
            String secret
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
