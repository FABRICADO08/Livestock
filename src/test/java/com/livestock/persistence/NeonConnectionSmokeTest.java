package com.livestock.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

/** Read-only deployment smoke test; run manually after Neon secrets are configured. */
class NeonConnectionSmokeTest {

    @Test
    @EnabledIfEnvironmentVariable(named = "NEON_JDBC_URL", matches = ".+")
    void neonConnectionUsesTlsAndHasFlywaySchema() throws Exception {
        String url = required("NEON_JDBC_URL");
        String username = required("NEON_DATABASE_USERNAME");
        String password = required("NEON_DATABASE_PASSWORD");

        try (Connection connection = DriverManager.getConnection(url, username, password);
             Statement statement = connection.createStatement()) {
            try (ResultSet result = statement.executeQuery(
                    "SELECT current_database(), current_user, ssl FROM pg_stat_ssl WHERE pid = pg_backend_pid()")) {
                assertThat(result.next()).isTrue();
                assertThat(result.getString(1)).isNotBlank();
                assertThat(result.getString(2)).isEqualTo(username);
                assertThat(result.getBoolean(3)).as("Neon connection must use TLS").isTrue();
            }

            try (ResultSet result = statement.executeQuery(
                    "SELECT to_regclass('public.flyway_schema_history') IS NOT NULL, "
                            + "to_regclass('public.livestock') IS NOT NULL, "
                            + "to_regclass('public.animal_photos') IS NOT NULL")) {
                assertThat(result.next()).isTrue();
                assertThat(result.getBoolean(1)).as("Flyway history table must exist").isTrue();
                assertThat(result.getBoolean(2)).as("Livestock table must exist").isTrue();
                assertThat(result.getBoolean(3)).as("Animal photo table must exist").isTrue();
            }
        }
    }

    private String required(String key) {
        String value = System.getenv(key);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("Required deployment environment variable is missing: " + key);
        }
        return value;
    }
}
