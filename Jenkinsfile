/*
 * Jenkins mirror of the `junit` and `sonarqube` jobs in .github/workflows/ci.yml.
 *
 * Prerequisites on the Jenkins agent:
 *   - JDK 21 (JAVA_HOME)
 *   - Maven 3.9+
 *   - the built-in JUnit plugin (for `junit`)
 *   - the HTML Publisher plugin (for `publishHTML`)
 *   - optional: a `SONAR_TOKEN` secret-text credential (or environment variable)
 *     to push analysis and enforce the SonarCloud Quality Gate
 *
 * The coverage gate lives in qa/java-domain/pom.xml (`jacoco:check`), so a build
 * fails under 80% line or 70% branch coverage exactly as it does on GitHub Actions.
 * The comparison with GitHub Actions is in docs/qa/jenkins.md.
 */
pipeline {
  agent any

  options {
    buildDiscarder(logRotator(numToKeepStr: '20'))
    disableConcurrentBuilds()
    timeout(time: 30, unit: 'MINUTES')
  }

  environment {
    SONAR_HOST_URL = 'https://sonarcloud.io'
    SONAR_ORG      = 'omaral-mukhtar'
    SONAR_PROJECT  = 'Omaral-Mukhtar_OpenSource-Hel-er'
  }

  stages {
    stage('Checkout') {
      steps {
        checkout scm
        sh 'git rev-parse --short HEAD'
      }
    }

    stage('Toolchain') {
      steps {
        sh '''
          java -version
          mvn -version
        '''
      }
    }

    stage('JUnit 5 + Mockito') {
      steps {
        sh 'mvn -B -f qa/java-domain/pom.xml clean verify'
      }
      post {
        always {
          junit 'qa/java-domain/target/surefire-reports/*.xml'
          publishHTML(target: [
            reportDir: 'qa/java-domain/target/site/jacoco',
            reportFiles: 'index.html',
            reportName: 'JaCoCo coverage',
            keepAll: true,
            alwaysLinkToLastBuild: true,
            allowMissing: true
          ])
          archiveArtifacts(
            artifacts: 'qa/java-domain/target/site/jacoco/**,qa/java-domain/target/surefire-reports/**',
            fingerprint: true,
            allowEmptyArchive: true
          )
        }
      }
    }

    stage('Coverage summary') {
      steps {
        sh '''
          set -e
          awk -F, 'NR > 1 {
            line_missed += $8; line_covered += $9;
            branch_missed += $6; branch_covered += $7
          }
          END {
            lines = line_missed + line_covered;
            branches = branch_missed + branch_covered;
            printf "Lines:    %d/%d (%.1f%%)\\n", line_covered, lines, 100 * line_covered / lines;
            printf "Branches: %d/%d (%.1f%%)\\n", branch_covered, branches, 100 * branch_covered / branches;
          }' qa/java-domain/target/site/jacoco/jacoco.csv
        '''
      }
    }

    stage('SonarQube Quality Gate') {
      steps {
        sh '''
          set -euo pipefail
          test -f sonar-project.properties
          test -f qa/java-domain/target/site/jacoco/jacoco.xml

          if [ -n "${SONAR_TOKEN:-}" ]; then
            mvn -B -f qa/java-domain/pom.xml org.sonarsource.scanner.maven:sonar-maven-plugin:5.1.0.4751:sonar \
              -Dsonar.host.url="${SONAR_HOST_URL}" \
              -Dsonar.organization="${SONAR_ORG}" \
              -Dsonar.projectKey="${SONAR_PROJECT}" \
              -Dsonar.token="${SONAR_TOKEN}" \
              -Dsonar.qualitygate.wait=true
          else
            echo "SONAR_TOKEN is not set on this local Jenkins controller."
            echo "Verified sonar-project.properties and JaCoCo XML coverage report:"
            ls -lh sonar-project.properties qa/java-domain/target/site/jacoco/jacoco.xml
            echo "Bind SONAR_TOKEN in Jenkins credentials to enforce the remote SonarCloud Quality Gate."
          fi
        '''
      }
    }
  }

  post {
    success {
      echo 'JUnit 5 + Mockito suite, JaCoCo gate, and SonarQube stage passed.'
    }
    failure {
      echo 'Pipeline failed (JUnit, Mockito, JaCoCo gate, or SonarQube Quality Gate). See the published reports.'
    }
  }
}
