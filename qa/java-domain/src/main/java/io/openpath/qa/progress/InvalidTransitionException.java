package io.openpath.qa.progress;

/** A transition that the state diagram does not allow, including every move out of MERGED. */
public class InvalidTransitionException extends DomainException {

  private final ContributionStatus from;
  private final ContributionStatus to;

  public InvalidTransitionException(String contributionId, ContributionStatus from, ContributionStatus to) {
    super(
        from == ContributionStatus.MERGED ? "ALREADY_MERGED" : "INVALID_TRANSITION",
        "Contribution " + contributionId + " cannot move from " + from + " to " + to);
    this.from = from;
    this.to = to;
  }

  public ContributionStatus from() {
    return from;
  }

  public ContributionStatus to() {
    return to;
  }
}
