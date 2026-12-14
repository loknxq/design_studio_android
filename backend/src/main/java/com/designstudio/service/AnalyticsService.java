package com.designstudio.service;

import com.designstudio.domain.OrderPriority;
import com.designstudio.domain.OrderStatus;
import com.designstudio.dto.AnalyticsDtos.AnalyticsResponse;
import com.designstudio.repository.DesignOrderRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AnalyticsService {
  private final DesignOrderRepository orders;

  public AnalyticsService(DesignOrderRepository orders) {
    this.orders = orders;
  }

  @Transactional(readOnly = true)
  public AnalyticsResponse summary() {
    long total = orders.count();
    long active = orders.countByArchived(false);
    BigDecimal sum = orders.sumActivePrice();
    BigDecimal average =
        active == 0
            ? BigDecimal.ZERO.setScale(2)
            : sum.divide(BigDecimal.valueOf(active), 2, RoundingMode.HALF_UP);
    Map<String, Long> statuses = new LinkedHashMap<>();
    for (OrderStatus status : OrderStatus.values()) {
      statuses.put(status.name(), 0L);
    }
    fill(statuses, orders.countByStatus());
    Map<String, Long> priorities = new LinkedHashMap<>();
    for (OrderPriority priority : OrderPriority.values()) {
      priorities.put(priority.name(), 0L);
    }
    fill(priorities, orders.countByPriority());
    return new AnalyticsResponse(
        total,
        active,
        total - active,
        orders.countByUrgentTrueAndArchivedFalse(),
        average,
        referenceGroups(orders.countByClient()),
        referenceGroups(orders.countByDesigner()),
        statuses,
        priorities);
  }

  private static void fill(Map<String, Long> map, List<Object[]> rows) {
    for (Object[] row : rows) {
      map.put(row[0].toString(), ((Number) row[1]).longValue());
    }
  }

  private static Map<String, Long> referenceGroups(List<Object[]> rows) {
    Map<String, Long> result = new TreeMap<>();
    Set<String> duplicateNames = new HashSet<>();
    Set<String> seen = new HashSet<>();
    for (Object[] row : rows) {
      String name = row[1].toString();
      if (!seen.add(name)) {
        duplicateNames.add(name);
      }
    }
    for (Object[] row : rows) {
      String name = row[1].toString();
      if (duplicateNames.contains(name)) {
        name += " (" + row[0].toString() + ")";
      }
      result.put(name, ((Number) row[2]).longValue());
    }
    return result;
  }
}
