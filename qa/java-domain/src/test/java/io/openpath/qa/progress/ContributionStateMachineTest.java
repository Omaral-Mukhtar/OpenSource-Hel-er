package io.openpath.qa.progress;

import static io.openpath.qa.progress.fixture.ObjectDiagramFixture.CONTRIBUTION_ID;
import static io.openpath.qa.progress.fixture.ObjectDiagramFixture.NOW;
import static io.openpath.qa.progress.fixture.ObjectDiagramFixture.PR_URL;
import static io.openpath.qa.progress.fixture.ObjectDiagramFixture.contributionIn;
import static io.openpath.qa.progress.fixture.ObjectDiagramFixture.inProgress;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.openpath.qa.progress.fixture.ObjectDiagramFixture;
import java.util.Arrays;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * One parameterized test covers all 16 (from, to) pairs, so a newly added status
 * cannot silently skip the transition matrix. The remaining tests pin the named
 * edges and the side effects that the state diagram promises.
 */
class ContributionStateMachineTest {

  static Stream<Arguments> everyStatusPair() {
    return Arrays.stream(ContributionStatus.values())
        .flatMap(
            from ->
                Arrays.stream(ContributionStatus.values())
                    .map(to -> Arguments.of(from, to)));
  }

  @ParameterizedTest(name = "{0} -> {1}")
  @MethodSource("everyStatusPair")
  @DisplayName("every edge in the 4x4 transition matrix is allowed or rejected")
  void everyEdgeIsCovered(ContributionStatus from, ContributionStatus to) {
    Contribution contribution = contributionIn(from);
    boolean expectedChange = from != to && from.canTransitionTo(to);

    if (from == to || expectedChange) {
      boolean changed =
          contribution.transitionTo(to, TransitionSource.MANUAL, NOW);
      assertEquals(expectedChange, changed, "changed flag for " + from + " -> " + to);
      assertEquals(to, contribution.status());
    } else {
      InvalidTransitionException error =
          assertThrows(
              InvalidTransitionException.class,
              () -> contribution.transitionTo(to, TransitionSource.MANUAL, NOW),
              from + " -> " + to + " must be rejected");
      assertEquals(from, error.from());
      assertEquals(to, error.to());
      assertEquals(from, contribution.status(), "a rejected edge must not mutate the aggregate");
    }
  }

  @Test
  @DisplayName("selection creates the contribution in IN_PROGRESS and records the first event")
  void selectionStartsInProgress() {
    Contribution contribution = inProgress();

    assertEquals(CONTRIBUTION_ID, contribution.id());
    assertEquals(ContributionStatus.IN_PROGRESS, contribution.status());
    assertTrue(contribution.pullRequestUrl().isEmpty());
    assertTrue(contribution.mergedAt().isEmpty());
    assertEquals(1, contribution.events().size());
    assertEquals(ContributionStatus.IN_PROGRESS, contribution.events().get(0).status());
    assertEquals(TransitionSource.MANUAL, contribution.events().get(0).source());
  }

  @Test
  @DisplayName("attaching a pull request moves IN_PROGRESS to PR_OPEN and stores the URL")
  void attachPullRequestMovesToPrOpen() {
    Contribution contribution = inProgress();

    assertTrue(contribution.attachPullRequest(PR_URL, TransitionSource.MANUAL, NOW));

    assertEquals(ContributionStatus.PR_OPEN, contribution.status());
    assertEquals(PR_URL, contribution.pullRequestUrl().orElseThrow());
    assertEquals(2, contribution.events().size());
    assertEquals(ContributionStatus.PR_OPEN, contribution.events().get(1).status());
  }

  @Test
  @DisplayName("a non-GitHub URL is rejected before the state changes")
  void invalidPullRequestUrlLeavesStateUntouched() {
    Contribution contribution = inProgress();

    assertThrows(
        InvalidPullRequestUrlException.class,
        () ->
            contribution.attachPullRequest(
                "https://example.com/not-a-pr", TransitionSource.MANUAL, NOW));

    assertEquals(ContributionStatus.IN_PROGRESS, contribution.status());
    assertTrue(contribution.pullRequestUrl().isEmpty());
    assertEquals(1, contribution.events().size());
  }

  @Test
  @DisplayName("PR Open -> IN_PROGRESS is the review-changes edge")
  void requestChangesReturnsToInProgress() {
    Contribution contribution = contributionIn(ContributionStatus.PR_OPEN);

    assertTrue(contribution.requestChanges(TransitionSource.GITHUB_SYNC, NOW));

    assertEquals(ContributionStatus.IN_PROGRESS, contribution.status());
    assertEquals(ContributionStatus.IN_PROGRESS, contribution.events().get(2).status());
    assertEquals(TransitionSource.GITHUB_SYNC, contribution.events().get(2).source());
  }

