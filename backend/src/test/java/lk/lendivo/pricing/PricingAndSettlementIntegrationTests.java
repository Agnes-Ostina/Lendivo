package lk.lendivo.pricing;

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
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.sql.DataSource;
import lk.lendivo.catalogue.repository.ItemCategoryRepository;
import lk.lendivo.catalogue.repository.RentalItemRepository;
import lk.lendivo.identity.repository.UserRepository;
import lk.lendivo.inspection.repository.ConditionInspectionRepository;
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
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
class PricingAndSettlementIntegrationTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ProviderPricingRuleRepository pricingRuleRepository;

    @Autowired
    private ConditionInspectionRepository inspectionRepository;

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

    private final List<UUID> createdInspectionIds = new ArrayList<>();
    private final List<UUID> createdReservationIds = new ArrayList<>();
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
    void cleanUp() {
        if (!createdInspectionIds.isEmpty()) {
            inspectionRepository.deleteAllById(createdInspectionIds);
            createdInspectionIds.clear();
        }
        if (!createdReservationIds.isEmpty()) {
            reservationRepository.deleteAllById(createdReservationIds);
            createdReservationIds.clear();
        }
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
    void flywayV7MigrationAppliesCleanlyAlongsideV1ToV6InIsolatedSchema() throws Exception {
        MigrationInfo[] applied = flyway.info().applied();
        assertThat(applied)
                .anySatisfy(info -> {
                    assertThat(info.getVersion().getVersion()).isEqualTo("7");
                    assertThat(info.getScript()).isEqualTo("V7__create_pricing_and_settlements.sql");
                    assertThat(info.getState()).isEqualTo(MigrationState.SUCCESS);
                });

        String isolatedSchema = "prc_v7_" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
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

            assertThat(result.migrationsExecuted).isGreaterThanOrEqualTo(7);

            try (Connection conn = dataSource.getConnection();
                 PreparedStatement ps = conn.prepareStatement(
                         "SELECT table_name FROM information_schema.tables "
                                 + "WHERE table_schema = ? "
                                 + "AND table_name IN ('provider_pricing_rules', 'reservation_charge_breakdowns', 'rental_settlements', 'settlement_line_items')")) {
                ps.setString(1, isolatedSchema);
                List<String> found = new ArrayList<>();
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        found.add(rs.getString(1));
                    }
                }
                assertThat(found).containsExactlyInAnyOrder(
                        "provider_pricing_rules",
                        "reservation_charge_breakdowns",
                        "rental_settlements",
                        "settlement_line_items"
                );
            }
        } finally {
            try (Connection conn = dataSource.getConnection();
                 Statement stmt = conn.createStatement()) {
                stmt.execute("DROP SCHEMA IF EXISTS " + isolatedSchema + " CASCADE");
            }
        }
    }

    @Test
    void providerPricingRulesValidateEnforceOwnershipAndPreserveReservationSnapshots() throws Exception {
        Long categoryId = firstCategoryId();
        TestAccount ownerA = createApprovedShopOwner("Pricing Owner A");
        TestAccount ownerB = createApprovedShopOwner("Pricing Owner B");
        TestAccount customer = registerAndLogin("Pricing Customer", "CUSTOMER");

        UUID shopA = createShopAndTrack(ownerA.token(), "Colombo Pro Audio");
        UUID itemA = createAndPublishShopItem(
                ownerA.token(), shopA, categoryId, "Rode Boom Mic",
                new BigDecimal("5000.00"), new BigDecimal("10000.00"), 2);

        // 1. Customer cannot create or list provider pricing rules -> 403
        mockMvc.perform(post("/api/provider/pricing-rules")
                        .header(HttpHeaders.AUTHORIZATION, bearer(customer.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(validRulePayload(shopA))))
                .andExpect(status().isForbidden());

        // 2. Invalid pricing rule (>100% advance, negative rate, missing additional charge description) -> 400
        Map<String, Object> badRule = validRulePayload(shopA);
        badRule.put("rentalRate", -100.00);
        badRule.put("advancePaymentValue", 150.00);
        badRule.put("additionalChargeDescription", "");
        mockMvc.perform(post("/api/provider/pricing-rules")
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerA.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(badRule)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        // 3. Owner A creates valid rule: 30% advance, LKR 500 cleaning fee, LKR 1500/day late fee
        MvcResult createRuleRes = mockMvc.perform(post("/api/provider/pricing-rules")
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerA.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(validRulePayload(shopA))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.ruleName").value("Standard Studio Rule"))
                .andExpect(jsonPath("$.advancePaymentType").value("PERCENTAGE"))
                .andExpect(jsonPath("$.advancePaymentValue").value(30.0))
                .andExpect(jsonPath("$.active").value(true))
                .andReturn();
        UUID ruleId = UUID.fromString(
                objectMapper.readTree(createRuleRes.getResponse().getContentAsString()).get("id").asText());
        createdRuleIds.add(ruleId);

        // 4. Owner B cannot view or modify Owner A's pricing rule -> 403
        mockMvc.perform(get("/api/provider/pricing-rules/" + ruleId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerB.token())))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("PRICING_ACCESS_DENIED"));

        mockMvc.perform(put("/api/provider/pricing-rules/" + ruleId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerB.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(validRulePayload(null))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("PRICING_ACCESS_DENIED"));

        // 5. Availability check automatically reflects Owner A's active pricing rule!
        //    3 days * 5000 = 15000 rental; 30% advance = 4500; remaining pickup = 10500;
        //    deposit = 10000; additional = 500 -> total estimated = 25500
        LocalDate start = LocalDate.now().plusDays(10);
        LocalDate end = LocalDate.now().plusDays(13);
        mockMvc.perform(get("/api/rental-items/" + itemA + "/availability")
                        .param("startDate", start.toString())
                        .param("endDate", end.toString())
                        .param("quantity", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estimatedRentalAmount").value(15000.0))
                .andExpect(jsonPath("$.advanceAmountDue").value(4500.0))
                .andExpect(jsonPath("$.remainingPickupAmount").value(10500.0))
                .andExpect(jsonPath("$.estimatedDepositAmount").value(10000.0))
                .andExpect(jsonPath("$.additionalChargesTotal").value(500.0))
                .andExpect(jsonPath("$.estimatedTotalAmount").value(25500.0))
                .andExpect(jsonPath("$.lateFeeAmount").value(1500.0));

        // 6. Customer books reservation -> charge breakdown snapshot persisted
        UUID reservationId = createReservationAndTrack(customer.token(), itemA, start, end);

        // 7. Owner A updates pricing rule to 80% advance & LKR 5000 late fee
        Map<String, Object> updatedRule = validRulePayload(shopA);
        updatedRule.put("advancePaymentValue", 80.00);
        updatedRule.put("lateFeeAmount", 5000.00);
        updatedRule.put("additionalChargeAmount", 2500.00);
        mockMvc.perform(put("/api/provider/pricing-rules/" + ruleId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerA.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updatedRule)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.advancePaymentValue").value(80.0));

        // 8. Existing reservation's charge breakdown MUST STILL reflect the original 30% / 500 / 1500 snapshot!
        mockMvc.perform(get("/api/reservations/" + reservationId + "/charge-breakdown")
                        .header(HttpHeaders.AUTHORIZATION, bearer(customer.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rentalSubtotal").value(15000.0))
                .andExpect(jsonPath("$.advanceAmountDue").value(4500.0))
                .andExpect(jsonPath("$.remainingPickupAmount").value(10500.0))
                .andExpect(jsonPath("$.refundableDeposit").value(10000.0))
                .andExpect(jsonPath("$.additionalChargesTotal").value(500.0))
                .andExpect(jsonPath("$.lateFeeRateSnapshot").value(1500.0))
                .andExpect(jsonPath("$.totalEstimatedAmount").value(25500.0));

        // 9. Toggle rule inactive
        mockMvc.perform(patch("/api/provider/pricing-rules/" + ruleId + "/status")
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerA.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("active", false))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));
    }

    @Test
    void settlementCalculatesLateFeesIdempotentlyRecordsInspectionLinkedDamageDeductionAndEnforcesAccess() throws Exception {
        Long categoryId = firstCategoryId();
        TestAccount owner = createApprovedShopOwner("Settlement Owner");
        TestAccount otherProvider = createApprovedShopOwner("Other Provider");
        TestAccount customer = registerAndLogin("Settlement Customer", "CUSTOMER");
        TestAccount otherCustomer = registerAndLogin("Unrelated Customer", "CUSTOMER");

        UUID shopId = createShopAndTrack(owner.token(), "Kandy Outdoor Gear");
        UUID itemId = createAndPublishShopItem(
                owner.token(), shopId, categoryId, "4-Person Alpine Tent",
                new BigDecimal("4000.00"), new BigDecimal("10000.00"), 2);

        // Configure rule: 25% advance, LKR 500 cleaning fee, LKR 1500/day late fee
        MvcResult ruleRes = mockMvc.perform(post("/api/provider/pricing-rules")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(validRulePayload(shopId))))
                .andExpect(status().isCreated())
                .andReturn();
        createdRuleIds.add(UUID.fromString(
                objectMapper.readTree(ruleRes.getResponse().getContentAsString()).get("id").asText()));

        LocalDate start = LocalDate.now().plusDays(5);
        LocalDate end = LocalDate.now().plusDays(8); // 3 days -> 12000 rental, 10000 deposit, 500 additional
        UUID reservationId = createReservationAndTrack(customer.token(), itemId, start, end);

        // Advance workflow to RETURNED and create a RETURN inspection to reference in damage deduction
        transitionReservation(owner.token(), reservationId, "ADVANCE_PAID");
        transitionReservation(owner.token(), reservationId, "RENTED");
        transitionReservation(owner.token(), reservationId, "RETURNED");

        MvcResult inspRes = mockMvc.perform(post("/api/reservations/" + reservationId + "/inspections/return")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "rentalItemId", itemId.toString(),
                                "observedCondition", "Torn rainfly zipper."
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        UUID returnInspectionId = UUID.fromString(
                objectMapper.readTree(inspRes.getResponse().getContentAsString()).get("id").asText());
        createdInspectionIds.add(returnInspectionId);

        // 1. Customer cannot trigger settlement calculation or add damage deductions -> 403
        mockMvc.perform(post("/api/reservations/" + reservationId + "/settlement/calculate")
                        .header(HttpHeaders.AUTHORIZATION, bearer(customer.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden());

        // 2. Calculate settlement with 2 days late return (2 * 1500 = 3000 late fee)
        Instant twoDaysLate = end.atStartOfDay(ZoneOffset.UTC).plusHours(26).toInstant(); // 26h -> 2 late days
        mockMvc.perform(post("/api/reservations/" + reservationId + "/settlement/calculate")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "actualReturnAt", twoDaysLate.toString(),
                                "finalizeSettlement", false
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.originalRentalAmount").value(12000.0))
                .andExpect(jsonPath("$.additionalChargesTotal").value(500.0))
                .andExpect(jsonPath("$.lateFeesTotal").value(3000.0))
                .andExpect(jsonPath("$.depositDeductedAmount").value(3000.0))
                .andExpect(jsonPath("$.finalRefundableAmount").value(7000.0))
                .andExpect(jsonPath("$.finalAdditionalAmountDue").value(0.0))
                .andExpect(jsonPath("$.lineItems", hasSize(2)));

        // 3. Repeated recalculation MUST NOT duplicate ADDITIONAL_CHARGE or LATE_FEE lines!
        mockMvc.perform(post("/api/reservations/" + reservationId + "/settlement/calculate")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "actualReturnAt", twoDaysLate.toString(),
                                "finalizeSettlement", false
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lateFeesTotal").value(3000.0))
                .andExpect(jsonPath("$.lineItems", hasSize(2)));

        // 4. Provider records manual damage deduction linked to return inspection (LKR 8500)
        //    Total deductions = 3000 late + 8500 damage = 11500 vs 10000 deposit ->
        //    depositDeducted = 10000, finalRefundable = 0, finalAdditionalAmountDue = 1500!
        mockMvc.perform(post("/api/reservations/" + reservationId + "/settlement/damage-deductions")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "rentalItemId", itemId.toString(),
                                "inspectionId", returnInspectionId.toString(),
                                "amount", 8500.00,
                                "reason", "Rainfly zipper torn on return inspection"
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.damageDeductionsTotal").value(8500.0))
                .andExpect(jsonPath("$.totalDeductions").value(11500.0))
                .andExpect(jsonPath("$.depositDeductedAmount").value(10000.0))
                .andExpect(jsonPath("$.finalRefundableAmount").value(0.0))
                .andExpect(jsonPath("$.finalAdditionalAmountDue").value(1500.0))
                .andExpect(jsonPath("$.lineItems", hasSize(3)));

        // 5. Finalize settlement -> locked against further modifications (409)
        mockMvc.perform(post("/api/reservations/" + reservationId + "/settlement/calculate")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "actualReturnAt", twoDaysLate.toString(),
                                "finalizeSettlement", true
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FINALIZED"))
                .andExpect(jsonPath("$.finalizedAt").isNotEmpty());

        mockMvc.perform(post("/api/reservations/" + reservationId + "/settlement/damage-deductions")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "amount", 500.00,
                                "reason", "Late extra charge"
                        ))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SETTLEMENT_CONFLICT"));

        // 6. Customer can view full final settlement & damage reason; unrelated users get 403
        mockMvc.perform(get("/api/reservations/" + reservationId + "/settlement")
                        .header(HttpHeaders.AUTHORIZATION, bearer(customer.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FINALIZED"))
                .andExpect(jsonPath("$.finalAdditionalAmountDue").value(1500.0))
                .andExpect(jsonPath("$.lineItems[?(@.lineType=='DAMAGE_DEDUCTION')].description")
                        .value(org.hamcrest.Matchers.contains("Rainfly zipper torn on return inspection")))
                .andExpect(jsonPath("$.lineItems[?(@.lineType=='DAMAGE_DEDUCTION')].inspectionId")
                        .value(org.hamcrest.Matchers.contains(returnInspectionId.toString())));

        for (String blocked : List.of(otherCustomer.token(), otherProvider.token())) {
            mockMvc.perform(get("/api/reservations/" + reservationId + "/settlement")
                            .header(HttpHeaders.AUTHORIZATION, bearer(blocked)))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("PRICING_ACCESS_DENIED"));
        }
    }

    private Map<String, Object> validRulePayload(UUID shopId) {
        Map<String, Object> payload = new LinkedHashMap<>();
        if (shopId != null) {
            payload.put("shopId", shopId.toString());
        }
        payload.put("ruleName", "Standard Studio Rule");
        payload.put("rentalRate", 5000.00);
        payload.put("rentalRateUnit", "DAILY");
        payload.put("minRentalDuration", 1);
        payload.put("advancePaymentType", "PERCENTAGE");
        payload.put("advancePaymentValue", 30.00);
        payload.put("refundableDeposit", 10000.00);
        payload.put("lateFeeAmount", 1500.00);
        payload.put("lateFeeUnit", "DAILY");
        payload.put("additionalChargeDescription", "Equipment cleaning & calibration fee");
        payload.put("additionalChargeAmount", 500.00);
        return payload;
    }

    private Long firstCategoryId() {
        return itemCategoryRepository.findAllByActiveTrueOrderByNameAsc().get(0).getId();
    }

    private void transitionReservation(String token, UUID reservationId, String targetStatus) throws Exception {
        mockMvc.perform(patch("/api/reservations/" + reservationId + "/status")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("targetStatus", targetStatus))))
                .andExpect(status().isOk());
    }

    private UUID createReservationAndTrack(
            String customerToken,
            UUID itemId,
            LocalDate start,
            LocalDate end
    ) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/reservations")
                        .header(HttpHeaders.AUTHORIZATION, bearer(customerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "items", List.of(Map.of("rentalItemId", itemId.toString(), "quantity", 1)),
                                "startDate", start.toString(),
                                "endDate", end.toString()
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        UUID id = UUID.fromString(
                objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asText());
        createdReservationIds.add(id);
        return id;
    }

    private UUID createAndPublishShopItem(
            String token,
            UUID shopId,
            Long categoryId,
            String name,
            BigDecimal rate,
            BigDecimal deposit,
            int quantity
    ) throws Exception {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("ownerType", "SHOP");
        payload.put("shopId", shopId.toString());
        payload.put("categoryId", categoryId);
        payload.put("name", name);
        payload.put("description", "Rental equipment.");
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
        payload.put("description", "Equipment rental shop.");
        payload.put("contactPhone", "+94 11 234 5678");
        payload.put("contactEmail", "shop@lendivo.lk");
        payload.put("rentalTerms", "Valid NIC required.");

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

        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(
                     "UPDATE provider_profiles SET verification_status = 'APPROVED' "
                             + "WHERE user_id = ? AND provider_type = 'SHOP_OWNER'")) {
            ps.setObject(1, account.userId());
            assertThat(ps.executeUpdate()).isEqualTo(1);
        }
        return account;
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
