package com.edurite.roadmap;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import static org.assertj.core.api.Assertions.assertThat;

@EnabledIfEnvironmentVariable(named="EDURITE_TEST_DB_URL",matches="jdbc:postgresql://(?:127\\.0\\.0\\.1|localhost):[0-9]+/.*")
class CareerCatalogueMigrationTest {
    @Test void catalogueCoversFiveCategoriesWithoutReplacingExistingCareersOrDuplicatingOnRetry() throws Exception {
        String schema="career_catalogue_"+UUID.randomUUID().toString().replace("-","");
        try(var db=DriverManager.getConnection(System.getenv("EDURITE_TEST_DB_URL"),System.getenv("EDURITE_TEST_DB_USERNAME"),System.getenv("EDURITE_TEST_DB_PASSWORD"));var sql=db.createStatement()) {
            sql.execute("CREATE SCHEMA "+schema);
            try {
                sql.execute("SET search_path TO "+schema);
                sql.execute("CREATE TABLE careers(id uuid PRIMARY KEY,created_at timestamptz,updated_at timestamptz,title text,description text,industry text)");
                sql.execute("INSERT INTO careers VALUES(gen_random_uuid(),now(),now(),'Software Engineer','Existing curated description','Technology')");
                String migration=Files.readString(Path.of("src/main/resources/db/migration/V84__career_explorer_catalogue.sql"));
                sql.execute(migration);sql.execute(migration);
                try(var rows=sql.executeQuery("SELECT count(*),count(DISTINCT industry) FROM careers")) {rows.next();assertThat(rows.getInt(1)).isEqualTo(20);assertThat(rows.getInt(2)).isEqualTo(5);}
                try(var rows=sql.executeQuery("SELECT description FROM careers WHERE title='Software Engineer'")) {rows.next();assertThat(rows.getString(1)).isEqualTo("Existing curated description");}
            } finally {sql.execute("DROP SCHEMA "+schema+" CASCADE");}
        }
    }
}
