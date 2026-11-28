package io.openpath.qa.progress;

/** Mirrors the contract's GitHub pull-request URL regex. */
public class InvalidPullRequestUrlException extends DomainException {

  public InvalidPullRequestUrlException(String url) {
    super(
        "INVALID_PR_URL",
        "Invalid pull request URL '"
            + url
            + "'. Use a GitHub pull request URL, for example https://github.com/acme/widgets/pull/77");
  }
}
