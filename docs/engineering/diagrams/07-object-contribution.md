# 07 — Object diagram: contribution at selection time

This is the object snapshot used by the JUnit suite. Mermaid has no dedicated
object-diagram type, so the diagram is drawn as a flowchart with UML object
notation (`name : Type`) and the slots are listed below it. The values are the
same constants in `qa/java-domain/src/test/java/io/openpath/qa/progress/fixture/ObjectDiagramFixture.java`.

```mermaid
flowchart LR
  dev["dev-1 : Developer<br/>displayName = Ada Lovelace"]
  con["con-100 : Contribution<br/>status = IN_PROGRESS<br/>prUrl = null<br/>mergedAt = null"]
  issue["acme/widgets#42 : Issue<br/>title = Add a migration guide<br/>state = OPEN"]
  repo["acme/widgets : Repository<br/>owner = acme<br/>name = widgets"]
  pr["pull/77 : PullRequest<br/>url = https://github.com/acme/widgets/pull/77<br/>state = OPEN"]
  svc["progressService : ProgressService"]

  dev -- owns --> con
  con -- tracks --> issue
  issue -- belongsTo --> repo
  con -. references when PR_OPEN .-> pr
  svc -. orchestrates .-> con
  svc -. uses .-> repo
```

## Object slots

| Object | Class | Slots |
|---|---|---|
| `dev-1` | `Developer` | `id = dev-1`, `displayName = Ada Lovelace` |
| `con-100` | `Contribution` | `id = con-100`, `developerId = dev-1`, `issueId = acme/widgets#42`, `status = IN_PROGRESS`, `prUrl = null`, `mergedAt = null` |
| `acme/widgets#42` | `Issue` | `id = acme/widgets#42`, `title = Add a migration guide`, `repository = acme/widgets`, `state = OPEN` |
| `acme/widgets` | `Repository` | `owner = acme`, `name = widgets` |
| `pull/77` | `PullRequest` | `url = https://github.com/acme/widgets/pull/77`, `state = OPEN` |
| `progressService` | `ProgressService` | stateless service; holds the ports below |

## Ports (the seams that become Mockito mocks)

| Port | Role in the object diagram | Production twin |
|---|---|---|
| `IssueCatalog` | reads the cached issue candidate | `PrismaService.githubIssue` / discovery cache |
| `ContributionRepository` | persists the aggregate | `PrismaService.selection` |
| `NotificationPort` | writes the in-app notification | `NotificationsService.create` |
| `BadgeQueue` | enqueues the gamification job | `QueueService.add(QUEUES.gamification, …)` |
| `PullRequestGateway` | returns the GitHub PR snapshot | `GithubService.pullStatus` |

## Why these objects

They are exactly the nouns that take part in the progress state machine:
`Developer`, `Contribution`, `Issue`, `Repository` and `PullRequest`. The
service is the boundary through which every collaboration-diagram message
passes, so no test needs a database or a network call.

## Traceability

| Object diagram element | Code | Test fixture |
|---|---|---|
| `Developer`, `Repository`, `Issue`, `PullRequest` | `qa/java-domain/src/main/java/io/openpath/qa/progress/*.java` | `ObjectDiagramFixture` |
| `Contribution` | `Contribution.java` | `contributionIn(status)`, `pausedWithPullRequest()` |
| `ProgressService` | `ProgressService.java` | `ProgressServiceTest` |
| `NotificationPort`, `BadgeQueue`, `PullRequestGateway` | same package | `@Mock` fields |
