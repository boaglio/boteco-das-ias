package com.boaglio.boteco.das.ias.news;

import com.boaglio.boteco.das.ias.model.News;
import com.boaglio.boteco.das.ias.model.Subject;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Picks the most recently published candidate, breaking ties by title for
 * determinism; older news is ignored. A simple, non-interactive {@link NewsSelector}; not wired as
 * a Spring bean — {@link PopularNewsSelector} is the active one.
 */
public class MostRecentNewsSelector implements NewsSelector {

    @Override
    public Optional<News> selectBest(Subject subject, List<News> recent, List<News> older) {
        // Prefer items that actually carry a readable summary (skip bare links
        // like a Wikipedia URL from an aggregator); fall back to all if none do.
        var withSummary = recent.stream()
                .filter(news -> news.summary() != null && !news.summary().isBlank())
                .toList();
        var pool = withSummary.isEmpty() ? recent : withSummary;
        return pool.stream()
                .max(Comparator.comparing(News::publishedDate)
                        .thenComparing(News::title, Comparator.reverseOrder()));
    }
}
