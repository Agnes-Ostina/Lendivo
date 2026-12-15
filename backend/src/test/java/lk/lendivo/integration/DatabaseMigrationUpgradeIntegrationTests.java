package lk.lendivo.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
class DatabaseMigrationUpgradeIntegrationTests {

    @Autowired
    private DataSource dataSource;

    @Test
    void cleanDatabaseMigrationV1ToV12CreatesAllTablesConstraintsAndSeedData() throws Exception {
        String schema = "p2_clean_" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        createSchema(schema);
        try {
            Flyway flyway = Flyway.configure()
                    .dataSource(dataSource)
                    .schemas(schema)
                    .locations("classpath:db/migration")
                    .load();

            var result = flyway.migrate();
            assertThat(result.migrationsExecuted).isEqualTo(12);
            assertThat(flyway.info().current().getVersion().getVersion()).isEqualTo("12");
            flyway.validate();

            Set<String> tables = listTables(schema);
            assertThat(tables).contains(
                    "users",
                    "roles",
                    "user_roles",
                    "provider_profiles",
                    "shops",
                    "shop_locations",
                    "item_categories",
                    "rental_items",
                    "rental_item_images",
                    "rental_item_conditions",
                    "reservations",
                    "reservation_items",
                    "reservation_status_history",
                    "condition_inspections",
                    "inspection_evidence",
                    "inspection_acknowledgements",
                    "provider_pricing_rules",
                    "reservation_charge_breakdowns",
                    "rental_settlements",
                    "settlement_line_items",
                    "provider_payment_settings",
                    "payment_transactions",
                    "payment_attempts",
                    "physical_payment_confirmations",
                    "payment_gateway_callbacks",
                    "relocation_submissions",
                    "relocation_submission_images",
                    "relocation_offers",
                    "relocation_review_decisions",
                    "relocation_status_history",
                    "admin_audit_logs",
                    "notifications"
            );

            // Seeded roles (5) and item categories (8)
            assertThat(countRows(schema, "roles")).isEqualTo(5);
            assertThat(countRows(schema, "item_categories")).isGreaterThanOrEqualTo(8);
        } finally {
            dropSchemaQuietly(schema);
        }
    }

