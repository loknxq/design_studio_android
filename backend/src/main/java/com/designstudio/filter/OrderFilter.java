package com.designstudio.filter;

import com.designstudio.domain.OrderPriority;
import com.designstudio.domain.OrderStatus;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record OrderFilter(
    List<String> text,
    UUID clientId,
    UUID designerId,
    OrderStatus status,
    Boolean urgent,
    OrderPriority priority,
    String tag,
    Boolean archived,
    List<PriceConstraint> prices) {
  public enum Operator {
    LT,
    LTE,
    EQ,
    GTE,
    GT
  }

  public record PriceConstraint(Operator operator, BigDecimal value) {}
}
