package io.openpath.qa.progress;

import static io.openpath.qa.progress.fixture.ObjectDiagramFixture.CONTRIBUTION_ID;
import static io.openpath.qa.progress.fixture.ObjectDiagramFixture.DEVELOPER_ID;
import static io.openpath.qa.progress.fixture.ObjectDiagramFixture.ISSUE;
import static io.openpath.qa.progress.fixture.ObjectDiagramFixture.ISSUE_ID;
import static io.openpath.qa.progress.fixture.ObjectDiagramFixture.NOW;
import static io.openpath.qa.progress.fixture.ObjectDiagramFixture.OTHER_DEVELOPER_ID;
import static io.openpath.qa.progress.fixture.ObjectDiagramFixture.PR_URL;
import static io.openpath.qa.progress.fixture.ObjectDiagramFixture.contributionIn;
import static io.openpath.qa.progress.fixture.ObjectDiagramFixture.inProgress;
import static io.openpath.qa.progress.fixture.ObjectDiagramFixture.openPullRequest;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.openpath.qa.progress.fixture.ObjectDiagramFixture;
import java.time.Clock;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * The collaboration-diagram messages become Mockito mocks. Each test verifies the
 * exact sequence of messages that leave {@link ProgressService}; no database, HTTP
 * server or GitHub token is involved.
 */
@ExtendWith(MockitoExtension.class)
class ProgressServiceTest {

  @Mock private IssueCatalog issueCatalog;
  @Mock private ContributionRepository contributions;
  @Mock private NotificationPort notifications;
  @Mock private PullRequestGateway pullRequests;
  @Mock private BadgeQueue badges;

  private ProgressService service;

  @BeforeEach
  void setUp() {
    service =
        new ProgressService(
            issueCatalog,
            contributions,
            notifications,
            pullRequests,
            badges,
            Clock.fixed(NOW, ZoneOffset.UTC),
            () -> CONTRIBUTION_ID);
  }

  @Test
  @DisplayName("select: reads the issue, saves IN_PROGRESS, notifies; no badge yet")
  void selectSavesAndNotifies() {
    when(issueCatalog.findIssue(ISSUE_ID)).thenReturn(Optional.of(ISSUE));
    when(contributions.findActiveByDeveloper(DEVELOPER_ID)).thenReturn(Optional.empty());

    Contribution result = service.select(DEVELOPER_ID, ISSUE_ID);

    assertEquals(ContributionStatus.IN_PROGRESS, result.status());
    ArgumentCaptor<Contribution> saved = ArgumentCaptor.forClass(Contribution.class);
    verify(contributions).save(saved.capture());
    assertEquals(CONTRIBUTION_ID, saved.getValue().id());

    verify(notifications)
        .send(
            argThat(
                notification ->
                    notification.developerId().equals(DEVELOPER_ID)
                        && notification.contributionId().equals(CONTRIBUTION_ID)
                        && notification.status() == ContributionStatus.IN_PROGRESS));
    verify(badges, never()).enqueue(any());
  }

  @Test
  @DisplayName("select: a closed issue is rejected before any write or notification")
  void selectRejectsClosedIssue() {
    when(issueCatalog.findIssue(ISSUE_ID))
        .thenReturn(Optional.of(ObjectDiagramFixture.CLOSED_ISSUE));

    assertThrows(IssueClosedException.class, () -> service.select(DEVELOPER_ID, ISSUE_ID));

    verify(contributions, never()).save(any());
    verifyNoInteractions(notifications, badges);
  }

  @Test
  @DisplayName("select: an unknown issue is rejected")
  void selectRejectsUnknownIssue() {
    when(issueCatalog.findIssue(ISSUE_ID)).thenReturn(Optional.empty());

    assertThrows(IssueNotFoundException.class, () -> service.select(DEVELOPER_ID, ISSUE_ID));

    verify(contributions, never()).save(any());
    verifyNoInteractions(notifications, badges);
  }

  @Test
  @DisplayName("select: a developer can hold only one active contribution")
  void selectRejectsSecondActiveContribution() {
    when(issueCatalog.findIssue(ISSUE_ID)).thenReturn(Optional.of(ISSUE));
    when(contributions.findActiveByDeveloper(DEVELOPER_ID))
        .thenReturn(Optional.of(inProgress()));

    assertThrows(
        ActiveContributionExistsException.class, () -> service.select(DEVELOPER_ID, ISSUE_ID));

    verify(contributions, never()).save(any());
    verifyNoInteractions(notifications, badges);
  }

