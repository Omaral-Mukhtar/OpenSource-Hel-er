package io.openpath.qa.progress;

import java.time.Instant;

/** One row of the contribution timeline (mirrors {@code ProgressEventSchema}). */
public record ProgressEvent(
    ContributionStatus status,
    TransitionSource source,
    Instant at,
    String note) {}
