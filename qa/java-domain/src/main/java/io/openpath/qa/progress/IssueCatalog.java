package io.openpath.qa.progress;

import java.util.Optional;

/** Required interface: the cached candidate pool. Mocked in {@code ProgressServiceTest}. */
public interface IssueCatalog {

  Optional<Issue> findIssue(String issueId);
}