    @Test
    void stagedUpgradeMigrationFromV5ToV12PreservesExistingUsersShopsItemsAndReservations() throws Exception {
        String schema = "p2_upgrade_" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        createSchema(schema);
        try {
            // 1. Migrate isolated disposable schema ONLY up to V5
            Flyway baselineFlyway = Flyway.configure()
                    .dataSource(dataSource)
                    .schemas(schema)
                    .locations("classpath:db/migration")
                    .target("5")
                    .load();
            var baselineResult = baselineFlyway.migrate();
            assertThat(baselineResult.migrationsExecuted).isEqualTo(5);
            assertThat(baselineFlyway.info().current().getVersion().getVersion()).isEqualTo("5");

            // 2. Seed realistic pre-upgrade records (users, provider, shop, item, reservation)
            UUID shopOwnerId = UUID.randomUUID();
            UUID customerId = UUID.randomUUID();
            UUID profileId = UUID.randomUUID();
            UUID shopId = UUID.randomUUID();
            UUID itemId = UUID.randomUUID();
            UUID reservationId = UUID.randomUUID();

            withSchemaConnection(schema, conn -> {
                long categoryId;
                try (Statement s = conn.createStatement();
                     ResultSet rs = s.executeQuery("SELECT id FROM item_categories ORDER BY id ASC LIMIT 1")) {
                    assertThat(rs.next()).isTrue();
                    categoryId = rs.getLong(1);
                }

                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO users (id, full_name, email, password_hash, account_status) VALUES (?, ?, ?, ?, 'ACTIVE')")) {
                    ps.setObject(1, shopOwnerId);
                    ps.setString(2, "Upgrade Shop Owner");
                    ps.setString(3, "upgrade-owner@lendivo.test");
                    ps.setString(4, "$2a$10$syntheticplaceholderhashforupgradeverification123456");
                    ps.executeUpdate();

                    ps.setObject(1, customerId);
                    ps.setString(2, "Upgrade Customer");
                    ps.setString(3, "upgrade-customer@lendivo.test");
                    ps.setString(4, "$2a$10$syntheticplaceholderhashforupgradeverification654321");
                    ps.executeUpdate();
                }

                try (PreparedStatement ps = conn.prepareStatement("""
                        INSERT INTO provider_profiles
                        (id, user_id, provider_type, display_name, contact_person_name, contact_email, contact_phone,
                         address_line, city, district, verification_status)
                        VALUES (?, ?, 'SHOP_OWNER', 'Upgrade Gear Hub', 'Upgrade Owner', 'owner@gear.test', '+94112223344',
                                '10 Main St', 'Colombo', 'Colombo', 'APPROVED')
                        """)) {
                    ps.setObject(1, profileId);
                    ps.setObject(2, shopOwnerId);
                    ps.executeUpdate();
                }

                try (PreparedStatement ps = conn.prepareStatement("""
                        INSERT INTO shops (id, provider_profile_id, name, contact_phone, status)
                        VALUES (?, ?, 'Upgrade Shop', '+94112223344', 'ACTIVE')
                        """)) {
                    ps.setObject(1, shopId);
                    ps.setObject(2, profileId);
                    ps.executeUpdate();
                }

                try (PreparedStatement ps = conn.prepareStatement("""
                        INSERT INTO rental_items
                        (id, owner_type, shop_id, category_id, name, description, rental_rate, rental_rate_unit,
                         refundable_deposit, total_quantity, listing_status)
                        VALUES (?, 'SHOP', ?, ?, 'Legacy Drill Kit', 'Pre-V6 item', 2500.00, 'DAILY', 5000.00, 2, 'PUBLISHED')
                        """)) {
                    ps.setObject(1, itemId);
                    ps.setObject(2, shopId);
                    ps.setLong(3, categoryId);
                    ps.executeUpdate();
                }

                try (PreparedStatement ps = conn.prepareStatement("""
                        INSERT INTO reservations
                        (id, reservation_reference, customer_id, provider_user_id, provider_type, shop_id,
                         provider_profile_id, status, start_date, end_date, rental_days,
                         total_rental_amount, total_deposit_amount)
                        VALUES (?, 'LDV-UPG-0001', ?, ?, 'SHOP', ?, ?, 'RESERVED',
                                CURRENT_DATE + 2, CURRENT_DATE + 4, 3, 7500.00, 5000.00)
                        """)) {
                    ps.setObject(1, reservationId);
                    ps.setObject(2, customerId);
                    ps.setObject(3, shopOwnerId);
                    ps.setObject(4, shopId);
                    ps.setObject(5, profileId);
                    ps.executeUpdate();
                }
            });

            // 3. Upgrade the populated schema through V6..V12
            Flyway upgradeFlyway = Flyway.configure()
                    .dataSource(dataSource)
                    .schemas(schema)
                    .locations("classpath:db/migration")
                    .load();
            var upgradeResult = upgradeFlyway.migrate();
            assertThat(upgradeResult.migrationsExecuted).isEqualTo(7);
            assertThat(upgradeFlyway.info().current().getVersion().getVersion()).isEqualTo("12");
            upgradeFlyway.validate();

            // 4. Verify all pre-upgrade rows survived intact AND new V10/V11 tables accept relational inserts
            assertThat(countRows(schema, "users")).isEqualTo(2);
            assertThat(countRows(schema, "provider_profiles")).isEqualTo(1);
            assertThat(countRows(schema, "shops")).isEqualTo(1);
            assertThat(countRows(schema, "rental_items")).isEqualTo(1);
            assertThat(countRows(schema, "reservations")).isEqualTo(1);

            withSchemaConnection(schema, conn -> {
                try (PreparedStatement ps = conn.prepareStatement("""
                        INSERT INTO notifications
                        (recipient_user_id, notification_type, channel, idempotency_key, title, message, delivery_status)
                        VALUES (?, 'RESERVATION_CREATED', 'IN_APP', 'UPG_CHECK_1', 'Upgrade OK', 'Post-upgrade row', 'DELIVERED')
                        """)) {
                    ps.setObject(1, customerId);
                    assertThat(ps.executeUpdate()).isEqualTo(1);
                }
            });
        } finally {
            dropSchemaQuietly(schema);
        }
    }

    @FunctionalInterface
    private interface SqlConnectionConsumer {
        void accept(Connection conn) throws Exception;
    }

    private void withSchemaConnection(String schema, SqlConnectionConsumer action) throws Exception {
        try (Connection conn = dataSource.getConnection()) {
            String previousSearchPath = currentSearchPath(conn);
            try (Statement s = conn.createStatement()) {
                s.execute("SET search_path TO " + schema);
            }
            try {
                action.accept(conn);
            } finally {
                // Restore session search_path before returning pooled connections to HikariCP.
                restoreSearchPath(conn, previousSearchPath);
            }
        }
    }

    private static String currentSearchPath(Connection conn) throws Exception {
        try (Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("SELECT current_setting('search_path')")) {
            return rs.next() ? rs.getString(1) : null;
        }
    }

    private static void restoreSearchPath(Connection conn, String previousSearchPath) throws Exception {
        if (previousSearchPath != null && !previousSearchPath.isBlank()) {
            try (PreparedStatement ps = conn.prepareStatement("SELECT set_config('search_path', ?, false)")) {
                ps.setString(1, previousSearchPath);
                ps.execute();
            }
        } else {
            try (Statement stmt = conn.createStatement()) {
                stmt.execute("RESET search_path");
            }
        }
    }

    private void createSchema(String schema) throws Exception {
        try (Connection conn = dataSource.getConnection(); Statement stmt = conn.createStatement()) {
            stmt.execute("CREATE SCHEMA " + schema);
        }
    }

    private void dropSchemaQuietly(String schema) {
        try (Connection conn = dataSource.getConnection(); Statement stmt = conn.createStatement()) {
            stmt.execute("DROP SCHEMA IF EXISTS " + schema + " CASCADE");
        } catch (Exception ignored) {
            // Disposable schema cleanup
        }
    }

    private Set<String> listTables(String schema) throws Exception {
        Set<String> tables = new HashSet<>();
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(
                     "SELECT table_name FROM information_schema.tables WHERE table_schema = ? AND table_type = 'BASE TABLE'")) {
            ps.setString(1, schema);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    tables.add(rs.getString(1));
                }
            }
        }
        return tables;
    }

    private long countRows(String schema, String tableName) throws Exception {
        try (Connection conn = dataSource.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("SELECT COUNT(*) FROM " + schema + "." + tableName)) {
            assertThat(rs.next()).isTrue();
            return rs.getLong(1);
        }
    }
}
