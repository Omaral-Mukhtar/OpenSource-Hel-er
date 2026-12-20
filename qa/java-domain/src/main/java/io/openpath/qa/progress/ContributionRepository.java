package io.openpath.qa.progress;

import java.util.Optional;

/** Required interface: persistence. Mocked in {@code ProgressServiceTest}. */
public interface ContributionRepository {

  Optional<Contribution> findById(String contributionId);

  Optional<Contribution> findActiveByDeveloper(String developerId);

  void save(Contribution contribution);
}
