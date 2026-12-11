package io.openpath.qa.progress;

public class IssueNotFoundException extends DomainException {

  public IssueNotFoundException(String issueId) {
    super("ISSUE_NOT_FOUND", "Issue " + issueId + " is not in the candidate pool");
  }
}
