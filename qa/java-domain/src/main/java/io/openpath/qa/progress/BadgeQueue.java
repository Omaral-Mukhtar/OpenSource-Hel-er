package io.openpath.qa.progress;

/** Required interface: the BullMQ gamification queue. Mocked in {@code ProgressServiceTest}. */
public interface BadgeQueue {

  void enqueue(BadgeAward award);
}
