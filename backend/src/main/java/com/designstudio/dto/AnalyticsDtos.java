package com.designstudio.dto;

import java.math.BigDecimal;
import java.util.Map;

public final class AnalyticsDtos {
  private AnalyticsDtos() {}

  public record AnalyticsResponse(
      long total,
      long active,
      long archived,
      long urgent,
      BigDecimal averagePrice,
      Map<String, Long> byClient,
      Map<String, Long> byDesigner,
      Map<String, Long> byStatus,
      Map<String, Long> byPriority) {}
}
