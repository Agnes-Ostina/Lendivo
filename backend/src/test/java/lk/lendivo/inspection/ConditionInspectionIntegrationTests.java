package lk.lendivo.inspection;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.startsWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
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
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.sql.DataSource;
import lk.lendivo.catalogue.domain.ConditionRecordType;
import lk.lendivo.catalogue.repository.ItemCategoryRepository;
import lk.lendivo.catalogue.repository.RentalItemConditionRepository;
import lk.lendivo.catalogue.repository.RentalItemRepository;
import lk.lendivo.identity.domain.Role;
import lk.lendivo.identity.domain.RoleCode;
import lk.lendivo.identity.domain.User;
import lk.lendivo.identity.repository.RoleRepository;
import lk.lendivo.identity.repository.UserRepository;
import lk.lendivo.inspection.repository.ConditionInspectionRepository;
import lk.lendivo.inspection.repository.InspectionEvidenceRepository;
import lk.lendivo.reservation.repository.ReservationRepository;
import lk.lendivo.shop.repository.ShopLocationRepository;
import lk.lendivo.shop.repository.ShopRepository;
import lk.lendivo.storage.ObjectStorageService;
import lk.lendivo.storage.StorageException;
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
class ConditionInspectionIntegrationTests {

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
    private ConditionInspectionRepository inspectionRepository;

    @Autowired
    private InspectionEvidenceRepository evidenceRepository;

    @Autowired
    private ReservationRepository reservationRepository;

    @Autowired
    private RentalItemRepository rentalItemRepository;

    @Autowired
    private RentalItemConditionRepository rentalItemConditionRepository;

    @Autowired
    private ItemCategoryRepository itemCategoryRepository;

    @Autowired
    private ShopRepository shopRepository;

    @Autowired
    private ShopLocationRepository shopLocationRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private Flyway flyway;

    @Autowired
    private DataSource dataSource;

    @MockitoBean
    private ObjectStorageService objectStorageService;

