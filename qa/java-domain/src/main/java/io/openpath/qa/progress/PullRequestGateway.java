package io.openpath.qa.progress;

/** Required interface: GitHub pull-request lookup. Mocked in {@code ProgressServiceTest}. */
public interface PullRequestGateway {

  PullRequest fetch(String pullRequestUrl);
}
