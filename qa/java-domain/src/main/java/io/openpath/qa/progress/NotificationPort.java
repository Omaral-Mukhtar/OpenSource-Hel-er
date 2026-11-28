package io.openpath.qa.progress;

/** Required interface: in-app notifications (FR-13). Mocked in {@code ProgressServiceTest}. */
public interface NotificationPort {

  void send(Notification notification);
}
