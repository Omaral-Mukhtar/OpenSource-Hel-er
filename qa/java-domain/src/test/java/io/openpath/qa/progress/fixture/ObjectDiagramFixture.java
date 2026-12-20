package io.openpath.qa.progress.fixture;

import io.openpath.qa.progress.Contribution;
import io.openpath.qa.progress.ContributionStatus;
import io.openpath.qa.progress.Developer;
import io.openpath.qa.progress.Issue;
import io.openpath.qa.progress.PullRequest;
import io.openpath.qa.progress.Repository;
import io.openpath.qa.progress.TransitionSource;
import java.time.Instant;

/**
 * The object-diagram instances, created once and reused by every test.
 *
 * <p>Object diagram: {@code docs/engineering/diagrams/07-object-contribution.md}.
 * The identifiers below are the same values used in the diagram, so a reader can
 * move from a test failure to the object box without guessing.</p>
 */
public final class ObjectDiagramFixture {

  public static final String DEVELOPER_ID = "dev-1";
  public static final String OTHER_DEVELOPER_ID = "dev-2";
  public static final String CONTRIBUTION_ID = "con-100";
  public static final String ISSUE_ID = "acme/widgets#42";
  public static final String PR_URL = "https://github.com/acme/widgets/pull/77";
  public static final Instant NOW = Instant.parse("2026-11-25T10:15:30Z");

  public static final Developer DEVELOPER = new Developer(DEVELOPER_ID, "Ada Lovelace");
  public static final Repository REPOSITORY = new Repository("acme", "widgets");
  public static final Issue ISSUE =
      new Issue(ISSUE_ID, "Add a migration guide", REPOSITORY, Issue.State.OPEN);
  public static final Issue CLOSED_ISSUE =
      new Issue(ISSUE_ID, "Add a migration guide", REPOSITORY, Issue.State.CLOSED);

  private ObjectDiagramFixture() {}

  /** {@code con-100 : Contribution} in its initial object-diagram state. */
  public static Contribution inProgress() {
    return Contribution.select(CONTRIBUTION_ID, DEVELOPER_ID, ISSUE_ID, NOW);
  }

  /** A contribution owned by dev-1 in the requested state. */
  public static Contribution contributionIn(ContributionStatus status) {
    Contribution contribution = inProgress();
    switch (status) {
      case IN_PROGRESS -> {
        // already there
      }
      case PR_OPEN -> contribution.attachPullRequest(PR_URL, TransitionSource.MANUAL, NOW);
      case PAUSED -> contribution.pause(TransitionSource.MANUAL, NOW);
      case MERGED -> contribution.markMerged(TransitionSource.MANUAL, NOW);
    }
    return contribution;
  }

  /** A paused contribution that already has a pull request, reached by review changes. */
  public static Contribution pausedWithPullRequest() {
    Contribution contribution = inProgress();
    contribution.attachPullRequest(PR_URL, TransitionSource.MANUAL, NOW);
    contribution.requestChanges(TransitionSource.GITHUB_SYNC, NOW);
    contribution.pause(TransitionSource.MANUAL, NOW);
    return contribution;
  }

  /** PR_OPEN created by a direct edge, so it has no URL yet (defensive path). */
  public static Contribution prOpenWithoutUrl() {
    Contribution contribution = inProgress();
    contribution.transitionTo(ContributionStatus.PR_OPEN, TransitionSource.MANUAL, NOW);
    return contribution;
  }

  public static Contribution ownedBy(String developerId) {
    return Contribution.select(CONTRIBUTION_ID, developerId, ISSUE_ID, NOW);
  }

  public static PullRequest openPullRequest() {
    return new PullRequest(PR_URL, PullRequest.State.OPEN);
  }

  public static PullRequest changesRequestedPullRequest() {
    return new PullRequest(PR_URL, PullRequest.State.CHANGES_REQUESTED);
  }

  public static PullRequest mergedPullRequest() {
    return new PullRequest(PR_URL, PullRequest.State.MERGED);
  }
}
