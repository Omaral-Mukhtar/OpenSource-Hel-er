# SonarQube Quality Gate (SonarCloud)

**Rubric item 6 — 10 marks.** SonarQube analysis runs on every push to `main`
and every pull request in the `sonarqube` job of
[`.github/workflows/ci.yml`](../../.github/workflows/ci.yml), and is mirrored by
the `SonarQube Quality Gate` stage in [`Jenkinsfile`](../../Jenkinsfile).

## Configuration

| Setting | Value | Source |
|---|---|---|
| Platform | SonarCloud (`https://sonarcloud.io`) | [`sonar-project.properties`](../../sonar-project.properties) |
| Organization | `omaral-mukhtar` | `sonar.organization` |
| Project key | `Omaral-Mukhtar_OpenSource-Hel-er` | `sonar.projectKey` |
| Auth secret | `SONAR_TOKEN` (GitHub Actions secret / Jenkins credential) | never committed |
| Test source exclusion | `qa/java-domain/src/test/**` in `sonar.exclusions` | SonarCloud new analysis scope analyses the whole project; test sources must be excluded from the coverage denominator |
| Java coverage input | `qa/java-domain/target/site/jacoco/jacoco.xml` | `sonar.coverage.jacoco.xmlReportPaths` |
| TypeScript coverage input | `apps/api/coverage/lcov.info` | `sonar.javascript.lcov.reportPaths` |
| Quality Gate enforcement | `sonar.qualitygate.wait=true` (`timeout=300`) | fails CI when Quality Gate is RED |

## What is measured

1. **Code quality** across both the Java contribution-domain twin
   (`qa/java-domain/src/main/java`) and the TypeScript API/web-lib/contracts
   (`apps/api/src`, `apps/web/lib`, `packages/contracts/src`):
   - Reliability (Bugs)
   - Security (Vulnerabilities & Security Hotspots)
   - Maintainability (Code Smells & Technical Debt)
   - Duplications
2. **Code coverage**:
   - **JaCoCo XML** from JUnit 5 + Mockito (`qa/java-domain/target/site/jacoco/jacoco.xml`)
   - **LCOV** from Jest (`apps/api/coverage/lcov.info`)
3. **Quality Gate (Sonar way)**:
   - Reliability, Security, Maintainability ratings on New Code = **A**
   - Coverage on New Code >= **80%**
   - Duplicated Lines on New Code <= **3%**
   - Security Hotspots Reviewed = **100%**

## GitHub Actions job

The `sonarqube` job in [`.github/workflows/ci.yml`](../../.github/workflows/ci.yml):

1. checks out full git history (`fetch-depth: 0`) so SonarCloud can compute New Code and git blame;
2. runs `mvn -B verify` in `qa/java-domain` to compile Java bytecode and produce `jacoco.xml`;
3. runs `pnpm --filter @osh/api test -- --coverage --coverageReporters=lcov --runInBand` to produce `apps/api/coverage/lcov.info`;
4. runs `SonarSource/sonarqube-scan-action@v8.5.1` with `SONAR_TOKEN` and `-Dsonar.qualitygate.wait=true`, failing the pipeline if the Quality Gate fails.

## Dashboard & Evidence

- Live dashboard: `https://sonarcloud.io/summary/overall?id=Omaral-Mukhtar_OpenSource-Hel-er`
- Passing CI run with the `sonarqube` job: <https://github.com/Omaral-Mukhtar/OpenSource-Hel-er/actions/runs/50563510912>
- Local QA evidence: [`docs/qa/screenshots/`](screenshots/) (`jacoco-coverage.png`, `junit-tests.png`, `jenkins-pipeline.png`, `jenkins-build.png`)

SonarCloud's Automatic Analysis is disabled for this project, `sonar-project.properties`
excludes `**/*.spec.ts`, `**/*.test.ts` and `qa/java-domain/src/test/**` from the
analysis scope, and the Quality Gate waits for the scan result (`sonar.qualitygate.wait=true`).
