package io.openpath.qa.progress;

import java.util.regex.Pattern;

/**
 * The GitHub pull-request snapshot returned by the required interface
 * {@code IGitHubAPI}. In the collaboration diagram this is the reply to
 * {@code pullRequests.fetch(url)}.
 */
public record PullRequest(String url, State state) {

  private static final Pattern GITHUB_PR =
      Pattern.compile("^https://github\\.com/[\\w.-]+/[\\w.-]+/pull/\\d+$");

  public enum State {
    OPEN,
    CHANGES_REQUESTED,
    MERGED
  }

  public PullRequest {
    if (!isValidUrl(url)) {
      throw new InvalidPullRequestUrlException(url);
    }
    if (state == null) {
      throw new IllegalArgumentException("pull request state is required");
    }
  }

  public static boolean isValidUrl(String url) {
    return url != null && GITHUB_PR.matcher(url).matches();
  }
}
