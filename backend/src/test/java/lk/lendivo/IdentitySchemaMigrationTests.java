package lk.lendivo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationInfo;
import org.flywaydb.core.api.MigrationState;
import org.flywaydb.core.api.output.MigrateResult;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
class IdentitySchemaMigrationTests {

    private static final List<String> EXPECTED_ROLES = List.of(
            "ADMIN",
            "CUSTOMER",
            "INDIVIDUAL_LENDER",
            "RELOCATION_SELLER",
            "SHOP_OWNER"
    );

    @Autowired
    private Flyway flyway;

    @Autowired
    private DataSource dataSource;

    @Test
    void productionIdentityMigrationIsAppliedAndRolesAreSeeded() throws Exception {
        MigrationInfo[] applied = flyway.info().applied();
        assertThat(applied)
                .anySatisfy(info -> {
                    assertThat(info.getVersion().getVersion()).isEqualTo("1");
                    assertThat(info.getScript()).isEqualTo("V1__create_identity_schema.sql");
                    assertThat(info.getState()).isEqualTo(MigrationState.SUCCESS);
                });

        try (Connection conn = dataSource.getConnection()) {
            String targetSchema = resolveFlywaySchema(conn);
            List<String> tables = queryTables(conn, targetSchema);
            assertThat(tables).contains("users", "roles", "user_roles");

            List<String> seededRoles = queryRoleCodes(conn, targetSchema);
            assertThat(seededRoles).containsExactlyInAnyOrderElementsOf(EXPECTED_ROLES);
        }
    }

    private String resolveFlywaySchema(Connection conn) throws SQLException {
        String defaultSchema = flyway.getConfiguration().getDefaultSchema();
        if (defaultSchema != null && !defaultSchema.isBlank()) {
            return defaultSchema;
        }
        String[] schemas = flyway.getConfiguration().getSchemas();
        if (schemas != null && schemas.length > 0 && schemas[0] != null && !schemas[0].isBlank()) {
            return schemas[0];
        }
        String connectionSchema = conn.getSchema();
        return (connectionSchema != null && !connectionSchema.isBlank()) ? connectionSchema : "public";
    }

    @Test
    void identityMigrationSchemaConstraintsAndSeedDataWorkInIsolatedSchema() throws Exception {
        String isolatedSchema = "identity_test_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);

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

            assertThat(result.migrationsExecuted).isGreaterThanOrEqualTo(1);

            try (Connection conn = dataSource.getConnection()) {
                // 1. Verify all three tables exist
                List<String> tables = queryTables(conn, isolatedSchema);
                assertThat(tables).contains("users", "roles", "user_roles");

                // 2. Verify required columns and data types
                Map<String, String> userColumns = queryColumns(conn, isolatedSchema, "users");
                assertThat(userColumns).containsKeys(
                        "id",
                        "full_name",
                        "email",
                        "password_hash",
                        "phone_number",
                        "account_status",
                        "created_at",
                        "updated_at"
                );
                assertThat(userColumns.get("id")).isEqualTo("uuid");
                assertThat(userColumns.get("created_at")).isEqualTo("timestamp with time zone");
                assertThat(userColumns.get("updated_at")).isEqualTo("timestamp with time zone");

                Map<String, String> roleColumns = queryColumns(conn, isolatedSchema, "roles");
                assertThat(roleColumns).containsKeys("id", "role_code", "created_at");
                assertThat(roleColumns.get("created_at")).isEqualTo("timestamp with time zone");

                Map<String, String> userRoleColumns = queryColumns(conn, isolatedSchema, "user_roles");
                assertThat(userRoleColumns).containsKeys("user_id", "role_id");
                assertThat(userRoleColumns.get("user_id")).isEqualTo("uuid");

                // 3. Verify primary keys
                assertThat(queryPrimaryKeyColumns(conn, isolatedSchema, "users"))
                        .containsExactly("id");
                assertThat(queryPrimaryKeyColumns(conn, isolatedSchema, "roles"))
                        .containsExactly("id");
                assertThat(queryPrimaryKeyColumns(conn, isolatedSchema, "user_roles"))
                        .containsExactly("user_id", "role_id");

                // 4. Verify exact 5 seeded roles and zero sample users/assignments
                assertThat(queryRoleCodes(conn, isolatedSchema))
                        .containsExactlyInAnyOrderElementsOf(EXPECTED_ROLES);
                assertThat(queryCount(conn, isolatedSchema, "users")).isZero();
                assertThat(queryCount(conn, isolatedSchema, "user_roles")).isZero();

                // 5. Insert a valid user and verify defaults (UUID, account_status, timestamps)
                UUID userId;
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO " + isolatedSchema + ".users (full_name, email, password_hash) "
                                + "VALUES (?, ?, ?) RETURNING id, account_status, created_at, updated_at")) {
                    ps.setString(1, "Test User");
                    ps.setString(2, "Alice@Example.com");
                    ps.setString(3, "$2a$10$syntheticPlaceholderHashValueForSchemaTestOnly");
                    try (ResultSet rs = ps.executeQuery()) {
                        assertThat(rs.next()).isTrue();
                        userId = (UUID) rs.getObject("id");
                        assertThat(userId).isNotNull();
                        assertThat(rs.getString("account_status")).isEqualTo("ACTIVE");
                        assertThat(rs.getObject("created_at")).isNotNull();
                        assertThat(rs.getObject("updated_at")).isNotNull();
                    }
                }

                // 6. Normalized email unique index rejects case and whitespace variants
                assertThatThrownBy(() -> insertUser(conn, isolatedSchema, "Duplicate Case", "  alice@EXAMPLE.com  "))
                        .isInstanceOf(SQLException.class)
                        .extracting(e -> ((SQLException) e).getSQLState())
                        .isEqualTo("23505");

