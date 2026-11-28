package io.openpath.qa.progress;

/**
 * Returned for both "missing" and "owned by somebody else" so the API does not leak
 * the existence of another developer's contribution.
 */
public class ContributionNotFoundException extends DomainException {

  public ContributionNotFoundException(String contributionId) {
    super("CONTRIBUTION_NOT_FOUND", "Contribution " + contributionId + " was not found");
  }
}