  @Test
  @DisplayName("attachPullRequest: saves, notifies PR_OPEN and enqueues the badge")
  void attachPullRequestNotifiesAndAwardsBadge() {
    Contribution contribution = inProgress();
    when(contributions.findById(CONTRIBUTION_ID)).thenReturn(Optional.of(contribution));

    Contribution result = service.attachPullRequest(DEVELOPER_ID, CONTRIBUTION_ID, PR_URL);

    assertEquals(ContributionStatus.PR_OPEN, result.status());
    verify(contributions).save(contribution);
    verify(notifications)
        .send(argThat(notification -> notification.status() == ContributionStatus.PR_OPEN));
    verify(badges)
        .enqueue(
            argThat(
                award ->
                    award.developerId().equals(DEVELOPER_ID)
                        && award.contributionId().equals(CONTRIBUTION_ID)
                        && award.status() == ContributionStatus.PR_OPEN));
  }

  @Test
  @DisplayName("attachPullRequest: a non-GitHub URL is rejected before persistence")
  void attachPullRequestRejectsInvalidUrl() {
    Contribution contribution = inProgress();
    when(contributions.findById(CONTRIBUTION_ID)).thenReturn(Optional.of(contribution));

    assertThrows(
        InvalidPullRequestUrlException.class,
        () -> service.attachPullRequest(DEVELOPER_ID, CONTRIBUTION_ID, "https://gitlab.com/x/y"));

    verify(contributions, never()).save(any());
    verifyNoInteractions(notifications, badges);
  }

  @Test
  @DisplayName("attachPullRequest: another developer's contribution is invisible")
  void attachPullRequestRejectsAnotherDeveloper() {
    when(contributions.findById(CONTRIBUTION_ID))
        .thenReturn(Optional.of(ObjectDiagramFixture.ownedBy(OTHER_DEVELOPER_ID)));

    assertThrows(
        ContributionNotFoundException.class,
        () -> service.attachPullRequest(DEVELOPER_ID, CONTRIBUTION_ID, PR_URL));

    verify(contributions, never()).save(any());
    verifyNoInteractions(notifications, badges);
  }

  @Test
  @DisplayName("attachPullRequest: an unknown contribution is not found")
  void attachPullRequestRejectsUnknownContribution() {
    when(contributions.findById(CONTRIBUTION_ID)).thenReturn(Optional.empty());

    assertThrows(
        ContributionNotFoundException.class,
        () -> service.attachPullRequest(DEVELOPER_ID, CONTRIBUTION_ID, PR_URL));

    verify(contributions, never()).save(any());
    verifyNoInteractions(notifications, badges);
  }

  @Test
  @DisplayName("sync: a merged GitHub PR saves MERGED, notifies and awards the badge")
  void syncMergedPullRequest() {
    Contribution contribution = contributionIn(ContributionStatus.PR_OPEN);
    when(contributions.findById(CONTRIBUTION_ID)).thenReturn(Optional.of(contribution));
    when(pullRequests.fetch(PR_URL)).thenReturn(ObjectDiagramFixture.mergedPullRequest());

    Contribution result = service.syncPullRequest(DEVELOPER_ID, CONTRIBUTION_ID);

    assertEquals(ContributionStatus.MERGED, result.status());
    verify(pullRequests).fetch(PR_URL);
    verify(contributions).save(contribution);
    verify(notifications)
        .send(argThat(notification -> notification.status() == ContributionStatus.MERGED));
    verify(badges)
        .enqueue(argThat(award -> award.status() == ContributionStatus.MERGED));
  }

  @Test
  @DisplayName("sync: changes requested moves PR_OPEN back to IN_PROGRESS without a badge")
  void syncChangesRequested() {
    Contribution contribution = contributionIn(ContributionStatus.PR_OPEN);
    when(contributions.findById(CONTRIBUTION_ID)).thenReturn(Optional.of(contribution));
    when(pullRequests.fetch(PR_URL))
        .thenReturn(ObjectDiagramFixture.changesRequestedPullRequest());

    Contribution result = service.syncPullRequest(DEVELOPER_ID, CONTRIBUTION_ID);

    assertEquals(ContributionStatus.IN_PROGRESS, result.status());
    verify(contributions).save(contribution);
    verify(notifications)
        .send(argThat(notification -> notification.status() == ContributionStatus.IN_PROGRESS));
    verify(badges, never()).enqueue(any());
  }

  @Test
  @DisplayName("sync: an open PR on a paused contribution is an invalid transition")
  void syncPausedContributionRejected() {
    Contribution contribution = ObjectDiagramFixture.pausedWithPullRequest();
    when(contributions.findById(CONTRIBUTION_ID)).thenReturn(Optional.of(contribution));
    when(pullRequests.fetch(PR_URL)).thenReturn(ObjectDiagramFixture.openPullRequest());

    assertThrows(
        InvalidTransitionException.class,
        () -> service.syncPullRequest(DEVELOPER_ID, CONTRIBUTION_ID));

    verify(contributions, never()).save(any());
    verifyNoInteractions(notifications, badges);
  }

  @Test
  @DisplayName("sync: a contribution without a PR URL cannot ask GitHub for a snapshot")
  void syncRequiresPullRequestUrl() {
    Contribution contribution = ObjectDiagramFixture.prOpenWithoutUrl();
    when(contributions.findById(CONTRIBUTION_ID)).thenReturn(Optional.of(contribution));

    DomainException error =
        assertThrows(
            DomainException.class,
            () -> service.syncPullRequest(DEVELOPER_ID, CONTRIBUTION_ID));

    assertEquals("PR_URL_REQUIRED", error.code());
    verifyNoInteractions(pullRequests, notifications, badges);
  }

