package com.designstudio.service;

import com.designstudio.domain.UserAccount;
import com.designstudio.repository.UserAccountRepository;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;


@Service
public class LoginAttemptService {
  private static final int MAX_FAILURES = 5;
  private final UserAccountRepository users;

  public LoginAttemptService(UserAccountRepository users) {
    this.users = users;
  }

  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public void recordFailure(UUID userId) {
    users
        .findForUpdate(userId)
        .ifPresent(
            user -> {
              int failures = user.getFailedLoginAttempts() + 1;
              user.setFailedLoginAttempts(failures);
              if (failures >= MAX_FAILURES) {
                int multiplier = Math.min(8, failures - MAX_FAILURES + 1);
                user.setLockedUntil(Instant.now().plus(Duration.ofMinutes(5L * multiplier)));
              }
            });
  }

  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public void recordSuccess(UUID userId) {
    users
        .findForUpdate(userId)
        .ifPresent(
            user -> {
              user.setFailedLoginAttempts(0);
              user.setLockedUntil(null);
            });
  }

  public boolean isLocked(UserAccount user) {
    return user.getLockedUntil() != null && user.getLockedUntil().isAfter(Instant.now());
  }
}
