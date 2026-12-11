# QA — JUnit 5 + Mockito

This folder is a **test-only** module. It does not ship with the product and
does not replace any TypeScript code.

| Path | Purpose |
|---|---|
| `java-domain/pom.xml` | Maven build, Surefire, JaCoCo report + 80/70 gate |
| `java-domain/src/main/java/io/openpath/qa/progress/` | Framework-free twin of the contribution state machine |
| `java-domain/src/test/java/.../fixture/ObjectDiagramFixture.java` | Object-diagram instances |
| `java-domain/src/test/java/.../ContributionStateMachineTest.java` | 4 × 4 transition matrix incl. invalid edges |
| `java-domain/src/test/java/.../ProgressServiceTest.java` | Mockito `verify` for every collaboration message |

Run:

```bash
mvn -B -f qa/java-domain/pom.xml verify
```

Reports:

```text
qa/java-domain/target/surefire-reports/   # JUnit XML
qa/java-domain/target/site/jacoco/        # HTML/XML/CSV coverage
```

Full explanation: [`docs/qa/junit-mockito.md`](../docs/qa/junit-mockito.md).
Jenkins mirror: [`Jenkinsfile`](../Jenkinsfile) and
[`docs/qa/jenkins.md`](../docs/qa/jenkins.md).
