package io.openpath.qa.progress;

public class IssueClosedException extends DomainException {

  public IssueClosedException(String issueId) {
    super("ISSUE_CLOSED", "Issue " + issueId + " is closed; pick another one");
  }
}
