package com.designstudio.security;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.designstudio.error.BadRequestException;
import org.junit.jupiter.api.Test;

/** Проверяет минимальную серверную политику паролей. */
class PasswordPolicyTest {
  private final PasswordPolicy policy = new PasswordPolicy();

  @Test
  void acceptsStrongPassword() {
    assertThatCode(() -> policy.validate("Correct-Horse-2026!", "teacher@example.edu"))
        .doesNotThrowAnyException();
  }

  @Test
  void rejectsPasswordContainingLogin() {
    assertThatThrownBy(() -> policy.validate("Teacher-Strong-2026!", "teacher@example.edu"))
        .isInstanceOf(BadRequestException.class);
  }
}
