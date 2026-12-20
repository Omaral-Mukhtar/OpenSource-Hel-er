package io.openpath.qa.progress;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Aggregate root for FR-8. The allowed edges are the ones in
 * {@code docs/engineering/diagrams/06-progress-state.md}; MERGED is terminal.
 *
 * <p>This class is framework-free on purpose: the JUnit suite can test every edge
 * without a database, HTTP server or Nest container.</p>
 */
public final class Contribution {

  private final String id;
  private final String developerId;
  private final String issueId;
  private final List<ProgressEvent> events = new ArrayList<>();

  private ContributionStatus status;
  private String pullRequestUrl;
  private Instant mergedAt;

  private Contribution(
      String id,
      String developerId,
      String issueId,
      ContributionStatus status,
      String pullRequestUrl,
      Instant mergedAt) {
    this.id = requireText(id, "id");
    this.developerId = requireText(developerId, "developerId");
    this.issueId = requireText(issueId, "issueId");
    this.status = Objects.requireNonNull(status, "status");
    this.pullRequestUrl = pullRequestUrl;
    this.mergedAt = mergedAt;
  }

  /** Selecting an issue is the only way to create a contribution; it starts IN_PROGRESS. */
  public static Contribution select(String id, String developerId, String issueId, Instant at) {
    Contribution contribution =
        new Contribution(id, developerId, issueId, ContributionStatus.IN_PROGRESS, null, null);
    contribution.events.add(
        new ProgressEvent(
            ContributionStatus.IN_PROGRESS,
            TransitionSource.MANUAL,
            Objects.requireNonNull(at, "at"),
            "Selected by the developer"));
    return contribution;
  }

  /**
   * Applies one state-diagram edge.
   *
   * @return {@code true} when the status changed, {@code false} for a same-column drop
   * @throws InvalidTransitionException when the edge is not in the state diagram
   */
  public boolean transitionTo(ContributionStatus target, TransitionSource source, Instant at) {
    Objects.requireNonNull(target, "target");
    Objects.requireNonNull(source, "source");
    Objects.requireNonNull(at, "at");
    if (target == status) {
      return false;
    }
    if (!status.canTransitionTo(target)) {
      throw new InvalidTransitionException(id, status, target);
    }
    status = target;
    if (target == ContributionStatus.MERGED) {
      mergedAt = at;
    }
    events.add(new ProgressEvent(target, source, at, "Moved to " + target));
    return true;
  }

  /** In Progress -> PR Open, validating the URL before the state changes. */
  public boolean attachPullRequest(String url, TransitionSource source, Instant at) {
    if (!PullRequest.isValidUrl(url)) {
      throw new InvalidPullRequestUrlException(url);
    }
    boolean changed = transitionTo(ContributionStatus.PR_OPEN, source, at);
    pullRequestUrl = url;
    return changed;
  }

  public boolean markMerged(TransitionSource source, Instant at) {
    return transitionTo(ContributionStatus.MERGED, source, at);
  }

  public boolean requestChanges(TransitionSource source, Instant at) {
    return transitionTo(ContributionStatus.IN_PROGRESS, source, at);
  }

  public boolean pause(TransitionSource source, Instant at) {
    return transitionTo(ContributionStatus.PAUSED, source, at);
  }

  public boolean resume(TransitionSource source, Instant at) {
    return transitionTo(ContributionStatus.IN_PROGRESS, source, at);
  }

  /**
   * Applies a pull-request snapshot. An open PR moves IN_PROGRESS -> PR_OPEN; a
   * changes-requested or closed PR moves PR_OPEN -> IN_PROGRESS; a merged PR moves
   * IN_PROGRESS or PR_OPEN -> MERGED. A PR that is already open is a no-op.
   */
  public boolean applyPullRequest(PullRequest pullRequest, Instant at) {
    Objects.requireNonNull(pullRequest, "pullRequest");
    Objects.requireNonNull(at, "at");
    return switch (pullRequest.state()) {
      case MERGED -> {
        boolean changed = markMerged(TransitionSource.GITHUB_SYNC, at);
        pullRequestUrl = pullRequest.url();
        yield changed;
      }
      case CHANGES_REQUESTED -> {
        boolean changed = requestChanges(TransitionSource.GITHUB_SYNC, at);
        pullRequestUrl = pullRequest.url();
        yield changed;
      }
      case OPEN -> {
        if (status == ContributionStatus.PR_OPEN) {
          pullRequestUrl = pullRequest.url();
          yield false;
        }
        yield attachPullRequest(pullRequest.url(), TransitionSource.GITHUB_SYNC, at);
      }
    };
  }

  public String id() {
    return id;
  }

  public String developerId() {
    return developerId;
  }

  public String issueId() {
    return issueId;
  }

  public ContributionStatus status() {
    return status;
  }

  public Optional<String> pullRequestUrl() {
    return Optional.ofNullable(pullRequestUrl);
  }

  public Optional<Instant> mergedAt() {
    return Optional.ofNullable(mergedAt);
  }

  public List<ProgressEvent> events() {
    return Collections.unmodifiableList(events);
  }

  private static String requireText(String value, String field) {
    if (value == null || value.isBlank()) {
      throw new IllegalArgumentException(field + " is required");
    }
    return value;
  }
}
