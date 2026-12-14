package com.designstudio.service;

import com.designstudio.domain.OrderPriority;
import com.designstudio.domain.OrderStatus;
import java.math.BigDecimal;
import org.springframework.stereotype.Component;

@Component
public class PriorityCalculator {
  public OrderPriority calculate(OrderStatus status, boolean urgent, BigDecimal price) {
    if (status == OrderStatus.DONE || status == OrderStatus.CANCELLED) return OrderPriority.LOW;
    if (urgent) return OrderPriority.HIGH;
    return price != null && price.compareTo(new BigDecimal("100000.00")) >= 0
        ? OrderPriority.MEDIUM
        : OrderPriority.LOW;
  }
}
