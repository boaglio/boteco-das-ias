package com.boaglio.boteco.das.ias.news;

import com.boaglio.boteco.das.ias.model.News;
import com.boaglio.boteco.das.ias.model.Subject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Default {@link NewsChooser}: shows the ranked candidates on the console —
 * the recent ones, then some older ones — and asks the operator which one to
 * feature, or 0 for none. Any unparsable or out-of-range answer, including a
 * blank line, keeps the top-ranked recent candidate (or none, when there is no
 * recent one) — so unattended/scripted runs still make progress.
 */
@Component
public class ConsoleNewsChooser implements NewsChooser {

    private static final Logger log = LoggerFactory.getLogger(ConsoleNewsChooser.class);

    /** The answer that leaves the subject out of the edition. */
    private static final int NONE = 0;

    private final BufferedReader in;

    public ConsoleNewsChooser() {
        this(new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8)));
    }

    ConsoleNewsChooser(BufferedReader in) {
        this.in = in;
    }

    @Override
    public Optional<News> choose(Subject subject, List<News> recent, List<News> older) {
        var options = new ArrayList<>(recent);
        options.addAll(older);
        // An older article is only featured when explicitly asked for.
        var defaultChoice = recent.isEmpty() ? NONE : 1;

        System.out.printf("%n=== %s: choose the news to feature ===%n", subject);
        if (recent.isEmpty()) {
            System.out.println("(no recent news)");
        }
        for (var i = 0; i < options.size(); i++) {
            if (i == recent.size()) {
                System.out.println("--- older ---");
            }
            var candidate = options.get(i);
            System.out.printf("%d) %s [%s] %s%n    %s%n", i + 1, candidate.publishedDate(),
                    candidate.source(), candidate.title(), candidate.url());
        }
        System.out.printf("%d) no article for this subject%n", NONE);
        System.out.printf("Pick %d-%d (default %d)> ", NONE, options.size(), defaultChoice);
        System.out.flush();

        var choice = readChoice(options.size(), defaultChoice);
        if (choice == NONE) {
            log.info("{}: no article picked", subject);
            return Optional.empty();
        }
        var picked = options.get(choice - 1);
        log.info("{}: picked #{} \"{}\"", subject, choice, picked.title());
        return Optional.of(picked);
    }

    /** Parses the operator's answer: a 1-based index, {@link #NONE}, or the default when invalid. */
    private int readChoice(int max, int defaultChoice) {
        try {
            var line = in.readLine();
            if (line == null || line.isBlank()) {
                return defaultChoice;
            }
            var choice = Integer.parseInt(line.strip());
            return choice >= NONE && choice <= max ? choice : defaultChoice;
        } catch (IOException | NumberFormatException e) {
            return defaultChoice;
        }
    }
}
