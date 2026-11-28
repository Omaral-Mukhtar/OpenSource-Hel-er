package io.openpath.qa.progress;

/** Object-diagram fixture: the GitHub repository that owns the issue. */
public record Repository(String owner, String name) {
  public Repository {
    if (owner == null || owner.isBlank() || name == null || name.isBlank()) {
      throw new IllegalArgumentException("repository owner and name are required");
    }
  }

  public String fullName() {
    return owner + "/" + name;
  }
}
