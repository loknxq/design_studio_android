package com.designstudio.filter;

import static org.assertj.core.api.Assertions.*;

import com.designstudio.domain.*;
import com.designstudio.error.BadRequestException;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class SmartFilterParserTest {
  private final SmartFilterParser parser = new SmartFilterParser();

  @Test
  void parsesEveryRequiredFilterWithoutSql() {
    UUID client = UUID.randomUUID(), designer = UUID.randomUUID();
    var f =
        parser.parse(
            "\"Фирменный стиль\" client:"
                + client
                + " designer:"
                + designer
                + " status:IN_PROGRESS urgent:true priority:HIGH tag:\"новый бренд\" archived:all"
                + " price>=1000,50 price<200000");
    assertThat(f.text()).containsExactly("фирменный стиль");
    assertThat(f.clientId()).isEqualTo(client);
    assertThat(f.designerId()).isEqualTo(designer);
    assertThat(f.status()).isEqualTo(OrderStatus.IN_PROGRESS);
    assertThat(f.urgent()).isTrue();
    assertThat(f.priority()).isEqualTo(OrderPriority.HIGH);
    assertThat(f.tag()).isEqualTo("новый бренд");
    assertThat(f.archived()).isNull();
    assertThat(f.prices()).hasSize(2);
    assertThat(f.prices().getFirst().operator()).isEqualTo(OrderFilter.Operator.GTE);
    assertThat(f.prices().getFirst().value()).isEqualByComparingTo(new BigDecimal("1000.50"));
  }

  @Test
  void emptyQuerySelectsOnlyActiveOrders() {
    assertThat(parser.parse("").archived()).isFalse();
  }

  @Test
  void unsupportedOrMalformedFiltersFailClearly() {
    for (String q :
        new String[] {
          "status:UNKNOWN",
          "urgent:yes",
          "archived:maybe",
          "client:1",
          "price>=abc",
          "priority:CRITICAL",
          "tag:",
          "\"unclosed",
          "status:NEW status:DONE"
        }) assertThatThrownBy(() -> parser.parse(q)).as(q).isInstanceOf(BadRequestException.class);
  }

  @Test
  void sqlLikeTextRemainsLiteralText() {
    var f = parser.parse("\"' OR 1=1 --\"");
    assertThat(f.text()).containsExactly("' or 1=1 --");
    assertThat(OrderSpecifications.escapeLike("50%_off\\text")).isEqualTo("50\\%\\_off\\\\text");
  }

  @Test
  void rejectsExcessivelyLongQueries() {
    assertThatThrownBy(() -> parser.parse("a".repeat(2001)))
        .isInstanceOf(BadRequestException.class);
  }
}
