package com.designstudio.security;

import com.designstudio.error.BadRequestException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import org.springframework.stereotype.Component;

@Component
public class PasswordPolicy {

  public void validate(String password, String email) {
    if (password == null
        || password.length() < 12
        || password.length() > 72
        || password.getBytes(StandardCharsets.UTF_8).length > 72) {
      throw new BadRequestException(
          "Пароль должен содержать не менее 12 символов и не более 72 байт UTF-8");
    }
    if (!password.chars().anyMatch(Character::isUpperCase)
        || !password.chars().anyMatch(Character::isLowerCase)
        || !password.chars().anyMatch(Character::isDigit)
        || password.chars().allMatch(Character::isLetterOrDigit)) {
      throw new BadRequestException(
          "Пароль должен содержать верхний и нижний регистр, цифру и специальный символ");
    }
    String localPart = email == null ? "" : email.toLowerCase(Locale.ROOT).split("@", 2)[0];
    if (localPart.length() >= 4 && password.toLowerCase(Locale.ROOT).contains(localPart)) {
      throw new BadRequestException("Пароль не должен содержать имя учётной записи");
    }
  }
}
