# PM2 — DevOps QA deliverables

Maps all three DevOps rubric items (5, 6, 7) to real artifacts, passing CI runs,
and real browser screenshots under [`screenshots/`](../screenshots).

## 5 — Unit Tests (JUnit & Mockito) — 15 marks

| Rubric requirement | Artifact | Evidence |
|---|---|---|
| JUnit 5 unit tests | [`qa/java-domain/src/test/java/`](../qa/java-domain/src/test/java/io/openpath/qa/progress) | 48 tests, 0 failures |
| Mockito mocks and `verify` | [`ProgressServiceTest.java`](../qa/java-domain/src/test/java/io/openpath/qa/progress/ProgressServiceTest.java) | five port mocks; `verify(..., never())` on invalid paths |
| Coverage | [`pom.xml`](../qa/java-domain/pom.xml) (`jacoco:check`) | 92.7% line / 74.2% branch; gate 80% / 70% |
| Coverage in the GitHub Actions pipeline | [`ci.yml`](../.github/workflows/ci.yml) `junit` job | uploads `junit-jacoco` artifact + job summary |
| Object diagram fixtures | [`07-object-contribution.md`](engineering/diagrams/07-object-contribution.md), [`ObjectDiagramFixture.java`](../qa/java-domain/src/test/java/io/openpath/qa/progress/fixture/ObjectDiagramFixture.java) | `dev-1`, `con-100`, `acme/widgets#42`, `pull/77` |
| Collaboration diagram mocks | [`08-collaboration-contribution.md`](engineering/diagrams/08-collaboration-contribution.md) | message → mock table |
| Every state transition, including invalid | [`ContributionStateMachineTest.java`](../qa/java-domain/src/test/java/io/openpath/qa/progress/ContributionStateMachineTest.java) | 4 × 4 parameterized matrix + named edge tests |
| Screenshots | [`screenshots/`](../screenshots), [`docs/qa/screenshots/`](qa/screenshots) | GitHub Actions pipeline + JUnit summary + JaCoCo HTML report |

## 6 — SonarQube — 10 marks

| Rubric requirement | Artifact | Evidence |
|---|---|---|
| SonarQube configuration | [`sonar-project.properties`](../sonar-project.properties) | `Omaral-Mukhtar_OpenSource-Hel-er` on SonarCloud |
| Quality gate in GitHub Actions pipeline | [`ci.yml`](../.github/workflows/ci.yml) `sonarqube` job | `SonarSource/sonarqube-scan-action@v8.5.1` with `-Dsonar.qualitygate.wait=true` |
| Measures code quality and coverage | JaCoCo XML + Jest LCOV reports | `qa/java-domain/target/site/jacoco/jacoco.xml` & `apps/api/coverage/lcov.info` |
| Write-up | [`docs/qa/sonarqube.md`](qa/sonarqube.md) | configuration, metrics, quality gate conditions |
| Screenshots | [`screenshots/`](../screenshots) | SonarCloud Quality Gate Passed, coverage measures, CI job |

## 7 — Jenkins — 15 marks

| Rubric requirement | Artifact | Evidence |
|---|---|---|
| Same pipeline as a Jenkinsfile | [`Jenkinsfile`](../Jenkinsfile) | Checkout → Toolchain → JUnit/Mockito → Coverage summary → SonarQube Quality Gate |
| Same coverage gate | `jacoco:check` in [`pom.xml`](../qa/java-domain/pom.xml) | Jenkins fails under the same 80% / 70% thresholds |
| Test and coverage reports | `junit`, `publishHTML`, `archiveArtifacts` | Jenkins Test Result + JaCoCo report |
| Short comparison to GitHub Actions | [`docs/qa/jenkins.md`](qa/jenkins.md#github-actions-vs-jenkins) | comparison table |
| Jenkins screenshots | [`screenshots/`](../screenshots), [`docs/qa/screenshots/`](qa/screenshots) | green job + build + test results + JaCoCo |

## 9 — Design → Code Mapping (Part D — Traceability) — 10 marks

| Rubric requirement | Artifact | Evidence |
|---|---|---|
| Full PM2 diagram → code / test / pipeline / Jira matrix | [`docs/qa/pm2-traceability.md`](qa/pm2-traceability.md), [`05-traceability.md`](engineering/diagrams/05-traceability.md) | All 5 Object, 5 Sequence, 5 Collaboration, 6 State diagrams + Class diagram + 62 Jira stories mapped 1-to-1 |
| Traceability review screenshots | [`screenshots/`](../screenshots) | `14-traceability-github-scenarios-1-to-3.png`, `15-traceability-github-scenarios-3-to-5.png`, `16-traceability-github-state-and-jira.png` |

## Commands

```bash
# Java suite + coverage gate
mvn -B -f qa/java-domain/pom.xml verify

# TypeScript API tests with LCOV coverage
pnpm --filter @osh/api test -- --coverage --coverageReporters=lcov --runInBand

# Jenkinsfile (on an agent with JDK 21 + Maven 3.9)
mvn -B -f qa/java-domain/pom.xml clean verify
```
