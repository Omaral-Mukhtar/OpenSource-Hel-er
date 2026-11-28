package io.openpath.qa.progress;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

/**
 * The four visible columns of the progress board. IGNORED is deliberately absent:
 * ignoring an issue is not a contribution, so it never enters this state machine.
 *
 * <p>The edge set is written as a switch rather than an {@code EnumSet} field because
 * an enum constant's constructor runs before the later constants exist.</p>
 */
public enum ContributionStatus {
  IN_PROGRESS,
  PR_OPEN,
  PAUSED,
  MERGED;

  public boolean canTransitionTo(ContributionStatus target) {
    return switch (this) {
      case IN_PROGRESS ->
          target == ContributionStatus.PR_OPEN
              || target == ContributionStatus.PAUSED
              || target == ContributionStatus.MERGED;
      case PR_OPEN ->
          target == ContributionStatus.MERGED || target == ContributionStatus.IN_PROGRESS;
      case PAUSED -> target == ContributionStatus.IN_PROGRESS;
      case MERGED -> false;
    };
  }

  public Set<ContributionStatus> allowedTargets() {
    EnumSet<ContributionStatus> targets = EnumSet.noneOf(ContributionStatus.class);
    for (ContributionStatus candidate : values()) {
      if (canTransitionTo(candidate)) {
        targets.add(candidate);
      }
    }
    return Collections.unmodifiableSet(targets);
  }
}
