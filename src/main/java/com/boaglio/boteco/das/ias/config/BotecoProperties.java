package com.boaglio.boteco.das.ias.config;

import com.boaglio.boteco.das.ias.model.Subject;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.List;

/**
 * Strongly-typed binding of all {@code boteco.*} settings from application.yml.
 */
@ConfigurationProperties(prefix = "boteco")
public record BotecoProperties(
        String title,
        int newsWindowDays,
        Feeds feeds,
        OlderNews olderNews,
        Reviewers reviewers,
        Reddit reddit,
        ComfyUi comfyui,
        String releasesDir,
        String logoFile,
        Author author,
        List<FooterLink> footerLinks
) {

    public BotecoProperties {
        footerLinks = footerLinks == null ? List.of() : List.copyOf(footerLinks);
        olderNews = olderNews == null ? new OlderNews(0, null) : olderNews;
        reddit = reddit == null ? new Reddit(null, null) : reddit;
    }

    /** The human reviewer's display name and avatar image. */
    public record Author(String name, String avatarFile) {
    }

    /** One footer link (label, URL and icon slug), sourced from the author's Linktree. */
    public record FooterLink(String label, String url, String icon) {
    }

    /** Official feed URLs per category. */
    public record Feeds(
            List<String> java,
            List<String> springWorld,
            List<String> ai,
            List<String> technology
    ) {
        /** Returns the configured feed URLs for the given subject. */
        public List<String> forSubject(Subject subject) {
            List<String> urls = switch (subject) {
                case JAVA -> java;
                case SPRING_WORLD -> springWorld;
                case AI -> ai;
                case TECHNOLOGY -> technology;
                case CUSTOM -> null;
            };
            return urls == null ? List.of() : urls;
        }
    }

    /**
     * The "not exactly current" articles offered next to the recent ones.
     *
     * @param windowDays how far back they may go; anything up to
     *                   {@code newsWindowDays} turns them off
     * @param feeds      extra feeds read only for older articles, since the main
     *                   ones often list just their last few days
     */
    public record OlderNews(int windowDays, Feeds feeds) {
        public OlderNews {
            feeds = feeds == null ? new Feeds(null, null, null, null) : feeds;
        }
    }

    /** Opinion-engine settings. */
    public record Reviewers(ClaudeCli claudeCli, Ollama ollama) {
        public record ClaudeCli(String command, String promptFlag) {
        }

        public record Ollama(String phiModel, String llamaModel) {
        }
    }

    /**
     * Free Reddit "script" app credentials (register at
     * https://www.reddit.com/prefs/apps), used for the client_credentials OAuth
     * grant. Reddit's public JSON endpoints 403 unauthenticated requests, so
     * {@code RedditPopularityScorer} skips Reddit entirely (scores 0, no network
     * call) when either field is blank.
     */
    public record Reddit(String clientId, String clientSecret) {
        public boolean configured() {
            return clientId != null && !clientId.isBlank()
                    && clientSecret != null && !clientSecret.isBlank();
        }
    }

    /** Local ComfyUI image generation settings. */
    public record ComfyUi(
            String baseUrl,
            String stylePrompt,
            String negativePrompt,
            String checkpoint,
            int width,
            int height,
            int steps,
            Duration renderTimeout
    ) {
    }
}
