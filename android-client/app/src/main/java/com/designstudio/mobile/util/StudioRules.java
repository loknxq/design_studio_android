package com.designstudio.mobile.util;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

public final class StudioRules {
  public static final String[] STATUSES = {"NEW", "IN_PROGRESS", "DONE", "CANCELLED"};
  public static final String[] STATUS_NAMES = {"Новый", "В работе", "Выполнен", "Отменён"};

  public static String status(String value) {
    for (int i = 0; i < STATUSES.length; i++) if (STATUSES[i].equals(value)) return STATUS_NAMES[i];
    return value;
  }

  public static boolean password(String value, String email) {
    String name = email.toLowerCase(Locale.ROOT).split("@", -1)[0];
    return value.length() >= 12
        && value.getBytes(StandardCharsets.UTF_8).length <= 72
        && value.chars().anyMatch(Character::isUpperCase)
        && value.chars().anyMatch(Character::isLowerCase)
        && value.chars().anyMatch(Character::isDigit)
        && !value.chars().allMatch(Character::isLetterOrDigit)
        && (name.length() < 4 || !value.toLowerCase(Locale.ROOT).contains(name));
  }

  public static BigDecimal price(String input) {
    BigDecimal value = new BigDecimal(input.trim().replace(',', '.'));
    if (value.scale() > 2
        || value.signum() <= 0
        || value.compareTo(new BigDecimal("9999999999.99")) > 0)
      throw new IllegalArgumentException("Цена должна быть от 0,01 до 9 999 999 999,99");
    return value;
  }
}
