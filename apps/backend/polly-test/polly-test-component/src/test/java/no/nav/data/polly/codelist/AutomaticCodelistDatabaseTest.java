package no.nav.data.polly.codelist;

import no.nav.data.polly.codelist.domain.ListName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

@EnabledIfEnvironmentVariable(named = "BK_SYSTEM_CODE_TEST_DB", matches = ".+")
class AutomaticCodelistDatabaseTest {
    @Test
    void migrationPreservesExistingCodesAndEachSequenceAllocatesConcurrently() throws Exception {
        String schema = "automatic_codes_" + UUID.randomUUID().toString().replace("-", "");
        String url = System.getenv("BK_SYSTEM_CODE_TEST_DB");
        List<ListName> automatic = Arrays.stream(ListName.values()).filter(list -> list.getAutomaticCodePrefix() != null).toList();
        try (Connection admin = DriverManager.getConnection(url, "bk_test", "")) {
            var sql = admin.createStatement();
            sql.execute("create schema " + schema);
            try {
                sql.execute("set search_path to " + schema);
                sql.execute("create table codelist (list_name text, code text, primary key (list_name,code))");
                sql.execute("create table audit_version (table_name text, table_id text)");
                sql.execute("create sequence system_code_sequence start 500");
                sql.execute("select nextval('system_code_sequence')");
                for (ListName list : automatic) {
                    sql.execute("insert into codelist values ('" + list + "','" + list.getAutomaticCodePrefix() + "-034'), ('" + list + "','LEGACY')");
                }
                sql.execute("insert into codelist values ('SENSITIVITY','SAERLIGE'),('GDPR_ARTICLE','ART61C'),('NATIONAL_LAW','LOV_2018_06_22_83'),('DEPARTMENT','external-id'),('TRANSFER_GROUNDS_OUTSIDE_EU','OTHER')");
                sql.execute("insert into audit_version values ('CODELIST','PURPOSE-OBA-080')");
                sql.execute(Files.readString(Path.of("../../polly-app/src/main/resources/db/migration/V1.50__automatic_codelist_codes_and_organization_number.sql")));
                var old = sql.executeQuery("select count(*) from codelist where code='LEGACY' or code like '%-034'");
                old.next();
                assertThat(old.getInt(1)).isEqualTo(automatic.size() * 2);
                var fixed = sql.executeQuery("select count(*) from codelist where code in ('SAERLIGE','ART61C','LOV_2018_06_22_83','external-id','OTHER')");
                fixed.next();
                assertThat(fixed.getInt(1)).isEqualTo(5);

                for (ListName list : automatic) {
                    var first = sql.executeQuery("select nextval('" + list.getAutomaticCodeSequence() + "')");
                    first.next();
                    assertThat(first.getLong(1)).isEqualTo(list == ListName.PURPOSE ? 81 : list == ListName.SYSTEM ? 501 : 35);
                }
                List<Callable<List<String>>> tasks = new ArrayList<>();
                for (ListName list : automatic) {
                    for (int i = 0; i < 4; i++) {
                        tasks.add(() -> {
                            try (Connection connection = DriverManager.getConnection(url, "bk_test", "")) {
                                var statement = connection.createStatement();
                                statement.execute("set search_path to " + schema);
                                List<String> codes = new ArrayList<>();
                                for (int j = 0; j < 10; j++) {
                                    var next = statement.executeQuery("select nextval('" + list.getAutomaticCodeSequence() + "')");
                                    next.next();
                                    String code = list.getAutomaticCodePrefix() + "-" + next.getLong(1);
                                    statement.execute("insert into codelist(list_name,code) values ('" + list + "','" + code + "')");
                                    codes.add(code);
                                }
                                return codes;
                            }
                        });
                    }
                }
                List<String> allocated = new ArrayList<>();
                try (var executor = Executors.newFixedThreadPool(8)) {
                    for (var result : executor.invokeAll(tasks)) allocated.addAll(result.get());
                }
                assertThat(allocated).hasSize(automatic.size() * 40);
                assertThat(new HashSet<>(allocated)).hasSize(automatic.size() * 40);
                for (ListName list : automatic) {
                    long first = list == ListName.PURPOSE ? 81 : list == ListName.SYSTEM ? 501 : 35;
                    String lastCode = list.getAutomaticCodePrefix() + "-" + (first + 40);
                    sql.execute("delete from codelist where list_name='" + list + "' and code='" + lastCode + "'");
                    var next = sql.executeQuery("select nextval('" + list.getAutomaticCodeSequence() + "')");
                    next.next();
                    assertThat(next.getLong(1)).isEqualTo(first + 41);
                }

                sql.execute("update codelist set organization_number='921233418' where list_name='THIRD_PARTY' and code='LEGACY'");
                var number = sql.executeQuery("select organization_number from codelist where list_name='THIRD_PARTY' and code='LEGACY'");
                number.next();
                assertThat(number.getString(1)).isEqualTo("921233418");
                assertThrows(java.sql.SQLException.class, () -> sql.execute("update codelist set organization_number='123' where list_name='THIRD_PARTY'"));
                assertThrows(java.sql.SQLException.class, () -> sql.execute("update codelist set organization_number='921233418' where list_name='TEAM'"));
            } finally {
                sql.execute("drop schema " + schema + " cascade");
            }
        }
    }
}
