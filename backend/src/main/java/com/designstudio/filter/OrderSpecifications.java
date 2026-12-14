package com.designstudio.filter;

import com.designstudio.domain.DesignOrder;
import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import org.springframework.data.jpa.domain.Specification;

public final class OrderSpecifications {
  private OrderSpecifications() {}

  public static Specification<DesignOrder> from(OrderFilter f) {
    return (root, query, cb) -> {
      var conditions = new ArrayList<Predicate>();
      if (f.archived() != null) conditions.add(cb.equal(root.get("archived"), f.archived()));
      if (f.clientId() != null)
        conditions.add(cb.equal(root.get("client").get("id"), f.clientId()));
      if (f.designerId() != null)
        conditions.add(cb.equal(root.get("designer").get("id"), f.designerId()));
      if (f.status() != null) conditions.add(cb.equal(root.get("status"), f.status()));
      if (f.urgent() != null) conditions.add(cb.equal(root.get("urgent"), f.urgent()));
      if (f.priority() != null) conditions.add(cb.equal(root.get("priority"), f.priority()));
      if (f.tag() != null) conditions.add(cb.isMember(f.tag(), root.get("tags")));
      for (var price : f.prices()) {
        var field = root.<java.math.BigDecimal>get("price");
        conditions.add(
            switch (price.operator()) {
              case LT -> cb.lessThan(field, price.value());
              case LTE -> cb.lessThanOrEqualTo(field, price.value());
              case EQ -> cb.equal(field, price.value());
              case GTE -> cb.greaterThanOrEqualTo(field, price.value());
              case GT -> cb.greaterThan(field, price.value());
            });
      }
      for (String text : f.text()) {
        String like = "%" + escapeLike(text) + "%";
        conditions.add(
            cb.or(
                cb.like(cb.lower(root.get("title")), like, '\\'),
                cb.like(cb.lower(root.get("description")), like, '\\'),
                cb.like(cb.lower(root.get("externalId")), like, '\\'),
                cb.like(cb.lower(root.get("client").get("fullName")), like, '\\'),
                cb.like(cb.lower(root.get("designer").get("fullName")), like, '\\')));
      }
      return cb.and(conditions.toArray(Predicate[]::new));
    };
  }

  static String escapeLike(String text) {
    return text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
  }
}