    private final List<UUID> createdInspectionIds = new ArrayList<>();
    private final List<UUID> createdReservationIds = new ArrayList<>();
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
    void flywayV6MigrationAppliesCleanlyAlongsideV1ToV5InIsolatedSchema() throws Exception {
        MigrationInfo[] applied = flyway.info().applied();
        assertThat(applied)
                .anySatisfy(info -> {
                    assertThat(info.getVersion().getVersion()).isEqualTo("6");
                    assertThat(info.getScript()).isEqualTo("V6__create_condition_inspections.sql");
                    assertThat(info.getState()).isEqualTo(MigrationState.SUCCESS);
                });

        String isolatedSchema = "insp_v6_" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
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

            assertThat(result.migrationsExecuted).isGreaterThanOrEqualTo(6);

            try (Connection conn = dataSource.getConnection();
                 PreparedStatement ps = conn.prepareStatement(
                         "SELECT table_name FROM information_schema.tables "
                                 + "WHERE table_schema = ? "
                                 + "AND table_name IN ('condition_inspections', 'inspection_evidence', 'inspection_acknowledgements')")) {
                ps.setString(1, isolatedSchema);
                List<String> found = new ArrayList<>();
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        found.add(rs.getString(1));
                    }
                }
                assertThat(found).containsExactlyInAnyOrder(
                        "condition_inspections",
                        "inspection_evidence",
                        "inspection_acknowledgements"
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
    void supportsFullPickupAndReturnInspectionLifecycleEvidenceBaselineComparisonAndAcknowledgements() throws Exception {
        Long categoryId = firstCategoryId();
        TestAccount shopOwner = createApprovedShopOwner("Insp Owner");
        UUID shopId = createShopAndTrack(shopOwner.token(), "Colombo Lens Rentals");
        UUID itemId = createAndPublishShopItemWithBaseline(shopOwner.token(), shopId, categoryId);
        UUID unrelatedItemId = createAndPublishShopItemWithBaseline(shopOwner.token(), shopId, categoryId);

        TestAccount customer = registerAndLogin("Insp Customer", "CUSTOMER");
        UUID reservationId = createReservationAndTrack(customer.token(), itemId);

        // 1. Reject creating pickup inspection for an item NOT on this reservation
        mockMvc.perform(post("/api/reservations/" + reservationId + "/inspections/pickup")
                        .header(HttpHeaders.AUTHORIZATION, bearer(shopOwner.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "rentalItemId", unrelatedItemId.toString(),
                                "observedCondition", "Clean"
                        ))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        // 2. Reject creating return inspection BEFORE item is RENTED
        mockMvc.perform(post("/api/reservations/" + reservationId + "/inspections/return")
                        .header(HttpHeaders.AUTHORIZATION, bearer(shopOwner.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("rentalItemId", itemId.toString()))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_INSPECTION_TRANSITION"));

        // 3. Create PICKUP inspection (empty -> starts NOT_STARTED)
        MvcResult pickupCreateRes = mockMvc.perform(post("/api/reservations/" + reservationId + "/inspections/pickup")
                        .header(HttpHeaders.AUTHORIZATION, bearer(shopOwner.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("rentalItemId", itemId.toString()))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.inspectionType").value("PICKUP"))
                .andExpect(jsonPath("$.status").value("NOT_STARTED"))
                .andExpect(jsonPath("$.baselineCondition.preExistingDamage").value("Minor scratch near tripod mount."))
                .andExpect(jsonPath("$.baselineCondition.photos", hasSize(1)))
                .andReturn();
        UUID pickupId = UUID.fromString(
                objectMapper.readTree(pickupCreateRes.getResponse().getContentAsString()).get("id").asText());
        createdInspectionIds.add(pickupId);

        // 4. Duplicate PICKUP inspection rejected -> 409 DUPLICATE_INSPECTION
        mockMvc.perform(post("/api/reservations/" + reservationId + "/inspections/pickup")
                        .header(HttpHeaders.AUTHORIZATION, bearer(shopOwner.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("rentalItemId", itemId.toString()))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_INSPECTION"));

        // 5. Completing NOT_STARTED inspection rejected -> 409
        mockMvc.perform(post("/api/reservations/" + reservationId + "/inspections/" + pickupId + "/complete")
                        .header(HttpHeaders.AUTHORIZATION, bearer(shopOwner.token())))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_INSPECTION_TRANSITION"));

        // 6. Update pickup details -> transitions NOT_STARTED -> IN_PROGRESS
        mockMvc.perform(put("/api/reservations/" + reservationId + "/inspections/" + pickupId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(shopOwner.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "observedCondition", "Good working order at handover.",
                                "conditionNotes", "Battery charged 100%, lens clean.",
                                "missingAccessories", "None",
                                "remarks", "Handed over with hard case."
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"))
                .andExpect(jsonPath("$.observedCondition").value("Good working order at handover."));

        // 7. Missing evidence: completing with 0 photos rejected -> 400 VALIDATION_ERROR
        mockMvc.perform(post("/api/reservations/" + reservationId + "/inspections/" + pickupId + "/complete")
                        .header(HttpHeaders.AUTHORIZATION, bearer(shopOwner.token())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors.evidence").isNotEmpty());

        // 8. Upload pickup evidence (provider uploads PNG + customer uploads JPEG)
        MockMultipartFile providerPng = new MockMultipartFile(
                "files", "../../unsafe/pickup-front.png", "image/png", VALID_PNG_BYTES);
        mockMvc.perform(multipart("/api/reservations/" + reservationId + "/inspections/" + pickupId + "/evidence")
                        .file(providerPng)
                        .param("caption", "Front body at handover")
                        .header(HttpHeaders.AUTHORIZATION, bearer(shopOwner.token())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].originalFilename").value("pickup-front.png"))
                .andExpect(jsonPath("$[0].caption").value("Front body at handover"))
                .andExpect(jsonPath("$[0].accessUrl",
                        startsWith("https://silo.local.test/presigned/inspections/" + reservationId + "/" + pickupId + "/")));

        MockMultipartFile customerJpg = new MockMultipartFile(
                "files", "customer-check.jpg", "image/jpeg", VALID_JPEG_BYTES);
        mockMvc.perform(multipart("/api/reservations/" + reservationId + "/inspections/" + pickupId + "/evidence")
                        .file(customerJpg)
                        .header(HttpHeaders.AUTHORIZATION, bearer(customer.token())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$[0].uploadedByName").value("Insp Customer"));

        verify(objectStorageService, atLeastOnce()).putObject(anyString(), any(byte[].class), eq("image/png"));
        verify(objectStorageService, atLeastOnce()).putObject(anyString(), any(byte[].class), eq("image/jpeg"));

        // 9. Cannot acknowledge before completion -> 409
        mockMvc.perform(post("/api/reservations/" + reservationId + "/inspections/" + pickupId + "/acknowledge/customer")
                        .header(HttpHeaders.AUTHORIZATION, bearer(customer.token())))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_INSPECTION_TRANSITION"));

        // 10. Complete PICKUP inspection -> COMPLETED
        mockMvc.perform(post("/api/reservations/" + reservationId + "/inspections/" + pickupId + "/complete")
                        .header(HttpHeaders.AUTHORIZATION, bearer(shopOwner.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.completedAt").isNotEmpty())
                .andExpect(jsonPath("$.evidence", hasSize(2)));

        // Cannot edit or upload evidence after COMPLETED -> 409
        mockMvc.perform(put("/api/reservations/" + reservationId + "/inspections/" + pickupId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(shopOwner.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("observedCondition", "Tampered"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_INSPECTION_TRANSITION"));

        // 11. Separate Customer & Provider Acknowledgements + duplicate & wrong-party rejection
        mockMvc.perform(post("/api/reservations/" + reservationId + "/inspections/" + pickupId + "/acknowledge/customer")
                        .header(HttpHeaders.AUTHORIZATION, bearer(shopOwner.token())))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("INSPECTION_ACCESS_DENIED"));

        mockMvc.perform(post("/api/reservations/" + reservationId + "/inspections/" + pickupId + "/acknowledge/provider")
                        .header(HttpHeaders.AUTHORIZATION, bearer(customer.token())))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("INSPECTION_ACCESS_DENIED"));

        mockMvc.perform(post("/api/reservations/" + reservationId + "/inspections/" + pickupId + "/acknowledge/customer")
                        .header(HttpHeaders.AUTHORIZATION, bearer(customer.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("note", "Condition matches photos"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.customerAcknowledgement.party").value("CUSTOMER"))
                .andExpect(jsonPath("$.customerAcknowledgement.note").value("Condition matches photos"))
                .andExpect(jsonPath("$.providerAcknowledgement").doesNotExist());

        // Duplicate customer acknowledgement rejected -> 409
        mockMvc.perform(post("/api/reservations/" + reservationId + "/inspections/" + pickupId + "/acknowledge/customer")
                        .header(HttpHeaders.AUTHORIZATION, bearer(customer.token())))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_ACKNOWLEDGEMENT"));

        mockMvc.perform(post("/api/reservations/" + reservationId + "/inspections/" + pickupId + "/acknowledge/provider")
                        .header(HttpHeaders.AUTHORIZATION, bearer(shopOwner.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("note", "Handover confirmed"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.customerAcknowledgement.party").value("CUSTOMER"))
                .andExpect(jsonPath("$.providerAcknowledgement.party").value("PROVIDER"));

        // 12. Advance reservation to ADVANCE_PAID -> RENTED -> RETURNED, then create separate RETURN inspection
        transitionReservation(shopOwner.token(), reservationId, "ADVANCE_PAID");
        transitionReservation(shopOwner.token(), reservationId, "RENTED");
        transitionReservation(shopOwner.token(), reservationId, "RETURNED");

        MvcResult returnCreateRes = mockMvc.perform(post("/api/reservations/" + reservationId + "/inspections/return")
                        .header(HttpHeaders.AUTHORIZATION, bearer(shopOwner.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "rentalItemId", itemId.toString(),
                                "observedCondition", "Returned clean with minor dust.",
                                "missingAccessories", "Lens hood missing"
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.inspectionType").value("RETURN"))
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"))
                .andReturn();
        UUID returnId = UUID.fromString(
                objectMapper.readTree(returnCreateRes.getResponse().getContentAsString()).get("id").asText());
        createdInspectionIds.add(returnId);

        // Upload return photo, complete, and acknowledge
        MockMultipartFile returnPng = new MockMultipartFile("files", "return-check.png", "image/png", VALID_PNG_BYTES);
        mockMvc.perform(multipart("/api/reservations/" + reservationId + "/inspections/" + returnId + "/evidence")
                        .file(returnPng)
                        .header(HttpHeaders.AUTHORIZATION, bearer(shopOwner.token())))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/reservations/" + reservationId + "/inspections/" + returnId + "/complete")
                        .header(HttpHeaders.AUTHORIZATION, bearer(shopOwner.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"));

        // Verify PICKUP and RETURN remain separate records AND original baseline condition was never overwritten
        mockMvc.perform(get("/api/reservations/" + reservationId + "/inspections/pickup")
                        .header(HttpHeaders.AUTHORIZATION, bearer(customer.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(pickupId.toString()));

        mockMvc.perform(get("/api/reservations/" + reservationId + "/inspections/return")
                        .header(HttpHeaders.AUTHORIZATION, bearer(customer.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(returnId.toString()));

        var originalBaseline = rentalItemConditionRepository
                .findByRentalItemIdAndRecordType(itemId, ConditionRecordType.BASELINE)
                .orElseThrow();
        assertThat(originalBaseline.getPreExistingDamage()).isEqualTo("Minor scratch near tripod mount.");
        assertThat(originalBaseline.getMissingAccessories()).isEqualTo("No neck strap.");
    }

    @Test
    void enforcesStrictAccessControlEvidenceValidationAndStorageFailureHandling() throws Exception {
        Long categoryId = firstCategoryId();
        TestAccount providerA = createApprovedShopOwner("Provider A");
        TestAccount providerB = createApprovedShopOwner("Provider B");
        UUID shopA = createShopAndTrack(providerA.token(), "Provider A Shop");
        UUID itemA = createAndPublishShopItemWithBaseline(providerA.token(), shopA, categoryId);

        TestAccount customerA = registerAndLogin("Customer A", "CUSTOMER");
        TestAccount customerB = registerAndLogin("Customer B", "CUSTOMER");
        TestAccount admin = createAdminAndLogin();

        UUID reservationId = createReservationAndTrack(customerA.token(), itemA);

        // Customer A cannot create an inspection -> 403
        mockMvc.perform(post("/api/reservations/" + reservationId + "/inspections/pickup")
                        .header(HttpHeaders.AUTHORIZATION, bearer(customerA.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("rentalItemId", itemA.toString()))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("INSPECTION_ACCESS_DENIED"));

        MvcResult createRes = mockMvc.perform(post("/api/reservations/" + reservationId + "/inspections/pickup")
                        .header(HttpHeaders.AUTHORIZATION, bearer(providerA.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "rentalItemId", itemA.toString(),
                                "observedCondition", "Good"
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        UUID inspectionId = UUID.fromString(
                objectMapper.readTree(createRes.getResponse().getContentAsString()).get("id").asText());
        createdInspectionIds.add(inspectionId);

        // 1. Unauthenticated -> 401
        mockMvc.perform(get("/api/reservations/" + reservationId + "/inspections/" + inspectionId))
                .andExpect(status().isUnauthorized());

        // 2. Unrelated customer & unrelated provider blocked on inspection AND evidence -> 403
        for (String unauthorizedToken : List.of(customerB.token(), providerB.token())) {
            mockMvc.perform(get("/api/reservations/" + reservationId + "/inspections/" + inspectionId)
                            .header(HttpHeaders.AUTHORIZATION, bearer(unauthorizedToken)))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("INSPECTION_ACCESS_DENIED"));

            mockMvc.perform(get("/api/reservations/" + reservationId + "/inspections/" + inspectionId + "/evidence")
                            .header(HttpHeaders.AUTHORIZATION, bearer(unauthorizedToken)))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("INSPECTION_ACCESS_DENIED"));

            MockMultipartFile rogue = new MockMultipartFile("files", "rogue.png", "image/png", VALID_PNG_BYTES);
            mockMvc.perform(multipart("/api/reservations/" + reservationId + "/inspections/" + inspectionId + "/evidence")
                            .file(rogue)
                            .header(HttpHeaders.AUTHORIZATION, bearer(unauthorizedToken)))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("INSPECTION_ACCESS_DENIED"));
        }

        // 3. Authorized ADMIN can retrieve inspection and evidence -> 200
        mockMvc.perform(get("/api/reservations/" + reservationId + "/inspections/" + inspectionId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(inspectionId.toString()));

        mockMvc.perform(get("/api/reservations/" + reservationId + "/inspections/" + inspectionId + "/evidence")
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin.token())))
                .andExpect(status().isOk());

        // 4. Evidence validation: non-image MIME & spoofed PNG magic bytes rejected -> 400
        reset(objectStorageService);
        MockMultipartFile textFile = new MockMultipartFile("files", "notes.txt", "text/plain", "text".getBytes());
        mockMvc.perform(multipart("/api/reservations/" + reservationId + "/inspections/" + inspectionId + "/evidence")
                        .file(textFile)
                        .header(HttpHeaders.AUTHORIZATION, bearer(providerA.token())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        MockMultipartFile spoofedPng = new MockMultipartFile("files", "fake.png", "image/png", "not-png".getBytes());
        mockMvc.perform(multipart("/api/reservations/" + reservationId + "/inspections/" + inspectionId + "/evidence")
                        .file(spoofedPng)
                        .header(HttpHeaders.AUTHORIZATION, bearer(providerA.token())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        verify(objectStorageService, never()).putObject(anyString(), any(byte[].class), anyString());

        // 5. Silo upload failure -> returns 502 STORAGE_ERROR and persists zero broken evidence rows
        doThrow(new StorageException("Silo unreachable"))
                .when(objectStorageService)
                .putObject(anyString(), any(byte[].class), anyString());

        MockMultipartFile validPng = new MockMultipartFile("files", "photo.png", "image/png", VALID_PNG_BYTES);
        mockMvc.perform(multipart("/api/reservations/" + reservationId + "/inspections/" + inspectionId + "/evidence")
                        .file(validPng)
                        .header(HttpHeaders.AUTHORIZATION, bearer(providerA.token())))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.code").value("STORAGE_ERROR"));
        assertThat(evidenceRepository.countByInspectionId(inspectionId)).isZero();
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

    private UUID createReservationAndTrack(String customerToken, UUID itemId) throws Exception {
        LocalDate start = LocalDate.now().plusDays(5);
        LocalDate end = LocalDate.now().plusDays(8);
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

    private UUID createAndPublishShopItemWithBaseline(String token, UUID shopId, Long categoryId) throws Exception {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("ownerType", "SHOP");
        payload.put("shopId", shopId.toString());
        payload.put("categoryId", categoryId);
        payload.put("name", "Sony FX3 Cinema Camera");
        payload.put("description", "Cinema camera kit.");
        payload.put("rentalRate", new BigDecimal("9000.00"));
        payload.put("rentalRateUnit", "DAILY");
        payload.put("refundableDeposit", new BigDecimal("25000.00"));
        payload.put("totalQuantity", 2);
        payload.put("condition", Map.of(
                "preExistingDamage", "Minor scratch near tripod mount.",
                "wearAndTear", "Light grip wear.",
                "missingAccessories", "No neck strap.",
                "specialNotes", "Keep sensor capped."
        ));

        MvcResult res = mockMvc.perform(post("/api/catalogue/items")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(payload)))
                .andExpect(status().isCreated())
                .andReturn();
        UUID id = UUID.fromString(
                objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asText());
        createdItemIds.add(id);

        MockMultipartFile baselinePhoto = new MockMultipartFile("files", "catalog.png", "image/png", VALID_PNG_BYTES);
        mockMvc.perform(multipart("/api/catalogue/items/" + id + "/images")
                        .file(baselinePhoto)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isCreated());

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
