# Unit tests with JUnit 5 and Mockito

**Rubric item 6 — 15 marks.** The suite lives in
[`qa/java-domain/`](../../qa/java-domain) and runs in the `junit` job of
[`.github/workflows/ci.yml`](../../.github/workflows/ci.yml). It is also mirrored
by the root [`Jenkinsfile`](../../Jenkinsfile).

## Why there is a Java module in a TypeScript repository

The product API is NestJS/TypeScript by design (ADR 0001). The course rubric
requires **JUnit and Mockito**, which run on the JVM. Rather than weaken the
requirement with Jest aliases, `qa/java-domain` is a small, framework-free
**behavioural twin** of the contribution state machine:

- it contains no product runtime code, no secrets and no deployment artifact;
- it follows the same states, guards and side effects as
  [`06-progress-state.md`](../engineering/diagrams/06-progress-state.md) and
  `SelectionService.update` / `SyncService.syncProgress`;
- the production TypeScript implementation remains the only one that ships.

The twin is intentionally small: five domain objects, five ports and one
service. That is enough to exercise every edge and every collaboration message
without a database, HTTP server or GitHub token.

## Artifacts

| Artifact | Path |
|---|---|
| Maven project + JaCoCo gate | [`qa/java-domain/pom.xml`](../../qa/java-domain/pom.xml) |
| Domain (`Contribution`, states, ports) | [`qa/java-domain/src/main/java/io/openpath/qa/progress/`](../../qa/java-domain/src/main/java/io/openpath/qa/progress) |
| Object-diagram fixture | [`ObjectDiagramFixture.java`](../../qa/java-domain/src/test/java/io/openpath/qa/progress/fixture/ObjectDiagramFixture.java) |
| State-machine suite | [`ContributionStateMachineTest.java`](../../qa/java-domain/src/test/java/io/openpath/qa/progress/ContributionStateMachineTest.java) |
| Mockito collaboration suite | [`ProgressServiceTest.java`](../../qa/java-domain/src/test/java/io/openpath/qa/progress/ProgressServiceTest.java) |
| Object diagram | [`07-object-contribution.md`](../engineering/diagrams/07-object-contribution.md) |
| Collaboration diagram | [`08-collaboration-contribution.md`](../engineering/diagrams/08-collaboration-contribution.md) |
| Screenshot: test run | [`screenshots/junit-tests.png`](screenshots/junit-tests.png) |
| Screenshot: JaCoCo report | [`screenshots/jacoco-coverage.png`](screenshots/jacoco-coverage.png) |

## Fixtures: objects from the object diagram

Every fixture value is a slot from the object diagram, so a failure points at a
named object rather than an anonymous string.

| Object | Fixture constant | Value |
|---|---|---|
| `dev-1 : Developer` | `DEVELOPER`, `DEVELOPER_ID` | `Ada Lovelace` |
| `con-100 : Contribution` | `inProgress()`, `CONTRIBUTION_ID` | `IN_PROGRESS`, no PR |
| `acme/widgets#42 : Issue` | `ISSUE`, `ISSUE_ID` | open migration-guide issue |
| `acme/widgets : Repository` | `REPOSITORY` | `acme/widgets` |
| `pull/77 : PullRequest` | `openPullRequest()`, `PR_URL` | `https://github.com/acme/widgets/pull/77` |
| `dev-2 : Developer` | `OTHER_DEVELOPER_ID` | ownership/authorization case |

`contributionIn(status)` builds any of the four states along a legal path;
`pausedWithPullRequest()` builds the PAUSED + PR URL case used by the invalid
sync test.

## Mocks: messages from the collaboration diagram

`ProgressServiceTest` uses `@ExtendWith(MockitoExtension.class)`. Each port is a
`@Mock`, and each assertion is a `verify` on the message that leaves the service.

