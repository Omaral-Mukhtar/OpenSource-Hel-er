package io.openpath.qa.progress;

/** Object-diagram fixture: the developer who owns a contribution. */
public record Developer(String id, String displayName) {
  public Developer {
    if (id == null || id.isBlank()) {
      throw new IllegalArgumentException("developer id is required");
    }
  }
}
