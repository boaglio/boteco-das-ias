package com.boaglio.boteco.das.ias.storage;

import com.boaglio.boteco.das.ias.config.BotecoProperties;
import com.boaglio.boteco.das.ias.model.News;
import com.boaglio.boteco.das.ias.model.Subject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.ObjectMapper;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class MagazineStoreTest {

    @Test
    void loadsEditionsSavedWithTheFormerSpringSubjects(@TempDir Path releasesDir) throws Exception {
        var date = LocalDate.of(2026, 10, 3);
        var dir = Files.createDirectories(releasesDir.resolve(date.toString()));
        Files.writeString(dir.resolve("magazine.json"), """
                {"title": "t", "releaseDate": "2026-10-03", "news": [
                  {"subject": "SPRING_BOOT", "title": "a"}, {"subject": "SPRING_AI", "title": "b"}]}
                """);
        var properties = new BotecoProperties(null, 0, null, null, null, null, null,
                releasesDir.toString(), null, null, null);

        var magazine = new MagazineStore(properties, new ObjectMapper()).load(date);

        assertThat(magazine.news()).extracting(News::subject)
                .containsExactly(Subject.SPRING_WORLD, Subject.SPRING_WORLD);
    }
}
