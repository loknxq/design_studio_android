package com.designstudio.filter;

import com.designstudio.domain.OrderPriority;
import com.designstudio.domain.OrderStatus;
import com.designstudio.error.BadRequestException;
import java.math.BigDecimal;
import java.util.*;
import java.util.regex.*;
import org.springframework.stereotype.Component;

@Component
public class SmartFilterParser {
  private static final Pattern PRICE =
      Pattern.compile("(?i)^price(<=|>=|=|<|>)(-?\\d+(?:[.,]\\d{1,2})?)$");

  public OrderFilter parse(String query) {
    String input = query == null ? "" : query.trim();
    if (input.length() > 2000)
      throw new BadRequestException("Поисковая строка длиннее 2000 символов");
    List<String> text = new ArrayList<>();
    List<OrderFilter.PriceConstraint> prices = new ArrayList<>();
    UUID client = null, designer = null;
    OrderStatus status = null;
    Boolean urgent = null, archived = false;
    OrderPriority priority = null;
    String tag = null;
    Set<String> used = new HashSet<>();
    for (String token : tokenize(input)) {
      Matcher numeric = PRICE.matcher(token);
      if (numeric.matches()) {
        var op =
            switch (numeric.group(1)) {
              case "<" -> OrderFilter.Operator.LT;
              case "<=" -> OrderFilter.Operator.LTE;
              case ">" -> OrderFilter.Operator.GT;
              case ">=" -> OrderFilter.Operator.GTE;
              default -> OrderFilter.Operator.EQ;
            };
        prices.add(
            new OrderFilter.PriceConstraint(
                op, new BigDecimal(numeric.group(2).replace(',', '.'))));
        continue;
      }
      if (token.toLowerCase(Locale.ROOT).startsWith("price") && token.matches(".*[<>=].*"))
        throw new BadRequestException("Пример фильтра цены: price>=1000.50");
      int colon = token.indexOf(':');
      if (colon < 0) {
        text.add(token.toLowerCase(Locale.ROOT));
        continue;
      }
      String key = token.substring(0, colon).toLowerCase(Locale.ROOT),
          value = token.substring(colon + 1).trim();
      if (value.isEmpty()) throw new BadRequestException("Не задано значение фильтра " + key);
      if (!used.add(key)) throw new BadRequestException("Фильтр " + key + " указан дважды");
      try {
        switch (key) {
          case "client" -> client = UUID.fromString(value);
          case "designer" -> designer = UUID.fromString(value);
          case "status" -> status = OrderStatus.valueOf(value.toUpperCase(Locale.ROOT));
          case "urgent" -> urgent = parseBoolean(value);
          case "priority" -> priority = OrderPriority.valueOf(value.toUpperCase(Locale.ROOT));
          case "tag" -> {
            if (value.length() > 50) throw new BadRequestException("Тег длиннее 50 символов");
            tag = value.toLowerCase(Locale.ROOT);
          }
          case "archived" -> archived = value.equalsIgnoreCase("all") ? null : parseBoolean(value);
          default -> throw new BadRequestException("Неизвестный фильтр: " + key);
        }
      } catch (IllegalArgumentException e) {
        throw new BadRequestException("Недопустимое значение фильтра " + key);
      }
    }
    return new OrderFilter(
        List.copyOf(text),
        client,
        designer,
        status,
        urgent,
        priority,
        tag,
        archived,
        List.copyOf(prices));
  }

  private static boolean parseBoolean(String value) {
    if (value.equalsIgnoreCase("true")) return true;
    if (value.equalsIgnoreCase("false")) return false;
    throw new BadRequestException("Логический фильтр принимает true или false");
  }

  private static List<String> tokenize(String input) {
    List<String> tokens = new ArrayList<>();
    StringBuilder token = new StringBuilder();
    boolean quoted = false;
    for (int i = 0; i < input.length(); i++) {
      char c = input.charAt(i);
      if (c == '"') {
        quoted = !quoted;
        continue;
      }
      if (c == '\\'
          && i + 1 < input.length()
          && (input.charAt(i + 1) == '"' || input.charAt(i + 1) == '\\')) {
        token.append(input.charAt(++i));
        continue;
      }
      if (Character.isWhitespace(c) && !quoted) {
        if (!token.isEmpty()) {
          tokens.add(token.toString());
          token.setLength(0);
        }
      } else token.append(c);
    }
    if (quoted) throw new BadRequestException("Не закрыта кавычка в поисковом запросе");
    if (!token.isEmpty()) tokens.add(token.toString());
    return tokens;
  }
}