  @Test
  @DisplayName("pause: IN_PROGRESS -> PAUSED, notify, no badge")
  void pauseContribution() {
    Contribution contribution = inProgress();
    when(contributions.findById(CONTRIBUTION_ID)).thenReturn(Optional.of(contribution));

    Contribution result = service.pause(DEVELOPER_ID, CONTRIBUTION_ID);

    assertEquals(ContributionStatus.PAUSED, result.status());
    verify(contributions).save(contribution);
    verify(notifications)
        .send(argThat(notification -> notification.status() == ContributionStatus.PAUSED));
    verify(badges, never()).enqueue(any());
  }

  @Test
  @DisplayName("resume: PAUSED -> IN_PROGRESS, notify, no badge")
  void resumeContribution() {
    Contribution contribution = contributionIn(ContributionStatus.PAUSED);
    when(contributions.findById(CONTRIBUTION_ID)).thenReturn(Optional.of(contribution));

    Contribution result = service.resume(DEVELOPER_ID, CONTRIBUTION_ID);

    assertEquals(ContributionStatus.IN_PROGRESS, result.status());
    verify(contributions).save(contribution);
    verify(notifications)
        .send(argThat(notification -> notification.status() == ContributionStatus.IN_PROGRESS));
    verify(badges, never()).enqueue(any());
  }

  @Test
  @DisplayName("requestChanges: PR_OPEN -> IN_PROGRESS, notify, no badge")
  void requestChanges() {
    Contribution contribution = contributionIn(ContributionStatus.PR_OPEN);
    when(contributions.findById(CONTRIBUTION_ID)).thenReturn(Optional.of(contribution));

    Contribution result = service.requestChanges(DEVELOPER_ID, CONTRIBUTION_ID);

    assertEquals(ContributionStatus.IN_PROGRESS, result.status());
    verify(contributions).save(contribution);
    verify(notifications)
        .send(argThat(notification -> notification.status() == ContributionStatus.IN_PROGRESS));
    verify(badges, never()).enqueue(any());
  }

  @Test
  @DisplayName("markMerged: the manual override IN_PROGRESS -> MERGED is allowed")
  void markMergedManually() {
    Contribution contribution = inProgress();
    when(contributions.findById(CONTRIBUTION_ID)).thenReturn(Optional.of(contribution));

    Contribution result = service.markMerged(DEVELOPER_ID, CONTRIBUTION_ID);

    assertEquals(ContributionStatus.MERGED, result.status());
    verify(contributions).save(contribution);
    verify(notifications)
        .send(argThat(notification -> notification.status() == ContributionStatus.MERGED));
    verify(badges)
        .enqueue(argThat(award -> award.status() == ContributionStatus.MERGED));
  }

  @Test
  @DisplayName("markMerged: a merged contribution cannot move backwards")
  void mergedCannotMoveBackwards() {
    Contribution contribution = contributionIn(ContributionStatus.MERGED);
    when(contributions.findById(CONTRIBUTION_ID)).thenReturn(Optional.of(contribution));

    InvalidTransitionException error =
        assertThrows(
            InvalidTransitionException.class,
            () -> service.pause(DEVELOPER_ID, CONTRIBUTION_ID));

    assertEquals("ALREADY_MERGED", error.code());
    verify(contributions, never()).save(any());
    verifyNoInteractions(notifications, badges);
  }

  @Test
  @DisplayName("a same-column drop does not write, notify or badge")
  void sameColumnDropIsNoOp() {
    Contribution contribution = contributionIn(ContributionStatus.PAUSED);
    when(contributions.findById(CONTRIBUTION_ID)).thenReturn(Optional.of(contribution));

    Contribution result = service.pause(DEVELOPER_ID, CONTRIBUTION_ID);

    assertEquals(ContributionStatus.PAUSED, result.status());
    verify(contributions, never()).save(any());
    verifyNoInteractions(notifications, badges);
  }

  @Test
  @DisplayName("sync: an already-open PR is a no-op")
  void syncOpenPrOnPrOpenIsNoOp() {
    Contribution contribution = contributionIn(ContributionStatus.PR_OPEN);
    when(contributions.findById(CONTRIBUTION_ID)).thenReturn(Optional.of(contribution));
    when(pullRequests.fetch(PR_URL)).thenReturn(openPullRequest());

    Contribution result = service.syncPullRequest(DEVELOPER_ID, CONTRIBUTION_ID);

    assertEquals(ContributionStatus.PR_OPEN, result.status());
    verify(contributions, never()).save(any());
    verifyNoInteractions(notifications, badges);
    assertTrue(result.pullRequestUrl().isPresent());
  }
}
