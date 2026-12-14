package com.designstudio.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.designstudio.domain.Role;
import com.designstudio.domain.UserAccount;
import com.designstudio.repository.UserAccountRepository;
import com.designstudio.security.PasswordPolicy;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

class BootstrapUsersTest {
  private static final String ADMIN_PASSWORD = "Start!2026OwnerPass";
  private static final String MANAGER_PASSWORD = "Start!2026WorkerPass";
  private static final String VIEWER_PASSWORD = "Start!2026ReaderPass";
  private final UserAccountRepository users = mock(UserAccountRepository.class);
  private final PasswordEncoder encoder = new BCryptPasswordEncoder(4);

  @Test
  void emptyDatabaseReceivesThreeDifferentRolesWithTemporaryPasswords() {
    runBootstrap(true, ADMIN_PASSWORD, MANAGER_PASSWORD, VIEWER_PASSWORD);

    List<UserAccount> saved = savedUsers(3);
    assertAccount(saved.get(0), "admin@designstudio.local", Role.ADMIN, ADMIN_PASSWORD);
    assertAccount(saved.get(1), "manager@designstudio.local", Role.MANAGER, MANAGER_PASSWORD);
    assertAccount(saved.get(2), "viewer@designstudio.local", Role.VIEWER, VIEWER_PASSWORD);
  }

  @Test
  void existingDatabaseReceivesOnlyMissingDemoUsers() {
    when(users.count()).thenReturn(1L);

    runBootstrap(true, ADMIN_PASSWORD, MANAGER_PASSWORD, VIEWER_PASSWORD);

    List<UserAccount> saved = savedUsers(2);
    assertThat(saved)
        .extracting(UserAccount::getEmail)
        .containsExactly("manager@designstudio.local", "viewer@designstudio.local");
  }

  @Test
  void repeatedStartDoesNotReplaceExistingUsersOrTheirPasswords() {
    when(users.count()).thenReturn(3L);
    when(users.existsByEmailIgnoreCase("manager@designstudio.local")).thenReturn(true);
    when(users.existsByEmailIgnoreCase("viewer@designstudio.local")).thenReturn(true);

    runBootstrap(true, "ignored", "ignored", "ignored");

    verify(users, never()).save(any());
  }

  @Test
  void disabledDemoModeCreatesOnlyAdministrator() {
    runBootstrap(false, ADMIN_PASSWORD, MANAGER_PASSWORD, VIEWER_PASSWORD);

    List<UserAccount> saved = savedUsers(1);
    assertAccount(saved.getFirst(), "admin@designstudio.local", Role.ADMIN, ADMIN_PASSWORD);
  }

  @Test
  void emptyDatabaseWithoutAdminPasswordDoesNotCreateUnmanageableDemoUsers() {
    runBootstrap(true, "", MANAGER_PASSWORD, VIEWER_PASSWORD);

    verify(users, never()).save(any());
  }

  private void runBootstrap(
      boolean demoEnabled, String adminPassword, String managerPassword, String viewerPassword) {
    AppProperties properties =
        new AppProperties(
            null,
            new AppProperties.Bootstrap("admin@designstudio.local", "Администратор", adminPassword),
            null,
            false,
            false,
            null,
            new AppProperties.DemoUsers(
                demoEnabled,
                "manager@designstudio.local",
                managerPassword,
                "viewer@designstudio.local",
                viewerPassword));
    new BootstrapUsers(users, properties, encoder, new PasswordPolicy()).run();
  }

  private List<UserAccount> savedUsers(int count) {
    ArgumentCaptor<UserAccount> captor = ArgumentCaptor.forClass(UserAccount.class);
    verify(users, times(count)).save(captor.capture());
    return captor.getAllValues();
  }

  private void assertAccount(UserAccount account, String email, Role role, String password) {
    assertThat(account.getEmail()).isEqualTo(email);
    assertThat(account.getRoles()).containsExactly(role);
    assertThat(account.isEnabled()).isTrue();
    assertThat(account.isPasswordChangeRequired()).isTrue();
    assertThat(account.getPasswordHash()).isNotEqualTo(password);
    assertThat(encoder.matches(password, account.getPasswordHash())).isTrue();
  }
}
