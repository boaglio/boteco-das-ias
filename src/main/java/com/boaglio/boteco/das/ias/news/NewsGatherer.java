package com.boaglio.boteco.das.ias.news;

import com.boaglio.boteco.das.ias.config.BotecoProperties;
import com.boaglio.boteco.das.ias.model.Magazine;
import com.boaglio.boteco.das.ias.model.News;
import com.boaglio.boteco.das.ias.model.Subject;
import com.boaglio.boteco.das.ias.storage.MagazineStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Stage 1 of the build process: gather last-week news from the official feeds,
 * pick the best item per {@link Subject} (or none, if the operator skips it;
 * older articles are offered as an alternative), and assemble a {@link Magazine}.
 * Items added by hand ({@link Subject#CUSTOM}) are never crawled; they are
 * carried over from the existing edition, after the gathered ones.
 */
@Service
public class NewsGatherer {

    private static final Logger log = LoggerFactory.getLogger(NewsGatherer.class);

    private final BotecoProperties properties;
    private final FeedReader feedReader;
    private final NewsSelector selector;
    private final MagazineStore magazineStore;

    public NewsGatherer(BotecoProperties properties, FeedReader feedReader, NewsSelector selector,
                        MagazineStore magazineStore) {
        this.properties = properties;
        this.feedReader = feedReader;
        this.selector = selector;
        this.magazineStore = magazineStore;
    }

    /** Builds a magazine for today's release date with at most one news item per subject. */
    public Magazine gather() {
        return gather(null);
    }

    /**
     * Builds a magazine for today's release date with at most one news item per subject.
     * Subjects already present in {@code existing} are kept as-is and not crawled
     * again, so a retry only fills in the subjects that are still missing (skipped ones
     * included: they are asked about again).
     */
    public Magazine gather(Magazine existing) {
        return gather(existing, false);
    }

    /**
     * Same as {@link #gather(Magazine)}, but when {@code force} is true every
     * feed subject is crawled again. Custom items in {@code existing} are kept
     * either way — they were typed in by hand and can't be re-crawled.
     */
    public Magazine gather(Magazine existing, boolean force) {
        var releaseDate = LocalDate.now();
        var selected = new ArrayList<News>();
        // Keys of items already chosen, so no article repeats across subjects
        // (some subjects share a feed, e.g. InfoQ or TechCrunch in AI and Technology).
        var alreadyChosen = new HashSet<String>();
        var custom = customItems(existing);
        // Custom items are claimed first, so a crawled article never repeats one.
        custom.forEach(news -> alreadyChosen.add(key(news)));
        // So are the items being reused, or an earlier subject could take the
        // article a later one already has.
        if (existing != null && !force) {
            existing.news().forEach(news -> alreadyChosen.add(key(news)));
        }
        var published = publishedBefore(releaseDate);
        var recentCutoff = releaseDate.minusDays(properties.newsWindowDays());
        for (var subject : Subject.feedSubjects()) {
            var reused = force ? null : existingFor(existing, subject);
            if (reused != null) {
                log.info("{}: already gathered \"{}\", skipping", subject, reused.title());
                selected.add(reused);
                continue;
            }
            var candidates = readCandidates(subject);
            var recent = candidates.main().stream()
                    .filter(news -> !news.publishedDate().isBefore(recentCutoff))
                    .filter(news -> !alreadyChosen.contains(key(news)))
                    .toList();
            // The older feeds overlap the main ones, hence the dedup by key.
            var seen = new HashSet<>(alreadyChosen);
            var older = Stream.concat(candidates.main().stream(), candidates.archive().stream())
                    .filter(news -> news.publishedDate().isBefore(recentCutoff))
                    .filter(news -> !published.contains(key(news)))
                    .filter(news -> seen.add(key(news)))
                    .toList();
            selector.selectBest(subject, recent, older).ifPresentOrElse(
                    best -> {
                        log.info("{}: selected \"{}\" ({})", subject, best.title(), best.source());
                        selected.add(best);
                        alreadyChosen.add(key(best));
                    },
                    () -> log.warn("{}: no news selected, leaving it out of this edition", subject));
        }
        selected.addAll(custom);
        var title = properties.title().replace("{date}", releaseDate.toString());
        return new Magazine(title, releaseDate, selected);
    }

    /** Entries from the subject's main feeds, and from the feeds read only for older articles. */
    private record Candidates(List<News> main, List<News> archive) {
    }

    private Candidates readCandidates(Subject subject) {
        var olderNews = properties.olderNews();
        var mainFeeds = properties.feeds().forSubject(subject);
        if (olderNews.windowDays() <= properties.newsWindowDays()) {
            return new Candidates(feedReader.readRecent(subject, mainFeeds, properties.newsWindowDays()), List.of());
        }
        return new Candidates(
                feedReader.readRecent(subject, mainFeeds, olderNews.windowDays()),
                feedReader.readRecent(subject, olderNews.feeds().forSubject(subject), olderNews.windowDays()));
    }

    /** Keys of the news already featured in previous editions, not to be offered as older news. */
    private Set<String> publishedBefore(LocalDate releaseDate) {
        return magazineStore.loadBefore(releaseDate).stream()
                .flatMap(magazine -> magazine.news().stream())
                .map(NewsGatherer::key)
                .collect(Collectors.toSet());
    }

    /** The already-gathered item for the subject, or null if none yet. */
    private static News existingFor(Magazine existing, Subject subject) {
        if (existing == null) {
            return null;
        }
        return existing.news().stream()
                .filter(news -> news.subject() == subject)
                .findFirst()
                .orElse(null);
    }

    /** The manually added items of the existing edition, in their original order. */
    private static List<News> customItems(Magazine existing) {
        if (existing == null) {
            return List.of();
        }
        return existing.news().stream()
                .filter(news -> news.subject() == Subject.CUSTOM)
                .toList();
    }

    /**
     * Dedup key for a news item: its URL when present, otherwise its title.
     * Tracking parameters are dropped, since a site may link the same article
     * with different ones in each of its feeds (InfoQ does).
     */
    static String key(News news) {
        if (news.url() == null || news.url().isBlank()) {
            return news.title();
        }
        return news.url().replaceAll("(?<=[?&])utm_[^&#]*&?", "").replaceFirst("[?&](?=#|$)", "");
    }
}
