# Jenkins pipeline

**Rubric item 7 — 15 marks.** The root [`Jenkinsfile`](../../Jenkinsfile)
implements the same unit-test, coverage, and SonarQube Quality Gate pipeline as
the `junit` and `sonarqube` jobs in
[`.github/workflows/ci.yml`](../../.github/workflows/ci.yml).

## Scope

This Jenkinsfile mirrors the **JUnit 5 + Mockito + JaCoCo + SonarQube Quality
Gate** pipeline introduced by rubric items 5 and 6. The rest of the product CI
(lint/typecheck, Node unit tests, integration tests, Docker matrix, GHCR) stays
in GitHub Actions; the two systems can run side by side without duplicating
deployment permissions.

## Stages

| Stage | What it does | Failure behaviour |
|---|---|---|
| `Checkout` | `checkout scm`, prints the short SHA | stops the build |
| `Toolchain` | prints `java -version` and `mvn -version` | stops the build with a clear missing-tool message |
| `JUnit 5 + Mockito` | `mvn -B -f qa/java-domain/pom.xml clean verify` | fails on a test failure or a coverage-gate breach |
| `Coverage summary` | prints line and branch totals from `jacoco.csv` | fails if the CSV is missing (the previous stage did not produce data) |
| `SonarQube Quality Gate` | runs Maven SonarScanner with `-Dsonar.qualitygate.wait=true` when `SONAR_TOKEN` is bound (or verifies `sonar-project.properties` + `jacoco.xml` offline) | fails if `sonar-project.properties`/JaCoCo XML is missing or the SonarCloud Quality Gate fails |

Post actions on the test stage:

- `junit` publishes `target/surefire-reports/*.xml` to the **Test Result** page;
- `publishHTML` publishes **JaCoCo coverage** (`target/site/jacoco/index.html`);
- `archiveArtifacts` keeps the XML and HTML reports with the build.

The gate itself is `jacoco:check` in `qa/java-domain/pom.xml` (80% line, 70%
branch). GitHub Actions and Jenkins therefore fail under the same threshold; the
threshold is not duplicated in Groovy.

## Jenkins agent prerequisites

The Jenkinsfile uses plain `sh` steps so it works on a normal Jenkins agent or a
container agent:

- JDK 21 on `PATH` / `JAVA_HOME`;
- Maven 3.9+ on `PATH`;
- Jenkins **JUnit** plugin (built in);
- Jenkins **HTML Publisher** plugin;
- network access to Maven Central on the first build (or a populated `~/.m2`).

For a quick local controller:

```bash
docker run --rm -p 8080:8080 -p 50000:50000 \
  -v jenkins_home:/var/jenkins_home \
  jenkins/jenkins:lts-jdk21
```

Install the HTML Publisher plugin in **Manage Jenkins → Plugins**, create a
Pipeline job from SCM, and point it at this repository. The build agent needs
JDK 21 and Maven; a Maven container agent can be used instead:

```groovy
agent {
  docker {
    image 'maven:3.9-eclipse-temurin-21'
    args '-v $HOME/.m2:/root/.m2'
  }
}
```

## GitHub Actions vs Jenkins

| Concern | GitHub Actions (`ci.yml`) | Jenkins (`Jenkinsfile`) |
|---|---|---|
| Definition | YAML workflow in `.github/workflows/` | Groovy DSL in the repository root |
| Execution | GitHub-hosted `ubuntu-latest` runner | Any agent/container the controller labels |
| Trigger | `push` / `pull_request` with path filters | SCM polling or webhook; `disableConcurrentBuilds` |
| Tool setup | `actions/setup-java@v4` installs Temurin 21 and caches Maven | Preinstalled JDK/Maven, or a Maven Docker agent |
| Test command | `mvn -B verify` | `mvn -B -f qa/java-domain/pom.xml clean verify` |
| Test report | Surefire XML uploaded as an artifact + step summary | `junit` step fills the Test Result page |
| Coverage report | JaCoCo HTML/XML uploaded as an artifact | `publishHTML` + `archiveArtifacts` |
| Coverage gate | `jacoco:check` in `pom.xml` | Same `jacoco:check`; no duplicate threshold |
| SonarQube gate | `SonarSource/sonarqube-scan-action@v8.5.1` (`-Dsonar.qualitygate.wait=true`) | Maven `sonar-maven-plugin` (`-Dsonar.qualitygate.wait=true`) |
| Caching | `cache: maven` in `setup-java` | `~/.m2` on the agent, or a mounted volume |
| Concurrency | `concurrency` group per ref | `disableConcurrentBuilds()` |
| Secrets | GitHub encrypted secret `SONAR_TOKEN` / `GITHUB_TOKEN` | Jenkins credentials store (`SONAR_TOKEN`) |
| Maintenance | No controller to patch; hosted runners | Controller, plugins and agents must be patched |
| Cost | Free minutes for public repos, then per-minute | Self-hosted infrastructure and maintenance |
| Best fit | Public repository, PR checks, GHCR publishing | Existing Jenkins estate, custom agents, on-prem data |

**Short version:** GitHub Actions is the lower-maintenance choice for this
public repository and already owns the PR checks and GHCR publishing. Jenkins is
useful when an organisation already has a controller, custom agents or network
restrictions; the same Maven command and JaCoCo gate make the two pipelines
behaviourally equivalent for this suite.

## Evidence

- Jenkins job page (green build, 48 tests, coverage link):
  [`screenshots/jenkins-pipeline.png`](screenshots/jenkins-pipeline.png)
- Jenkins build page (revision, duration, `Tests (no failures)`, JaCoCo link):
  [`screenshots/jenkins-build.png`](screenshots/jenkins-build.png)
- The same local test run as GitHub Actions:
  [`screenshots/junit-tests.png`](screenshots/junit-tests.png)

The screenshots were taken from a local Jenkins 2.580.2 controller running the
actual `Jenkinsfile` against a clone of this working tree. Build numbers and the
local revision SHA are specific to that reproduction; the stages and the Maven
command are the ones in the file.
