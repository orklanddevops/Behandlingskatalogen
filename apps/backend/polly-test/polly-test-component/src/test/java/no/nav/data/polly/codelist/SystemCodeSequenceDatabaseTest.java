package no.nav.data.polly.codelist;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;

import static org.assertj.core.api.Assertions.assertThat;

/** Runs against a disposable PostgreSQL database, never the application database. */
@EnabledIfEnvironmentVariable(named = "BK_SYSTEM_CODE_TEST_DB", matches = ".+")
class SystemCodeSequenceDatabaseTest {
    @Test
    void systemTypeMigrationPreservesOldRowsAndRestrictsAllowedTypes() throws Exception {
        String schema = "system_type_test_" + UUID.randomUUID().toString().replace("-", "");
        try (Connection connection = DriverManager.getConnection(System.getenv("BK_SYSTEM_CODE_TEST_DB"), "bk_test", "")) {
            var sql = connection.createStatement();
            sql.execute("create schema " + schema);
            try {
                sql.execute("set search_path to " + schema);
                sql.execute("create table codelist (list_name text, code text, primary key (list_name, code))");
                sql.execute("insert into codelist values ('SYSTEM', 'LEGACY'), ('TEAM', 'TEAM')");
                sql.execute(Files.readString(Path.of("../../polly-app/src/main/resources/db/migration/V1.49__system_type.sql")));
                var legacy = sql.executeQuery("select system_type from codelist where code = 'LEGACY'");
                legacy.next();
                assertThat(legacy.getString(1)).isNull();
                for (String type : List.of("APPLICATION", "SYSTEM", "SERVICE")) {
                    sql.execute("update codelist set system_type = '" + type + "' where code = 'LEGACY'");
                    var saved = sql.executeQuery("select system_type from codelist where code = 'LEGACY'");
                    saved.next();
                    assertThat(saved.getString(1)).isEqualTo(type);
                }
                org.junit.jupiter.api.Assertions.assertThrows(java.sql.SQLException.class,
                        () -> sql.execute("update codelist set system_type = 'OTHER' where code = 'LEGACY'"));
                org.junit.jupiter.api.Assertions.assertThrows(java.sql.SQLException.class,
                        () -> sql.execute("update codelist set system_type = 'SERVICE' where code = 'TEAM'"));
            } finally {
                sql.execute("drop schema " + schema + " cascade");
            }
        }
    }

    @Test
    void migrationPreservesExistingCodesAndAllocationIsConcurrentAndMonotonic() throws Exception {
        String schema = "system_code_test_" + UUID.randomUUID().toString().replace("-", "");
        String url = System.getenv("BK_SYSTEM_CODE_TEST_DB");
        try (Connection admin = DriverManager.getConnection(url, "bk_test", "")) {
            admin.createStatement().execute("create schema " + schema);
            try {
                admin.createStatement().execute("set search_path to " + schema);
                admin.createStatement().execute("create table codelist (list_name text, code text, primary key (list_name, code))");
                admin.createStatement().execute("insert into codelist values ('SYSTEM', 'LEGACY'), ('SYSTEM', 'SYSTEM-9'), ('TEAM', 'SYSTEM-999')");
                String migration = Files.readString(Path.of("../../polly-app/src/main/resources/db/migration/V1.48__automatic_system_codes.sql"));
                admin.createStatement().execute(migration);

                List<Callable<List<Long>>> tasks = new ArrayList<>();
                for (int i = 0; i < 8; i++) {
                    tasks.add(() -> {
                        try (Connection connection = DriverManager.getConnection(url, "bk_test", "")) {
                            connection.createStatement().execute("set search_path to " + schema);
                            List<Long> numbers = new ArrayList<>();
                            for (int j = 0; j < 25; j++) {
                                var result = connection.createStatement().executeQuery("select nextval('system_code_sequence')");
                                result.next();
                                long number = result.getLong(1);
                                connection.createStatement().execute("insert into codelist values ('SYSTEM', 'SYSTEM-" + number + "')");
                                numbers.add(number);
                            }
                            return numbers;
                        }
                    });
                }
                List<Long> allocated = new ArrayList<>();
                try (var executor = Executors.newFixedThreadPool(8)) {
                    for (var result : executor.invokeAll(tasks)) {
                        allocated.addAll(result.get());
                    }
                }
                assertThat(allocated).hasSize(200);
                assertThat(new HashSet<>(allocated)).hasSize(200);
                assertThat(allocated).allMatch(number -> number >= 10 && number <= 209);
                admin.createStatement().execute("delete from codelist where code = 'SYSTEM-209'");
                var next = admin.createStatement().executeQuery("select nextval('system_code_sequence')");
                next.next();
                assertThat(next.getLong(1)).isEqualTo(210);
                var legacy = admin.createStatement().executeQuery("select count(*) from codelist where code = 'LEGACY'");
                legacy.next();
                assertThat(legacy.getInt(1)).isEqualTo(1);

                admin.createStatement().execute("drop sequence system_code_sequence");
                admin.createStatement().execute("delete from codelist");
                admin.createStatement().execute(migration);
                var first = admin.createStatement().executeQuery("select nextval('system_code_sequence')");
                first.next();
                assertThat(first.getLong(1)).isEqualTo(1);
            } finally {
                admin.createStatement().execute("drop schema " + schema + " cascade");
            }
        }
    }
}
