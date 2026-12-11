package io.github.chrislee0.datetime;

import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Infers one English date or timestamp layout from a series of samples.
 * Use one instance per column or stream. Instances are not thread-safe.
 */
public final class DateTimePatternInferrer {
    private Map<String, Candidate> candidates = Collections.emptyMap();

    /**
     * Narrows the possible layouts. On empty, invalid or incompatible input,
     * throws IllegalArgumentException and preserves all previously accepted evidence.
     */
    public void accept(String sample) {
        if (sample == null || sample.isEmpty()) {
            throw new IllegalArgumentException("A non-empty date sample is required");
        }
        Map<String, Candidate> next = new LinkedHashMap<>();
        for (Candidate observed : SampleLayout.candidates(sample)) {
            Candidate candidate = observed;
            if (!candidates.isEmpty()) {
                Candidate previous = candidates.get(observed.template);
                if (previous == null || (candidate = previous.merge(observed)) == null) {
                    continue;
                }
            }
            try {
                candidate.validate(sample);
                next.put(candidate.template, candidate);
            } catch (DateTimeParseException ignored) {
                // A plausible field order can still describe an impossible date or time.
            }
        }
        if (next.isEmpty()) {
            throw new IllegalArgumentException("Sample fits no compatible supported layout: " + sample);
        }
        candidates = next;
    }

    /** Returns true when one canonical pattern describes the accepted samples. */
    public boolean isDetermined() {
        return candidates.size() == 1;
    }

    /** Returns a snapshot of the remaining java.time patterns, empty before the first sample. */
    public List<String> getCandidatePatterns() {
        List<String> patterns = new ArrayList<>();
        for (Candidate candidate : candidates.values()) {
            patterns.add(candidate.pattern());
        }
        return Collections.unmodifiableList(patterns);
    }

    /** Returns a reading pattern. For mixed fraction widths, use getFormatter() for strict parsing or output. */
    public String getPattern() {
        return determined().pattern();
    }

    /** Returns an immutable, strict formatter for the current determined layout. */
    public DateTimeFormatter getFormatter() {
        return determined().formatter();
    }

    /**
     * Returns a SimpleDateFormat pattern for the determined layout.
     * Throws UnsupportedOperationException if the legacy API cannot express it faithfully.
     */
    public String getSimpleDateFormatPattern() {
        return determined().legacyPattern();
    }

    private Candidate determined() {
        if (!isDetermined()) {
            throw new IllegalStateException("Expected one pattern, found " + candidates.size());
        }
        return candidates.values().iterator().next();
    }
}
