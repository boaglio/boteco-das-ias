package com.boaglio.boteco.das.ias.news;

import com.boaglio.boteco.das.ias.config.BotecoProperties;
import com.boaglio.boteco.das.ias.model.Magazine;
import com.boaglio.boteco.das.ias.model.News;
import com.boaglio.boteco.das.ias.model.Subject;
import com.boaglio.boteco.das.ias.storage.MagazineStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.ObjectMapper;

import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class NewsGathererTest {

    /** Records which subjects were actually crawled and returns one candidate each. */
    private static class RecordingFeedReader extends FeedReader {
        final Set<Subject> crawled = EnumSet.noneOf(Subject.class);

        @Override
        public List<News> readRecent(Subject subject, List<String> feedUrls, int windowDays) {
            crawled.add(subject);
            return List.of(new News(subject, "fresh " + subject, "https://" + subject,
                    "src", LocalDate.now(), "summary", List.of(), null, null, null));
        }
    }

    private static final NewsSelector FIRST = (subject, recent, older) ->
            recent.stream().findFirst();

    @TempDir
    Path releasesDir;

    private MagazineStore store() {
        return new MagazineStore(properties(), new ObjectMapper());
    }

    private BotecoProperties properties() {
        var feeds = new BotecoProperties.Feeds(
                List.of("j"), List.of("sb"), List.of("sa"), List.of("t"));
        var olderNews = new BotecoProperties.OlderNews(90, new BotecoProperties.Feeds(
                List.of("archive"), null, null, null));
        return new BotecoProperties("Boteco {date}", 7, feeds, olderNews, null, null, null, releasesDir.toString(),
                null, null, null);
    }

    @Test
    void reusesAlreadyGatheredSubjectsAndCrawlsOnlyMissingOnes() {
        var reader = new RecordingFeedReader();
        var gatherer = new NewsGatherer(properties(), reader, FIRST, store());

        // A previous run already gathered JAVA.
        var existingJava = new News(Subject.JAVA, "reused java", "https://reused",
                "inside.java", LocalDate.of(2026, 6, 17), "summary", List.of(), null, null, null);
        var existing = new Magazine("title", LocalDate.now(), List.of(existingJava));

        var result = gatherer.gather(existing);

        // JAVA is reused verbatim and never crawled again.
        assertThat(reader.crawled).doesNotContain(Subject.JAVA);
        assertThat(reader.crawled).contains(
                Subject.SPRING_WORLD, Subject.AI, Subject.TECHNOLOGY);
        var java = result.news().stream()
                .filter(n -> n.subject() == Subject.JAVA).findFirst();
        assertThat(java).map(News::title).contains("reused java");
        assertThat(result.news()).hasSize(4);
    }

    @Test
    void crawlsEverythingWhenNothingExistsYet() {
        var reader = new RecordingFeedReader();
        var gatherer = new NewsGatherer(properties(), reader, FIRST, store());

        var result = gatherer.gather();

        assertThat(reader.crawled).containsExactlyInAnyOrderElementsOf(Subject.feedSubjects());
        assertThat(result.news()).hasSize(4);
    }

    @Test
    void keepsCustomNewsAtTheEndEvenWhenForced() {
        var reader = new RecordingFeedReader();
        var gatherer = new NewsGatherer(properties(), reader, FIRST, store());
        var custom = new News(Subject.CUSTOM, "minha notícia", "https://custom",
                "blog", LocalDate.of(2026, 6, 19), "resumo", List.of(), null, null, null);
        var existingJava = new News(Subject.JAVA, "reused java", "https://reused",
                "inside.java", LocalDate.of(2026, 6, 17), "summary", List.of(), null, null, null);
        var existing = new Magazine("title", LocalDate.now(), List.of(existingJava, custom));

        var result = gatherer.gather(existing, true);

        // Forced: every feed subject is crawled again (CUSTOM never is)...
        assertThat(reader.crawled).containsExactlyInAnyOrderElementsOf(Subject.feedSubjects());
        // ...but the hand-typed item survives, after the gathered ones.
        assertThat(result.news()).hasSize(5).last().isEqualTo(custom);
        assertThat(result.news()).extracting(News::title).doesNotContain("reused java");
    }

    private static News javaNews(String title, int daysAgo) {
        return new News(Subject.JAVA, title, "https://" + title, "src",
                LocalDate.now().minusDays(daysAgo), "summary", List.of(), null, null, null);
    }

    @Test
    void offersOlderNewsApartFromRecentWithoutRepeatingPastEditions() {
        var reader = new FeedReader() {
            @Override
            public List<News> readRecent(Subject subject, List<String> feedUrls, int windowDays) {
                if (subject != Subject.JAVA) {
                    return List.of();
                }
                return feedUrls.contains("archive")
                        ? List.of(javaNews("old", 20), javaNews("older", 60), javaNews("used", 40))
                        : List.of(javaNews("new", 1), javaNews("old", 20));
            }
        };
        var store = store();
        var lastMonth = LocalDate.now().minusDays(35);
        store.save(new Magazine("past", lastMonth, List.of(javaNews("used", 40))));

        var offeredRecent = new ArrayList<News>();
        var offeredOlder = new ArrayList<News>();
        NewsSelector skipping = (subject, recent, older) -> {
            offeredRecent.addAll(recent);
            offeredOlder.addAll(older);
            return Optional.empty();
        };

        var result = new NewsGatherer(properties(), reader, skipping, store).gather();

        assertThat(offeredRecent).extracting(News::title).containsExactly("new");
        assertThat(offeredOlder).extracting(News::title).containsExactly("old", "older");
        assertThat(result.news()).isEmpty();
    }

    @Test
    void doesNotOfferAnArticleALaterSubjectAlreadyHas() {
        var reader = new RecordingFeedReader();
        // SPRING_WORLD was skipped before; AI holds the article its feed returns.
        var taken = new News(Subject.AI, "taken", "https://" + Subject.SPRING_WORLD,
                "src", LocalDate.now(), "summary", List.of(), null, null, null);
        var existing = new Magazine("title", LocalDate.now(), List.of(taken));

        var result = new NewsGatherer(properties(), reader, FIRST, store()).gather(existing);

        assertThat(result.news()).extracting(News::subject)
                .containsExactly(Subject.JAVA, Subject.AI, Subject.TECHNOLOGY);
    }

    @Test
    void treatsLinksDifferingOnlyInTrackingParametersAsTheSameArticle() {
        var article = "https://www.infoq.com/news/2026/12/x/";

        assertThat(keyOf(article + "?utm_source=infoq&utm_term=global")).isEqualTo(article);
        assertThat(keyOf(article + "?utm_source=infoq&utm_term=AI")).isEqualTo(article);
        assertThat(keyOf("https://youtube.com/watch?v=1&utm_source=x")).isEqualTo("https://youtube.com/watch?v=1");
        assertThat(keyOf("https://youtube.com/watch?utm_source=x&v=1")).isEqualTo("https://youtube.com/watch?v=1");
    }

    private static String keyOf(String url) {
        return NewsGatherer.key(new News(Subject.AI, "t", url, "src", LocalDate.now(), "s",
                List.of(), null, null, null));
    }
}
