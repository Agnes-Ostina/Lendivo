package lk.lendivo.reservation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.startsWith;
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
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import javax.sql.DataSource;
import lk.lendivo.catalogue.repository.ItemCategoryRepository;
import lk.lendivo.catalogue.repository.RentalItemRepository;
import lk.lendivo.identity.domain.RoleCode;
import lk.lendivo.identity.repository.UserRepository;
import lk.lendivo.identity.security.AuthenticatedUserPrincipal;
import lk.lendivo.reservation.domain.ReservationStatus;
import lk.lendivo.reservation.exception.InsufficientAvailabilityException;
import lk.lendivo.reservation.repository.ReservationItemRepository;
import lk.lendivo.reservation.repository.ReservationRepository;
import lk.lendivo.reservation.service.ReservationService;
import lk.lendivo.reservation.web.dto.CreateReservationItemRequest;
import lk.lendivo.reservation.web.dto.CreateReservationRequest;
import lk.lendivo.reservation.web.dto.ReservationDetailResponse;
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
class RentalReservationIntegrationTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ReservationService reservationService;

    @Autowired
    private ReservationRepository reservationRepository;

    @Autowired
    private ReservationItemRepository reservationItemRepository;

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

    private final List<UUID> createdReservationIds = Collections.synchronizedList(new ArrayList<>());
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
        if (!createdReservationIds.isEmpty()) {
            reservationRepository.deleteAllById(createdReservationIds);
            createdReservationIds.clear();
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
    void flywayV5MigrationAppliesCleanlyAlongsideV1ToV4InIsolatedSchema() throws Exception {
        MigrationInfo[] applied = flyway.info().applied();
        assertThat(applied)
                .anySatisfy(info -> {
                    assertThat(info.getVersion().getVersion()).isEqualTo("5");
                    assertThat(info.getScript()).isEqualTo("V5__create_reservations.sql");
                    assertThat(info.getState()).isEqualTo(MigrationState.SUCCESS);
                });

        String isolatedSchema = "res_v5_" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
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

            assertThat(result.migrationsExecuted).isGreaterThanOrEqualTo(5);

            try (Connection conn = dataSource.getConnection();
                 PreparedStatement ps = conn.prepareStatement(
                         "SELECT table_name FROM information_schema.tables "
                                 + "WHERE table_schema = ? "
                                 + "AND table_name IN ('reservations', 'reservation_items', 'reservation_status_history')")) {
                ps.setString(1, isolatedSchema);
                List<String> found = new ArrayList<>();
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        found.add(rs.getString(1));
                    }
                }
                assertThat(found).containsExactlyInAnyOrder(
                        "reservations",
                        "reservation_items",
                        "reservation_status_history"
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
    void availabilityCalculatesOverlapsAdjacentRangesPartialStockCancellationsAndValidation() throws Exception {
        Long categoryId = firstCategoryId();
        TestAccount shopOwner = createApprovedShopOwner("Avail Owner");
        UUID shopId = createShopAndTrack(shopOwner.token(), "Avail Camera Shop");
        UUID itemId = createAndPublishShopItem(
                shopOwner.token(), shopId, categoryId, "Canon R6", new BigDecimal("5000.00"), new BigDecimal("15000.00"), 3);
        UUID draftItemId = createShopDraftItem(
                shopOwner.token(), shopId, categoryId, "Draft Lens", new BigDecimal("2000.00"), new BigDecimal("5000.00"), 2);

        TestAccount customer1 = registerAndLogin("Customer One", "CUSTOMER");
        TestAccount customer2 = registerAndLogin("Customer Two", "CUSTOMER");

        LocalDate d10 = LocalDate.now().plusDays(10);
        LocalDate d13 = LocalDate.now().plusDays(13);
        LocalDate d15 = LocalDate.now().plusDays(15);
        LocalDate d20 = LocalDate.now().plusDays(20);
        LocalDate d23 = LocalDate.now().plusDays(23);

        // 1. Full availability (public endpoint, no auth required)
        mockMvc.perform(get("/api/rental-items/" + itemId + "/availability")
                        .param("startDate", d10.toString())
                        .param("endDate", d13.toString())
                        .param("quantity", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalQuantity").value(3))
                .andExpect(jsonPath("$.reservedQuantity").value(0))
                .andExpect(jsonPath("$.availableQuantity").value(3))
                .andExpect(jsonPath("$.available").value(true))
                .andExpect(jsonPath("$.rentalDays").value(3))
                .andExpect(jsonPath("$.estimatedRentalAmount").value(30000.0))
                .andExpect(jsonPath("$.estimatedDepositAmount").value(30000.0))
                .andExpect(jsonPath("$.estimatedTotalAmount").value(60000.0));

        // 2. Reserve 2 units for [d10, d13) -> overlapping [d10, d13) now has only 1 available
        UUID res1 = createReservationAndTrack(customer1.token(), List.of(Map.of("rentalItemId", itemId.toString(), "quantity", 2)), d10, d13);

        mockMvc.perform(get("/api/rental-items/" + itemId + "/availability")
                        .param("startDate", d10.plusDays(1).toString())
                        .param("endDate", d15.toString())
                        .param("quantity", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reservedQuantity").value(2))
                .andExpect(jsonPath("$.availableQuantity").value(1))
                .andExpect(jsonPath("$.available").value(true));

        mockMvc.perform(get("/api/rental-items/" + itemId + "/availability")
                        .param("startDate", d10.plusDays(1).toString())
                        .param("endDate", d15.toString())
                        .param("quantity", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.availableQuantity").value(1))
                .andExpect(jsonPath("$.available").value(false));

        // 3. Reserve final 1 unit -> zero remaining availability for [d10, d13)
        createReservationAndTrack(customer2.token(), List.of(Map.of("rentalItemId", itemId.toString(), "quantity", 1)), d10, d13);

        mockMvc.perform(get("/api/rental-items/" + itemId + "/availability")
                        .param("startDate", d10.toString())
                        .param("endDate", d13.toString())
                        .param("quantity", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reservedQuantity").value(3))
                .andExpect(jsonPath("$.availableQuantity").value(0))
                .andExpect(jsonPath("$.available").value(false));

        // 4. Adjacent range [d13, d15) does NOT overlap [d10, d13) -> full 3 units available!
        mockMvc.perform(get("/api/rental-items/" + itemId + "/availability")
                        .param("startDate", d13.toString())
                        .param("endDate", d15.toString())
                        .param("quantity", "3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reservedQuantity").value(0))
                .andExpect(jsonPath("$.availableQuantity").value(3))
                .andExpect(jsonPath("$.available").value(true));

        // 5. Non-overlapping range [d20, d23) -> full 3 units available
        mockMvc.perform(get("/api/rental-items/" + itemId + "/availability")
                        .param("startDate", d20.toString())
                        .param("endDate", d23.toString())
                        .param("quantity", "3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.availableQuantity").value(3))
                .andExpect(jsonPath("$.available").value(true));

        // 6. Cancelling res1 (2 units) immediately restores availability to 2
        mockMvc.perform(post("/api/reservations/" + res1 + "/cancel")
                        .header(HttpHeaders.AUTHORIZATION, bearer(customer1.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("reason", "Change of plans"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        mockMvc.perform(get("/api/rental-items/" + itemId + "/availability")
                        .param("startDate", d10.toString())
                        .param("endDate", d13.toString())
                        .param("quantity", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reservedQuantity").value(1))
                .andExpect(jsonPath("$.availableQuantity").value(2))
                .andExpect(jsonPath("$.available").value(true));

        // 7. Invalid dates, invalid quantity, and unpublished item
        mockMvc.perform(get("/api/rental-items/" + itemId + "/availability")
                        .param("startDate", LocalDate.now().minusDays(1).toString())
                        .param("endDate", d10.toString()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        mockMvc.perform(get("/api/rental-items/" + itemId + "/availability")
                        .param("startDate", d13.toString())
                        .param("endDate", d13.toString()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        mockMvc.perform(get("/api/rental-items/" + itemId + "/availability")
                        .param("startDate", d10.toString())
                        .param("endDate", d13.toString())
                        .param("quantity", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        mockMvc.perform(get("/api/rental-items/" + draftItemId + "/availability")
                        .param("startDate", d10.toString())
                        .param("endDate", d13.toString()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("MARKETPLACE_ITEM_NOT_FOUND"));
    }

    @Test
    void reservationCreationSupportsMultiItemSnapshotsPricingAndRejectsInvalidOrUnauthorizedRequests() throws Exception {
        Long categoryId = firstCategoryId();
        TestAccount shopOwner = createApprovedShopOwner("Multi Owner");
        UUID shopId = createShopAndTrack(shopOwner.token(), "Multi Gear Shop");
        UUID itemA = createAndPublishShopItem(
                shopOwner.token(), shopId, categoryId, "Tripod Pro", new BigDecimal("1500.00"), new BigDecimal("3000.00"), 4);
        UUID itemB = createAndPublishShopItem(
                shopOwner.token(), shopId, categoryId, "LED Panel", new BigDecimal("2500.00"), new BigDecimal("5000.00"), 2);
        UUID draftItem = createShopDraftItem(
                shopOwner.token(), shopId, categoryId, "Hidden Draft", new BigDecimal("1000.00"), new BigDecimal("1000.00"), 2);

        TestAccount lender = createApprovedIndividualLender("Other Lender", "Kandy", "Kandy");
        UUID lenderItem = createAndPublishLenderItem(
                lender.token(), categoryId, "Camping Lantern", new BigDecimal("900.00"), new BigDecimal("1500.00"), 2);

        TestAccount customer = registerAndLogin("Booking Customer", "CUSTOMER");
        TestAccount otherCustomer = registerAndLogin("Other Customer", "CUSTOMER");

        LocalDate start = LocalDate.now().plusDays(15);
        LocalDate end = LocalDate.now().plusDays(17); // 2 days

        // 1. Unauthenticated -> 401
        mockMvc.perform(post("/api/reservations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "items", List.of(Map.of("rentalItemId", itemA.toString(), "quantity", 1)),
                                "startDate", start.toString(),
                                "endDate", end.toString()
                        ))))
                .andExpect(status().isUnauthorized());

        // 2. Non-customer (Shop Owner) cannot call customer booking endpoint -> 403
        mockMvc.perform(post("/api/reservations")
                        .header(HttpHeaders.AUTHORIZATION, bearer(shopOwner.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "items", List.of(Map.of("rentalItemId", itemA.toString(), "quantity", 1)),
                                "startDate", start.toString(),
                                "endDate", end.toString()
                        ))))
                .andExpect(status().isForbidden());

        // 3. Anti-IDOR: customer cannot spoof another customerId
        mockMvc.perform(post("/api/reservations")
                        .header(HttpHeaders.AUTHORIZATION, bearer(customer.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "customerId", otherCustomer.userId().toString(),
                                "items", List.of(Map.of("rentalItemId", itemA.toString(), "quantity", 1)),
                                "startDate", start.toString(),
                                "endDate", end.toString()
                        ))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("RESERVATION_ACCESS_DENIED"));

        // 4. Draft item & mixed-provider multi-item requests rejected -> 400
        mockMvc.perform(post("/api/reservations")
                        .header(HttpHeaders.AUTHORIZATION, bearer(customer.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "items", List.of(Map.of("rentalItemId", draftItem.toString(), "quantity", 1)),
                                "startDate", start.toString(),
                                "endDate", end.toString()
                        ))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        mockMvc.perform(post("/api/reservations")
                        .header(HttpHeaders.AUTHORIZATION, bearer(customer.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "items", List.of(
                                        Map.of("rentalItemId", itemA.toString(), "quantity", 1),
                                        Map.of("rentalItemId", lenderItem.toString(), "quantity", 1)
                                ),
                                "startDate", start.toString(),
                                "endDate", end.toString()
                        ))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        // 5. Insufficient inventory -> 409 INSUFFICIENT_AVAILABILITY
        mockMvc.perform(post("/api/reservations")
                        .header(HttpHeaders.AUTHORIZATION, bearer(customer.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "items", List.of(Map.of("rentalItemId", itemB.toString(), "quantity", 5)),
                                "startDate", start.toString(),
                                "endDate", end.toString()
                        ))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_AVAILABILITY"));

        // 6. Successful multi-item reservation from the same shop:
        //    itemA: 1500 * 2 days * 2 qty = 6000 rental, 3000 * 2 = 6000 deposit
        //    itemB: 2500 * 2 days * 1 qty = 5000 rental, 5000 * 1 = 5000 deposit
        //    totals: 11000 rental, 11000 deposit, 22000 grand total
        MvcResult createdRes = mockMvc.perform(post("/api/reservations")
                        .header(HttpHeaders.AUTHORIZATION, bearer(customer.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "items", List.of(
                                        Map.of("rentalItemId", itemA.toString(), "quantity", 2),
                                        Map.of("rentalItemId", itemB.toString(), "quantity", 1)
                                ),
                                "startDate", start.toString(),
                                "endDate", end.toString(),
                                "notes", "Morning pickup requested"
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.reservationReference", startsWith("LND-")))
                .andExpect(jsonPath("$.status").value("RESERVED"))
                .andExpect(jsonPath("$.rentalDays").value(2))
                .andExpect(jsonPath("$.totalRentalAmount").value(11000.0))
                .andExpect(jsonPath("$.totalDepositAmount").value(11000.0))
                .andExpect(jsonPath("$.grandTotalAmount").value(22000.0))
                .andExpect(jsonPath("$.items", hasSize(2)))
                .andExpect(jsonPath("$.statusHistory", hasSize(1)))
                .andExpect(jsonPath("$.statusHistory[0].newStatus").value("RESERVED"))
                .andReturn();

        UUID reservationId = UUID.fromString(
                objectMapper.readTree(createdRes.getResponse().getContentAsString()).get("id").asText());
        createdReservationIds.add(reservationId);

        // 7. Snapshot immutability: raising itemA price in catalogue does NOT change saved reservation price
        mockMvc.perform(put("/api/catalogue/items/" + itemA)
                        .header(HttpHeaders.AUTHORIZATION, bearer(shopOwner.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "categoryId", categoryId,
                                "name", "Tripod Pro Updated",
                                "description", "Updated description",
                                "rentalRate", 9999.00,
                                "rentalRateUnit", "DAILY",
                                "refundableDeposit", 9999.00,
                                "totalQuantity", 4
                        ))))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/reservations/" + reservationId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(customer.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalRentalAmount").value(11000.0))
                .andExpect(jsonPath("$.totalDepositAmount").value(11000.0));
    }

    @Test
    void concurrentReservationRequestsNeverOversellLimitedInventory() throws Exception {
        Long categoryId = firstCategoryId();
        TestAccount shopOwner = createApprovedShopOwner("Concurrency Owner");
        UUID shopId = createShopAndTrack(shopOwner.token(), "Concurrency Shop");
        // Strictly 2 units in inventory
        UUID limitedItem = createAndPublishShopItem(
                shopOwner.token(), shopId, categoryId, "Scarce Cinema Lens",
                new BigDecimal("8000.00"), new BigDecimal("20000.00"), 2);

        int threadCount = 6;
        List<TestAccount> customers = new ArrayList<>();
        for (int i = 0; i < threadCount; i++) {
            customers.add(registerAndLogin("Concurrent Customer " + i, "CUSTOMER"));
        }

        LocalDate start = LocalDate.now().plusDays(30);
        LocalDate end = LocalDate.now().plusDays(33);

        ExecutorService pool = Executors.newFixedThreadPool(threadCount);
        CountDownLatch ready = new CountDownLatch(threadCount);
        CountDownLatch startGate = new CountDownLatch(1);
        AtomicInteger succeeded = new AtomicInteger(0);
        AtomicInteger rejectedConflict = new AtomicInteger(0);
        List<Throwable> unexpectedErrors = Collections.synchronizedList(new ArrayList<>());

        List<Future<?>> futures = new ArrayList<>();
        for (int i = 0; i < threadCount; i++) {
            TestAccount cust = customers.get(i);
            futures.add(pool.submit(() -> {
                AuthenticatedUserPrincipal principal = new AuthenticatedUserPrincipal(
                        cust.userId(), cust.email(), Set.of(RoleCode.CUSTOMER));
                CreateReservationRequest req = new CreateReservationRequest(
                        List.of(new CreateReservationItemRequest(limitedItem, 1)),
                        start,
                        end,
                        "Concurrent attempt",
                        null
                );
                ready.countDown();
                try {
                    startGate.await(10, TimeUnit.SECONDS);
                    ReservationDetailResponse created = reservationService.createReservation(principal, req);
                    createdReservationIds.add(created.id());
                    succeeded.incrementAndGet();
                } catch (InsufficientAvailabilityException ex) {
                    rejectedConflict.incrementAndGet();
                } catch (Throwable ex) {
                    unexpectedErrors.add(ex);
                }
            }));
        }

        assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
        startGate.countDown();
        for (Future<?> f : futures) {
            f.get(30, TimeUnit.SECONDS);
        }
        pool.shutdownNow();

        assertThat(unexpectedErrors).isEmpty();
        assertThat(succeeded.get()).isEqualTo(2);
        assertThat(rejectedConflict.get()).isEqualTo(threadCount - 2);

        int reservedTotal = reservationItemRepository.sumReservedQuantityOverlapping(
                limitedItem, start, end, ReservationStatus.INVENTORY_CONSUMING_STATUSES);
        assertThat(reservedTotal).isEqualTo(2);
    }

    @Test
    void enforcesWorkflowStateMachineCancellationRulesHistoryAndOwnershipIsolation() throws Exception {
        Long categoryId = firstCategoryId();
        TestAccount lenderA = createApprovedIndividualLender("Workflow Lender A", "Colombo", "Colombo");
        TestAccount lenderB = createApprovedIndividualLender("Workflow Lender B", "Galle", "Galle");
        UUID itemA = createAndPublishLenderItem(
                lenderA.token(), categoryId, "DJI Gimbal", new BigDecimal("3500.00"), new BigDecimal("10000.00"), 1);

        TestAccount customerA = registerAndLogin("Workflow Customer A", "CUSTOMER");
        TestAccount customerB = registerAndLogin("Workflow Customer B", "CUSTOMER");

        LocalDate start = LocalDate.now().plusDays(40);
        LocalDate end = LocalDate.now().plusDays(43);

        UUID resId = createReservationAndTrack(
                customerA.token(),
                List.of(Map.of("rentalItemId", itemA.toString(), "quantity", 1)),
                start,
                end
        );

        // 1. Ownership isolation: Customer B & Provider B cannot view, cancel, or transition
        mockMvc.perform(get("/api/reservations/" + resId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(customerB.token())))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("RESERVATION_ACCESS_DENIED"));

        mockMvc.perform(post("/api/reservations/" + resId + "/cancel")
                        .header(HttpHeaders.AUTHORIZATION, bearer(customerB.token())))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("RESERVATION_ACCESS_DENIED"));

        mockMvc.perform(get("/api/reservations/" + resId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(lenderB.token())))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("RESERVATION_ACCESS_DENIED"));

        mockMvc.perform(patch("/api/reservations/" + resId + "/status")
                        .header(HttpHeaders.AUTHORIZATION, bearer(lenderB.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("targetStatus", "ADVANCE_PAID"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("RESERVATION_ACCESS_DENIED"));

        // Customer A cannot invoke operational status transitions -> 403 ACCESS_DENIED
        mockMvc.perform(patch("/api/reservations/" + resId + "/status")
                        .header(HttpHeaders.AUTHORIZATION, bearer(customerA.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("targetStatus", "ADVANCE_PAID"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));

        // 2. Lists respect ownership
        mockMvc.perform(get("/api/reservations/my")
                        .header(HttpHeaders.AUTHORIZATION, bearer(customerA.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].id").value(resId.toString()));

        mockMvc.perform(get("/api/provider/reservations")
                        .header(HttpHeaders.AUTHORIZATION, bearer(lenderA.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].id").value(resId.toString()));

        mockMvc.perform(get("/api/provider/reservations")
                        .header(HttpHeaders.AUTHORIZATION, bearer(lenderB.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));

        // 3. Invalid skipped transition: RESERVED -> RENTED rejected -> 409
        mockMvc.perform(patch("/api/reservations/" + resId + "/status")
                        .header(HttpHeaders.AUTHORIZATION, bearer(lenderA.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("targetStatus", "RENTED"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_RESERVATION_TRANSITION"));

        // 4. Valid transition chain: RESERVED -> ADVANCE_PAID -> RENTED
        mockMvc.perform(patch("/api/reservations/" + resId + "/status")
                        .header(HttpHeaders.AUTHORIZATION, bearer(lenderA.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "targetStatus", "ADVANCE_PAID",
                                "note", "Cash advance verified at counter"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ADVANCE_PAID"))
                .andExpect(jsonPath("$.nextOperationalStatus").value("RENTED"))
                .andExpect(jsonPath("$.cancellable").value(true));

        mockMvc.perform(patch("/api/reservations/" + resId + "/status")
                        .header(HttpHeaders.AUTHORIZATION, bearer(lenderA.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("targetStatus", "RENTED"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RENTED"))
                .andExpect(jsonPath("$.cancellable").value(false));

        // 5. Already RENTED reservation CANNOT be cancelled -> 409
        mockMvc.perform(post("/api/reservations/" + resId + "/cancel")
                        .header(HttpHeaders.AUTHORIZATION, bearer(customerA.token())))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_RESERVATION_TRANSITION"));

        // 6. Complete remaining workflow: RENTED -> RETURNED -> QUALITY_TEST -> FINAL_SETTLEMENT
        mockMvc.perform(patch("/api/reservations/" + resId + "/status")
                        .header(HttpHeaders.AUTHORIZATION, bearer(lenderA.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("targetStatus", "RETURNED"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RETURNED"));

        // Once RETURNED, inventory is released!
        mockMvc.perform(get("/api/rental-items/" + itemA + "/availability")
                        .param("startDate", start.toString())
                        .param("endDate", end.toString())
                        .param("quantity", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.availableQuantity").value(1))
                .andExpect(jsonPath("$.available").value(true));

        // Skipping QUALITY_TEST -> FINAL_SETTLEMENT rejected -> 409
        mockMvc.perform(patch("/api/reservations/" + resId + "/status")
                        .header(HttpHeaders.AUTHORIZATION, bearer(lenderA.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("targetStatus", "FINAL_SETTLEMENT"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_RESERVATION_TRANSITION"));

        mockMvc.perform(patch("/api/reservations/" + resId + "/status")
                        .header(HttpHeaders.AUTHORIZATION, bearer(lenderA.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("targetStatus", "QUALITY_TEST"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("QUALITY_TEST"));

        mockMvc.perform(patch("/api/reservations/" + resId + "/status")
                        .header(HttpHeaders.AUTHORIZATION, bearer(lenderA.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "targetStatus", "FINAL_SETTLEMENT",
                                "note", "All checks cleared"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FINAL_SETTLEMENT"))
                .andExpect(jsonPath("$.nextOperationalStatus").doesNotExist())
                .andExpect(jsonPath("$.statusHistory", hasSize(6)))
                .andExpect(jsonPath("$.statusHistory[0].newStatus").value("RESERVED"))
                .andExpect(jsonPath("$.statusHistory[1].newStatus").value("ADVANCE_PAID"))
                .andExpect(jsonPath("$.statusHistory[2].newStatus").value("RENTED"))
                .andExpect(jsonPath("$.statusHistory[3].newStatus").value("RETURNED"))
                .andExpect(jsonPath("$.statusHistory[4].newStatus").value("QUALITY_TEST"))
                .andExpect(jsonPath("$.statusHistory[5].newStatus").value("FINAL_SETTLEMENT"));
    }

    private Long firstCategoryId() {
        return itemCategoryRepository.findAllByActiveTrueOrderByNameAsc().get(0).getId();
    }

    private UUID createReservationAndTrack(
            String token,
            List<Map<String, Object>> items,
            LocalDate startDate,
            LocalDate endDate
    ) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/reservations")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "items", items,
                                "startDate", startDate.toString(),
                                "endDate", endDate.toString()
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        UUID id = UUID.fromString(
                objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText());
        createdReservationIds.add(id);
        return id;
    }

    private UUID createShopDraftItem(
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
        payload.put("description", "Rental equipment in excellent condition.");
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
            Long categoryId,
            String name,
            BigDecimal rate,
            BigDecimal deposit,
            int quantity
    ) throws Exception {
        UUID id = createShopDraftItem(token, shopId, categoryId, name, rate, deposit, quantity);
        mockMvc.perform(patch("/api/catalogue/items/" + id + "/publish")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk());
        return id;
    }

    private UUID createAndPublishLenderItem(
            String token,
            Long categoryId,
            String name,
            BigDecimal rate,
            BigDecimal deposit,
            int quantity
    ) throws Exception {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("ownerType", "INDIVIDUAL_LENDER");
        payload.put("categoryId", categoryId);
        payload.put("name", name);
        payload.put("description", "Personal gear ready for short-term rental.");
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
        payload.put("description", "Trusted local rental shop.");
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
