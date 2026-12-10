package lk.lendivo;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.EntityManagerFactory;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.Arrays;
import java.util.UUID;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.Location;
import org.flywaydb.core.api.MigrationInfo;
import org.flywaydb.core.api.MigrationState;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.autoconfigure.flyway.FlywayAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

@SpringBootTest(classes = LendivoApplication.class)
class FlywayInfrastructureTests {

    @Autowired
    private Flyway flyway;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private Environment environment;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    @Test
    void flywayAndHibernateConfigurationAreValid() {
        assertThat(flyway).isNotNull();
        assertThat(flyway.getConfiguration().getDataSource()).isSameAs(dataSource);
        assertThat(Arrays.stream(flyway.getConfiguration().getLocations())
                .map(Location::getDescriptor))
                .contains("classpath:db/migration");
        assertThat(flyway.getConfiguration().isBaselineOnMigrate()).isFalse();
        assertThat(flyway.getConfiguration().isValidateOnMigrate()).isTrue();
        assertThat(flyway.getConfiguration().getTable()).isEqualTo("flyway_schema_history");

        assertThat(environment.getProperty("spring.flyway.enabled")).isEqualTo("true");
        assertThat(environment.getProperty("spring.jpa.hibernate.ddl-auto")).isEqualTo("validate");
        assertThat(entityManagerFactory.getProperties().get("hibernate.hbm2ddl.auto"))
                .isEqualTo("validate");
    }

    @Configuration(proxyBeanMethods = false)
    @ImportAutoConfiguration({DataSourceAutoConfiguration.class, FlywayAutoConfiguration.class})
    private static class IsolatedFlywayStartupConfig {
    }

    @Test
    void flywayExecutesVersionedMigrationAndRecordsHistoryOnStartupInIsolatedSchema() throws Exception {
        String isolatedSchema = "flyway_verify_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);

        try (Connection conn = dataSource.getConnection();
             Statement stmt = conn.createStatement()) {
            stmt.execute("CREATE SCHEMA " + isolatedSchema);
        }

        try (ConfigurableApplicationContext isolatedContext =
                new SpringApplicationBuilder(IsolatedFlywayStartupConfig.class)
                        .web(WebApplicationType.NONE)
                        .run(
                                "--spring.flyway.schemas=" + isolatedSchema,
                                "--spring.flyway.default-schema=" + isolatedSchema,
                                "--spring.flyway.locations=classpath:db/test-migration"
                        )) {
            Flyway isolatedFlyway = isolatedContext.getBean(Flyway.class);
            MigrationInfo[] applied = isolatedFlyway.info().applied();

            assertThat(applied).hasSize(1);
            assertThat(applied[0].getVersion().getVersion()).isEqualTo("1");
            assertThat(applied[0].getDescription()).isEqualTo("flyway verification");
            assertThat(applied[0].getState()).isEqualTo(MigrationState.SUCCESS);

            try (Connection conn = dataSource.getConnection()) {
                try (PreparedStatement historyPs = conn.prepareStatement(
                        "SELECT version, description, success FROM " + isolatedSchema + ".flyway_schema_history")) {
                    try (ResultSet rs = historyPs.executeQuery()) {
                        assertThat(rs.next()).isTrue();
                        assertThat(rs.getString("version")).isEqualTo("1");
                        assertThat(rs.getString("description")).isEqualTo("flyway verification");
                        assertThat(rs.getBoolean("success")).isTrue();
                    }
                }

                try (PreparedStatement tablePs = conn.prepareStatement(
                        "SELECT table_name FROM information_schema.tables "
                                + "WHERE table_schema = ? AND table_name = 'flyway_verification_probe'")) {
                    tablePs.setString(1, isolatedSchema);
                    try (ResultSet rs = tablePs.executeQuery()) {
                        assertThat(rs.next()).isTrue();
                    }
                }
            }
        } finally {
            try (Connection conn = dataSource.getConnection();
                 Statement stmt = conn.createStatement()) {
                stmt.execute("DROP SCHEMA IF EXISTS " + isolatedSchema + " CASCADE");
            }
        }
    }
}
