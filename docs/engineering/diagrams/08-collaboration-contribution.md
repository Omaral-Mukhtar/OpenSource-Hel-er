# 08 — Collaboration diagram: selecting, attaching a PR and syncing

The collaboration view shows **which object sends which message**. Every
outgoing arrow is an interface, so every arrow becomes a Mockito mock in
`ProgressServiceTest`. The internal `Contribution` calls are asserted through the
aggregate's state and event list.

```mermaid
sequenceDiagram
  autonumber
  actor Dev as dev : Developer
  participant Svc as progressService : ProgressService
  participant Issues as issueCatalog : IssueCatalog
  participant Repo as contributions : ContributionRepository
  participant Con as con-100 : Contribution
  participant Notify as notifications : NotificationPort
  participant Badge as badges : BadgeQueue
  participant PRs as pullRequests : PullRequestGateway

  Dev->>Svc: select(issueId)
  Svc->>Issues: findIssue(issueId)
  Issues-->>Svc: Issue
  Svc->>Repo: findActiveByDeveloper(developerId)
  Repo-->>Svc: Optional.empty()
  Svc->>Con: select(id, developerId, issueId, now)
  Svc->>Repo: save(contribution)
  Svc->>Notify: send(Notification IN_PROGRESS)

  Dev->>Svc: attachPullRequest(contributionId, prUrl)
  Svc->>Repo: findById(contributionId)
  Repo-->>Svc: con-100
  Svc->>Con: attachPullRequest(prUrl, MANUAL, now)
  Svc->>Repo: save(contribution)
  Svc->>Notify: send(Notification PR_OPEN)
  Svc->>Badge: enqueue(BadgeAward PR_OPEN)

  Dev->>Svc: syncPullRequest(contributionId)
  Svc->>Repo: findById(contributionId)
  Repo-->>Svc: con-100
  Svc->>PRs: fetch(prUrl)
  PRs-->>Svc: PullRequest(state)
  Svc->>Con: applyPullRequest(pullRequest, now)
  alt PR merged
    Con-->>Svc: MERGED
    Svc->>Repo: save(contribution)
    Svc->>Notify: send(Notification MERGED)
    Svc->>Badge: enqueue(BadgeAward MERGED)
  else PR open
    Con-->>Svc: PR_OPEN (or no-op)
    Svc->>Repo: save(contribution) when changed
    Svc->>Notify: send(Notification PR_OPEN)
  else changes requested
    Con-->>Svc: IN_PROGRESS
    Svc->>Repo: save(contribution)
    Svc->>Notify: send(Notification IN_PROGRESS)
  end

  Note over Svc,Con: Invalid edge (for example MERGED -> PAUSED)<br/>throws InvalidTransitionException<br/>and sends no save, notification or badge.
```

## Messages → mocks → assertions

| # | Message | Receiver | Test that verifies it |
|---:|---|---|---|
| 1 | `findIssue(issueId)` | `IssueCatalog` | `selectSavesAndNotifies`, `selectRejectsClosedIssue` |
| 2 | `findActiveByDeveloper(developerId)` | `ContributionRepository` | `selectRejectsSecondActiveContribution` |
| 3 | `save(contribution)` | `ContributionRepository` | every success test |
| 4 | `send(notification)` | `NotificationPort` | every changed-state test |
| 5 | `enqueue(award)` | `BadgeQueue` | PR Open and Merged tests; `never()` on pause/resume |
| 6 | `fetch(prUrl)` | `PullRequestGateway` | `syncMergedPullRequest`, `syncChangesRequested` |
| 7 | `attachPullRequest(...)` | `Contribution` | `ContributionStateMachineTest.attachPullRequestMovesToPrOpen` |
| 8 | `applyPullRequest(...)` | `Contribution` | all `applyPullRequest` tests |
| 9 | `findById(contributionId)` | `ContributionRepository` | ownership and unknown-id tests |

## Invalid collaboration paths

| Attempt | Expected result | Test |
|---|---|---|
| closed issue → select | `IssueClosedException`, no save/notify | `selectRejectsClosedIssue` |
| second active issue → select | `ActiveContributionExistsException`, no save | `selectRejectsSecondActiveContribution` |
| non-GitHub URL → attach | `InvalidPullRequestUrlException`, no save | `attachPullRequestRejectsInvalidUrl` |
| other developer's id → any write | `ContributionNotFoundException`, no save | `attachPullRequestRejectsAnotherDeveloper` |
| PAUSED + open PR → sync | `InvalidTransitionException`, no save/notify/badge | `syncPausedContributionRejected` |
| MERGED → pause | `ALREADY_MERGED`, no save/notify/badge | `mergedCannotMoveBackwards` |
| merged contribution + changes requested | `InvalidTransitionException`, URL unchanged | `mergedContributionRejectsChangesRequested` |

The full 4 × 4 matrix is checked by
`ContributionStateMachineTest.everyEdgeIsCovered`; see
[`docs/qa/junit-mockito.md`](../../qa/junit-mockito.md) for the table.
