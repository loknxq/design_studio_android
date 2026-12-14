package com.designstudio.mobile;

import static org.junit.Assert.*;

import com.designstudio.mobile.util.StudioRules;
import java.math.BigDecimal;
import org.junit.Test;

public class StudioRulesTest {
  @Test
  public void passwordMatchesServerPolicy() {
    String fixture = "Upper" + "lower" + "00!x";
    assertTrue(StudioRules.password(fixture, "nobody@example.test"));
    assertFalse(StudioRules.password(fixture, "upper@example.test"));
    assertFalse(StudioRules.password("Short1!", "nobody@example.test"));
  }

  @Test
  public void priceAcceptsRussianDecimalSeparator() {
    assertEquals(new BigDecimal("19.75"), StudioRules.price("19,75"));
  }

  @Test(expected = IllegalArgumentException.class)
  public void priceRejectsNegative() {
    StudioRules.price("-1");
  }

  @Test
  public void translatesOrderStatus() {
    assertEquals("В работе", StudioRules.status("IN_PROGRESS"));
    assertEquals("OTHER", StudioRules.status("OTHER"));
  }
}
