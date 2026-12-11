package io.openpath.qa.progress;

/** The message queued for the gamification worker when a milestone is reached. */
public record BadgeAward(String developerId, String contributionId, ContributionStatus status) {}
