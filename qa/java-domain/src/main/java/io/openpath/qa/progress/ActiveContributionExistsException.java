package io.openpath.qa.progress;

/** One developer may hold only one IN_PROGRESS or PR_OPEN contribution at a time. */
public class ActiveContributionExistsException extends DomainException {

  public ActiveContributionExistsException(String developerId, String activeContributionId) {
    super(
        "ACTIVE_ISSUE_EXISTS",
        "Developer " + developerId + " already has active contribution " + activeContributionId);
  }
}
