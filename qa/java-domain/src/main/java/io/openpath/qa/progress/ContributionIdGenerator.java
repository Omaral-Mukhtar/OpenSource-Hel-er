package io.openpath.qa.progress;

@FunctionalInterface
public interface ContributionIdGenerator {

  String nextId();
}
