package com.designstudio.mobile.model;

import java.math.BigDecimal;
import java.util.Map;

public class OrderAnalytics {
  public long total, active, archived, urgent;
  public BigDecimal averagePrice;
  public Map<String, Long> byClient, byDesigner, byStatus, byPriority;
}