| Collaboration message | Mock | Example verification |
|---|---|---|
| `issueCatalog.findIssue(issueId)` | `IssueCatalog` | `verify(issueCatalog).findIssue(ISSUE_ID)` via the returned value |
| `contributions.findActiveByDeveloper(dev)` | `ContributionRepository` | stubbed to return an active row in the conflict test |
| `contributions.save(contribution)` | `ContributionRepository` | `verify(contributions).save(contribution)` |
| `notifications.send(notification)` | `NotificationPort` | `verify(notifications).send(argThat(n -> n.status() == PR_OPEN))` |
| `badges.enqueue(award)` | `BadgeQueue` | `verify(badges).enqueue(argThat(a -> a.status() == MERGED))` |
| `pullRequests.fetch(prUrl)` | `PullRequestGateway` | `verify(pullRequests).fetch(PR_URL)` |
| `contributions.findById(id)` | `ContributionRepository` | ownership and unknown-id tests |

Negative tests pair `assertThrows` with `verify(..., never())` and
`verifyNoInteractions(...)` so an invalid transition cannot secretly write,
notify or award a badge.

## State transitions: every edge, including invalid ones

`ContributionStateMachineTest.everyEdgeIsCovered` is a
`@ParameterizedTest` over all 4 × 4 pairs. The expected result comes from
`ContributionStatus.canTransitionTo`, the same table used by the aggregate.

| From \ To | `IN_PROGRESS` | `PR_OPEN` | `PAUSED` | `MERGED` |
|---|---|---|---|---|
| `IN_PROGRESS` | no-op | valid | valid | valid (manual override) |
| `PR_OPEN` | valid (review changes) | no-op | **invalid** | valid |
| `PAUSED` | valid (resume) | **invalid** | no-op | **invalid** |
| `MERGED` | **invalid** | **invalid** | **invalid** | no-op |

`MERGED` is terminal; any non-merged target throws `InvalidTransitionException`
with code `ALREADY_MERGED`. The no-op cells are tested separately so a
same-column drop never writes an event, notification or badge.

## Coverage

The build fails under **80% line** or **70% branch** coverage via
`jacoco:check` in [`pom.xml`](../../qa/java-domain/pom.xml). A local
`mvn -B verify` produced:

| Metric | Covered / total | Percentage |
|---|---:|---:|
| Tests | 48 passing, 0 failing | 100% pass |
| Lines | 190 / 205 | 92.7% |
| Branches | 66 / 89 | 74.2% |

`ProgressService` is at 100% line coverage; `Contribution` is at 98.2% line
coverage. The remaining misses are defensive constructor guards on value
objects, not state-machine branches.

## How to run

Local machine with JDK 21 and Maven 3.9:

```bash
mvn -B -f qa/java-domain/pom.xml verify
```

No local Java installation? Use the same command in the Maven container:

```bash
docker run --rm \
  --user "$(id -u):$(id -g)" \
  -e HOME=/tmp \
  -v "$PWD/qa/java-domain:/workspace" \
  -v "/tmp/opencode/m2:/tmp/.m2" \
  -w /workspace \
  maven:3.9-eclipse-temurin-21 \
  mvn -B -Dmaven.repo.local=/tmp/.m2 verify
```

The HTML report is written to
`qa/java-domain/target/site/jacoco/index.html`; Surefire XML is in
`qa/java-domain/target/surefire-reports/`.

## GitHub Actions job

The `junit` job in [`ci.yml`](../../.github/workflows/ci.yml):

1. checks out the repository and installs Temurin 21 with Maven cache;
2. runs `mvn -B verify` in `qa/java-domain` (tests + `jacoco:check`);
3. writes test counts and coverage percentages to the job summary;
4. uploads `surefire-reports/` and `site/jacoco/` as the `junit-jacoco`
   artifact for 14 days.

The workflow path filter includes `qa/**` and `Jenkinsfile`, so a change to the
suite or the Jenkins mirror runs the job.

## Evidence

- Test run (excerpt of the real `mvn -B verify`): [`screenshots/junit-tests.png`](screenshots/junit-tests.png)
- JaCoCo HTML report: [`screenshots/jacoco-coverage.png`](screenshots/jacoco-coverage.png)
- The suite as run by Jenkins: [`screenshots/jenkins-build.png`](screenshots/jenkins-build.png)
