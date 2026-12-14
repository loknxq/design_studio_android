package com.designstudio.config;

import com.designstudio.domain.Role;
import com.designstudio.domain.UserAccount;
import com.designstudio.repository.UserAccountRepository;
import com.designstudio.security.PasswordPolicy;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class BootstrapUsers implements CommandLineRunner {
  private static final Logger log = LoggerFactory.getLogger(BootstrapUsers.class);
  private final UserAccountRepository users;
  private final AppProperties properties;
  private final PasswordEncoder encoder;
  private final PasswordPolicy passwordPolicy;

  public BootstrapUsers(
      UserAccountRepository users,
      AppProperties properties,
      PasswordEncoder encoder,
      PasswordPolicy passwordPolicy) {
    this.users = users;
    this.properties = properties;
    this.encoder = encoder;
    this.passwordPolicy = passwordPolicy;
  }

  @Override
  @Transactional
  public void run(String... args) {
    // Администратор создаётся только для пустой базы.
    if (users.count() == 0) {
      AppProperties.Bootstrap admin = properties.bootstrap();
      if (isBlank(admin.email()) || isBlank(admin.password())) {
        log.warn(
            "База пользователей пуста. Задайте переменные BOOTSTRAP_ADMIN_EMAIL и"
                + " BOOTSTRAP_ADMIN_PASSWORD.");
        return;
      }
      String name = isBlank(admin.name()) ? "Администратор студии" : admin.name().trim();
      createIfMissing(admin.email(), name, admin.password(), Role.ADMIN);
    }

    // Эти аккаунты помогают показать разные права на защите КР 3.
    AppProperties.DemoUsers demo = properties.demoUsers();
    if (demo != null && demo.enabled()) {
      createIfMissing(demo.managerEmail(), "Менеджер студии", demo.managerPassword(), Role.MANAGER);
      createIfMissing(demo.viewerEmail(), "Наблюдатель", demo.viewerPassword(), Role.VIEWER);
    }
  }

  private void createIfMissing(String email, String name, String password, Role role) {
    if (isBlank(email)) {
      throw new IllegalStateException("Не задан email начальной учётной записи " + role);
    }
    String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
    if (users.existsByEmailIgnoreCase(normalizedEmail)) {
      return; // Повторный запуск не меняет пароль, роль или активность пользователя.
    }
    passwordPolicy.validate(password, normalizedEmail);
    UserAccount user =
        new UserAccount(
            UUID.randomUUID(), normalizedEmail, name, encoder.encode(password), Set.of(role));
    user.setPasswordChangeRequired(true);
    users.save(user);
    log.info("Создана начальная учётная запись {} с ролью {}", normalizedEmail, role);
  }

  private boolean isBlank(String value) {
    return value == null || value.isBlank();
  }
}