  @Test
  @DisplayName("pause and resume are the two PAUSED edges")
  void pauseAndResume() {
    Contribution contribution = inProgress();

    assertTrue(contribution.pause(TransitionSource.MANUAL, NOW));
    assertEquals(ContributionStatus.PAUSED, contribution.status());

    assertTrue(contribution.resume(TransitionSource.MANUAL, NOW));
    assertEquals(ContributionStatus.IN_PROGRESS, contribution.status());
  }

  @Test
  @DisplayName("MERGED is terminal: every non-merged target is rejected")
  void mergedIsTerminal() {
    Contribution contribution = contributionIn(ContributionStatus.MERGED);

    for (ContributionStatus target : ContributionStatus.values()) {
      if (target == ContributionStatus.MERGED) {
        assertFalse(contribution.transitionTo(target, TransitionSource.MANUAL, NOW));
      } else {
        assertThrows(
            InvalidTransitionException.class,
            () -> contribution.transitionTo(target, TransitionSource.MANUAL, NOW));
      }
    }

    assertEquals(ContributionStatus.MERGED, contribution.status());
    assertTrue(contribution.mergedAt().isPresent());
  }

  @Test
  @DisplayName("a same-column drop is a no-op, not a new event")
  void sameStatusIsNoOp() {
    Contribution contribution = inProgress();
    int eventsBefore = contribution.events().size();

    assertFalse(contribution.transitionTo(ContributionStatus.IN_PROGRESS, TransitionSource.MANUAL, NOW));

    assertEquals(eventsBefore, contribution.events().size());
  }

  @Test
  @DisplayName("an open PR snapshot moves IN_PROGRESS to PR_OPEN")
  void openSnapshotMovesToPrOpen() {
    Contribution contribution = inProgress();

    assertTrue(contribution.applyPullRequest(ObjectDiagramFixture.openPullRequest(), NOW));

    assertEquals(ContributionStatus.PR_OPEN, contribution.status());
    assertEquals(PR_URL, contribution.pullRequestUrl().orElseThrow());
  }

  @Test
  @DisplayName("an already-open PR is a no-op")
  void openSnapshotOnPrOpenIsNoOp() {
    Contribution contribution = contributionIn(ContributionStatus.PR_OPEN);
    int eventsBefore = contribution.events().size();

    assertFalse(contribution.applyPullRequest(ObjectDiagramFixture.openPullRequest(), NOW));

    assertEquals(eventsBefore, contribution.events().size());
  }

  @Test
  @DisplayName("a merged PR snapshot moves PR_OPEN to MERGED")
  void mergedSnapshotClosesTheContribution() {
    Contribution contribution = contributionIn(ContributionStatus.PR_OPEN);

    assertTrue(contribution.applyPullRequest(ObjectDiagramFixture.mergedPullRequest(), NOW));

    assertEquals(ContributionStatus.MERGED, contribution.status());
    assertEquals(NOW, contribution.mergedAt().orElseThrow());
  }

  @Test
  @DisplayName("a changes-requested PR snapshot moves PR_OPEN back to IN_PROGRESS")
  void changesRequestedSnapshotMovesBack() {
    Contribution contribution = contributionIn(ContributionStatus.PR_OPEN);

    assertTrue(
        contribution.applyPullRequest(ObjectDiagramFixture.changesRequestedPullRequest(), NOW));

    assertEquals(ContributionStatus.IN_PROGRESS, contribution.status());
  }

  @Test
  @DisplayName("an open PR cannot revive a paused contribution")
  void openSnapshotOnPausedIsRejected() {
    Contribution contribution = contributionIn(ContributionStatus.PAUSED);

    assertThrows(
        InvalidTransitionException.class,
        () -> contribution.applyPullRequest(ObjectDiagramFixture.openPullRequest(), NOW));

    assertEquals(ContributionStatus.PAUSED, contribution.status());
    assertTrue(contribution.pullRequestUrl().isEmpty());
  }

  @Test
  @DisplayName("a merged contribution ignores a later changes-requested snapshot")
  void mergedContributionRejectsChangesRequested() {
    Contribution contribution = contributionIn(ContributionStatus.MERGED);

    assertThrows(
        InvalidTransitionException.class,
        () ->
            contribution.applyPullRequest(
                ObjectDiagramFixture.changesRequestedPullRequest(), NOW));

    assertEquals(ContributionStatus.MERGED, contribution.status());
    assertTrue(contribution.pullRequestUrl().isEmpty());
  }
}
