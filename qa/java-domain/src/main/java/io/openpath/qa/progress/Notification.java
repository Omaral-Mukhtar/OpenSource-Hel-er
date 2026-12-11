package io.openpath.qa.progress;

/** The message sent to the in-app notification port. */
public record Notification(
    String developerId,
    String contributionId,
    String issueId,
    ContributionStatus status,
    String message) {}
