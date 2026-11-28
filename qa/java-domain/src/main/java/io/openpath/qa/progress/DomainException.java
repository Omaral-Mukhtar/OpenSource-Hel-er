package io.openpath.qa.progress;

/** Base class so the HTTP adapter can map one family of failures to one response. */
public class DomainException extends RuntimeException {

  private final String code;

  public DomainException(String code, String message) {
    super(message);
    this.code = code;
  }

  public String code() {
    return code;
  }
}
