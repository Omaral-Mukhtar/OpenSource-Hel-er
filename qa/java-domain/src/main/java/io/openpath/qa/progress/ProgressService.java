package io.openpath.qa.progress;

import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

/**
 * Application service for the contribution lifecycle. Every collaboration-diagram
 * message that leaves this object goes through a port, so Mockito can verify it:
 *
 * <ul>
 *   <li>{@code issueCatalog.findIssue} / {@code contributions.findActiveByDeveloper}</li>
 *   <li>{@code contributions.save}</li>
 *   <li>{@code notifications.send}</li>
 *   <li>{@code badges.enqueue}</li>
 *   <li>{@code pullRequests.fetch}</li>
 * </ul>
 */
public final class ProgressService {

  private final IssueCatalog issueCatalog;
  private final ContributionRepository contributions;
  private final NotificationPort notifications;
  private final PullRequestGateway pullRequests;
  private final BadgeQueue badges;
  private final Clock clock;
  private final ContributionIdGenerator idGenerator;

  public ProgressService(
      IssueCatalog issueCatalog,
      ContributionRepository contributions,
      NotificationPort notifications,
      PullRequestGateway pullRequests,
      BadgeQueue badges,
      Clock clock,
      ContributionIdGenerator idGenerator) {
    this.issueCatalog = Objects.requireNonNull(issueCatalog, "issueCatalog");
    this.contributions = Objects.requireNonNull(contributions, "contributions");
    this.notifications = Objects.requireNonNull(notifications, "notifications");
    this.pullRequests = Objects.requireNonNull(pullRequests, "pullRequests");
    this.badges = Objects.requireNonNull(badges, "badges");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.idGenerator = Objects.requireNonNull(idGenerator, "idGenerator");
  }

  public Contribution select(String developerId, String issueId) {
    Issue issue =
        issueCatalog
            .findIssue(issueId)
            .orElseThrow(() -> new IssueNotFoundException(issueId));
    if (!issue.isOpen()) {
      throw new IssueClosedException(issueId);
    }
    Optional<Contribution> active = contributions.findActiveByDeveloper(developerId);
    if (active.isPresent()) {
      throw new ActiveContributionExistsException(developerId, active.get().id());
    }

    Contribution contribution =
        Contribution.select(idGenerator.nextId(), developerId, issueId, clock.instant());
    contributions.save(contribution);
    notifications.send(
        notification(contribution, "Issue added to your progress. The guide is ready when you are."));
    return contribution;
  }

  public Contribution attachPullRequest(String developerId, String contributionId, String pullRequestUrl) {
    Contribution contribution = requireOwned(developerId, contributionId);
    boolean changed =
        contribution.attachPullRequest(pullRequestUrl, TransitionSource.MANUAL, clock.instant());
    if (changed) {
      afterMilestone(contribution, "Moved to PR Open.");
    }
    return contribution;
  }

  public Contribution syncPullRequest(String developerId, String contributionId) {
    Contribution contribution = requireOwned(developerId, contributionId);
    String url =
        contribution
            .pullRequestUrl()
            .orElseThrow(
                () ->
                    new DomainException(
                        "PR_URL_REQUIRED", "Attach a pull request before asking GitHub to sync"));
    PullRequest pullRequest = pullRequests.fetch(url);
    boolean changed = contribution.applyPullRequest(pullRequest, clock.instant());
    if (changed) {
      afterMilestone(contribution, "Synced from GitHub.");
    }
    return contribution;
  }

  public Contribution markMerged(String developerId, String contributionId) {
    return transition(
        developerId,
        contributionId,
        (contribution, at) -> contribution.markMerged(TransitionSource.MANUAL, at),
        "Marked as merged by the developer.");
  }

  public Contribution requestChanges(String developerId, String contributionId) {
    return transition(
        developerId,
        contributionId,
        (contribution, at) -> contribution.requestChanges(TransitionSource.MANUAL, at),
        "Review changes requested.");
  }

  public Contribution pause(String developerId, String contributionId) {
    return transition(
        developerId,
        contributionId,
        (contribution, at) -> contribution.pause(TransitionSource.MANUAL, at),
        "Paused. Resume when you are ready.");
  }

  public Contribution resume(String developerId, String contributionId) {
    return transition(
        developerId,
        contributionId,
        (contribution, at) -> contribution.resume(TransitionSource.MANUAL, at),
        "Resumed.");
  }

  private Contribution transition(
      String developerId,
      String contributionId,
      TransitionAction action,
      String message) {
    Contribution contribution = requireOwned(developerId, contributionId);
    boolean changed = action.apply(contribution, clock.instant());
    if (changed) {
      afterMilestone(contribution, message);
    }
    return contribution;
  }

  /**
   * Persists, notifies and awards badges for a changed contribution. Keeping this in
   * one place is what lets the tests verify the collaboration messages in order.
   */
  private void afterMilestone(Contribution contribution, String message) {
    contributions.save(contribution);
    notifications.send(notification(contribution, message));
    if (contribution.status() == ContributionStatus.PR_OPEN
        || contribution.status() == ContributionStatus.MERGED) {
      badges.enqueue(
          new BadgeAward(
              contribution.developerId(), contribution.id(), contribution.status()));
    }
  }

  private Contribution requireOwned(String developerId, String contributionId) {
    Contribution contribution =
        contributions
            .findById(contributionId)
            .orElseThrow(() -> new ContributionNotFoundException(contributionId));
    if (!contribution.developerId().equals(developerId)) {
      throw new ContributionNotFoundException(contributionId);
    }
    return contribution;
  }

  private Notification notification(Contribution contribution, String message) {
    return new Notification(
        contribution.developerId(),
        contribution.id(),
        contribution.issueId(),
        contribution.status(),
        message);
  }

  @FunctionalInterface
  private interface TransitionAction {
    boolean apply(Contribution contribution, Instant at);
  }
}
