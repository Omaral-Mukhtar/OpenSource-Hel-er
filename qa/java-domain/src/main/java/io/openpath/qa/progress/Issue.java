package io.openpath.qa.progress;

/** Object-diagram fixture: an open GitHub issue selected by a developer. */
public record Issue(String id, String title, Repository repository, State state) {

  public enum State {
    OPEN,
    CLOSED
  }

  public Issue {
    if (id == null || id.isBlank()) {
      throw new IllegalArgumentException("issue id is required");
    }
    if (title == null || title.isBlank()) {
      throw new IllegalArgumentException("issue title is required");
    }
    if (repository == null) {
      throw new IllegalArgumentException("issue repository is required");
    }
    if (state == null) {
      throw new IllegalArgumentException("issue state is required");
    }
  }

  public boolean isOpen() {
    return state == State.OPEN;
  }
}
