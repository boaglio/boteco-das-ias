package com.boaglio.boteco.das.ias.news;

import com.boaglio.boteco.das.ias.model.News;
import com.boaglio.boteco.das.ias.model.Subject;

import java.util.List;
import java.util.Optional;

/**
 * Picks the final news item for a subject out of short, pre-ranked lists of
 * candidates (best first), or none of them. Kept as an interface so the interactive console
 * default can be swapped for an automated chooser in tests or future modes.
 */
public interface NewsChooser {

    /**
     * @param recent current candidates for {@code subject}, best-ranked first
     * @param older  older candidates, best-ranked first; never empty when {@code recent} is
     * @return the chosen item, or empty to leave the subject out of the edition
     */
    Optional<News> choose(Subject subject, List<News> recent, List<News> older);
}