                // 7. Blank email check rejects whitespace-only emails
                assertThatThrownBy(() -> insertUser(conn, isolatedSchema, "Blank Email", "   "))
                        .isInstanceOf(SQLException.class)
                        .extracting(e -> ((SQLException) e).getSQLState())
                        .isEqualTo("23514");

                // 8. Multiple roles per user work; duplicate assignment is rejected by composite PK
                long customerRoleId = findRoleId(conn, isolatedSchema, "CUSTOMER");
                long shopOwnerRoleId = findRoleId(conn, isolatedSchema, "SHOP_OWNER");

                assignRole(conn, isolatedSchema, userId, customerRoleId);
                assignRole(conn, isolatedSchema, userId, shopOwnerRoleId);
                assertThat(queryCount(conn, isolatedSchema, "user_roles")).isEqualTo(2);

                assertThatThrownBy(() -> assignRole(conn, isolatedSchema, userId, customerRoleId))
                        .isInstanceOf(SQLException.class)
                        .extracting(e -> ((SQLException) e).getSQLState())
                        .isEqualTo("23505");

                // 9. Foreign keys reject invalid user_id and invalid role_id
                assertThatThrownBy(() -> assignRole(conn, isolatedSchema, UUID.randomUUID(), customerRoleId))
                        .isInstanceOf(SQLException.class)
                        .extracting(e -> ((SQLException) e).getSQLState())
                        .isEqualTo("23503");

                assertThatThrownBy(() -> assignRole(conn, isolatedSchema, userId, 999_999L))
                        .isInstanceOf(SQLException.class)
                        .extracting(e -> ((SQLException) e).getSQLState())
                        .isEqualTo("23503");

                // 10. Deleting a user cascades and removes role assignments without leaving orphans
                try (PreparedStatement ps = conn.prepareStatement(
                        "DELETE FROM " + isolatedSchema + ".users WHERE id = ?")) {
                    ps.setObject(1, userId);
                    assertThat(ps.executeUpdate()).isEqualTo(1);
                }
                assertThat(queryCount(conn, isolatedSchema, "user_roles")).isZero();
            }
        } finally {
            try (Connection conn = dataSource.getConnection();
                 Statement stmt = conn.createStatement()) {
                stmt.execute("DROP SCHEMA IF EXISTS " + isolatedSchema + " CASCADE");
            }
        }
    }

    private static List<String> queryTables(Connection conn, String schema) throws SQLException {
        List<String> tables = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT table_name FROM information_schema.tables "
                        + "WHERE table_schema = ? AND table_type = 'BASE TABLE' ORDER BY table_name")) {
            ps.setString(1, schema);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    tables.add(rs.getString("table_name"));
                }
            }
        }
        return tables;
    }

    private static Map<String, String> queryColumns(Connection conn, String schema, String table) throws SQLException {
        Map<String, String> columns = new HashMap<>();
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT column_name, data_type FROM information_schema.columns "
                        + "WHERE table_schema = ? AND table_name = ?")) {
            ps.setString(1, schema);
            ps.setString(2, table);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    columns.put(rs.getString("column_name"), rs.getString("data_type"));
                }
            }
        }
        return columns;
    }

    private static List<String> queryPrimaryKeyColumns(Connection conn, String schema, String table) throws SQLException {
        List<String> pkCols = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT kcu.column_name "
                        + "FROM information_schema.table_constraints tc "
                        + "JOIN information_schema.key_column_usage kcu "
                        + "  ON tc.constraint_name = kcu.constraint_name "
                        + " AND tc.table_schema = kcu.table_schema "
                        + "WHERE tc.table_schema = ? AND tc.table_name = ? AND tc.constraint_type = 'PRIMARY KEY' "
                        + "ORDER BY kcu.ordinal_position")) {
            ps.setString(1, schema);
            ps.setString(2, table);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    pkCols.add(rs.getString("column_name"));
                }
            }
        }
        return pkCols;
    }

    private static List<String> queryRoleCodes(Connection conn, String schema) throws SQLException {
        List<String> roles = new ArrayList<>();
        try (Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("SELECT role_code FROM " + schema + ".roles ORDER BY role_code")) {
            while (rs.next()) {
                roles.add(rs.getString("role_code"));
            }
        }
        return roles;
    }

    private static long queryCount(Connection conn, String schema, String table) throws SQLException {
        try (Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("SELECT COUNT(*) FROM " + schema + "." + table)) {
            rs.next();
            return rs.getLong(1);
        }
    }

    private static void insertUser(Connection conn, String schema, String fullName, String email) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO " + schema + ".users (full_name, email, password_hash) VALUES (?, ?, ?)")) {
            ps.setString(1, fullName);
            ps.setString(2, email);
            ps.setString(3, "$2a$10$syntheticPlaceholderHashValueForSchemaTestOnly");
            ps.executeUpdate();
        }
    }

    private static long findRoleId(Connection conn, String schema, String roleCode) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT id FROM " + schema + ".roles WHERE role_code = ?")) {
            ps.setString(1, roleCode);
            try (ResultSet rs = ps.executeQuery()) {
                assertThat(rs.next()).isTrue();
                return rs.getLong("id");
            }
        }
    }

    private static void assignRole(Connection conn, String schema, UUID userId, long roleId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO " + schema + ".user_roles (user_id, role_id) VALUES (?, ?)")) {
            ps.setObject(1, userId);
            ps.setLong(2, roleId);
            ps.executeUpdate();
        }
    }
}
