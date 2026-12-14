package com.designstudio.service;

import static org.assertj.core.api.Assertions.*;

import com.designstudio.domain.*;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class PriorityCalculatorTest {
  private final PriorityCalculator calculator = new PriorityCalculator();

  @Test
  void finishedOrdersNeverRemainUrgentInPriority() {
    for (var status : new OrderStatus[] {OrderStatus.DONE, OrderStatus.CANCELLED})
      assertThat(calculator.calculate(status, true, new BigDecimal("9999999999.99")))
          .isEqualTo(OrderPriority.LOW);
  }

  @Test
  void urgentWorkHasHighPriorityRegardlessOfPrice() {
    assertThat(calculator.calculate(OrderStatus.NEW, true, new BigDecimal("0.01")))
        .isEqualTo(OrderPriority.HIGH);
    assertThat(calculator.calculate(OrderStatus.IN_PROGRESS, true, new BigDecimal("100000")))
        .isEqualTo(OrderPriority.HIGH);
  }

  @Test
  void priceBoundaryIsInclusive() {
    assertThat(calculator.calculate(OrderStatus.NEW, false, new BigDecimal("99999.99")))
        .isEqualTo(OrderPriority.LOW);
    assertThat(calculator.calculate(OrderStatus.NEW, false, new BigDecimal("100000.00")))
        .isEqualTo(OrderPriority.MEDIUM);
  }
}
