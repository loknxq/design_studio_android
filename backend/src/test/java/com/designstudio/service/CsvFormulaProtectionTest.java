package com.designstudio.service;

import static org.assertj.core.api.Assertions.*;

import org.junit.jupiter.api.Test;

class CsvFormulaProtectionTest {
  @Test
  void spreadsheetFormulaPrefixesAreEscaped() {
    for (String text : new String[] {"=1+1", "+SUM(A1)", "-1+cmd", "@SUM(A1)", "  =1+1"})
      assertThat(CsvOrderService.safeCell(text)).isEqualTo("'" + text);
  }

  @Test
  void leadingApostropheIsEscapedForLosslessRoundTrip() {
    assertThat(CsvOrderService.safeCell("'literal")).isEqualTo("''literal");
    assertThat(CsvOrderService.safeCell("'=1+1")).isEqualTo("''=1+1");
  }

  @Test
  void ordinaryTextAndEmptyValuesRemainReadable() {
    assertThat(CsvOrderService.safeCell("Логотип кофейни")).isEqualTo("Логотип кофейни");
    assertThat(CsvOrderService.safeCell(null)).isEmpty();
  }
}
