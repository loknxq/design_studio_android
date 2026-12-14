package com.designstudio.service;

import com.designstudio.domain.DesignOrder;
import com.designstudio.domain.UserAccount;
import com.designstudio.dto.OrderDtos.BulkRequest;
import com.designstudio.error.NotFoundException;
import com.designstudio.repository.DesignOrderRepository;
import com.designstudio.security.CurrentUserService;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrderBulkService {
  private final DesignOrderRepository orders;
  private final CurrentUserService currentUser;
  private final PriorityCalculator priorityCalculator;
  private final AuditService audit;

  public OrderBulkService(
      DesignOrderRepository orders,
      CurrentUserService currentUser,
      PriorityCalculator priorityCalculator,
      AuditService audit) {
    this.orders = orders;
    this.currentUser = currentUser;
    this.priorityCalculator = priorityCalculator;
    this.audit = audit;
  }

  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public void applyToOneOrder(UUID id, BulkRequest request) {
    DesignOrder order =
        orders.findById(id).orElseThrow(() -> new NotFoundException("Заказ не найден"));
    UserAccount actor = currentUser.requireEntity();

    switch (request.action()) {
      case ARCHIVE -> OrderService.archiveInternal(order, actor);
      case RESTORE -> OrderService.restoreInternal(order, actor);
      case SET_STATUS -> {
        OrderService.requireEditable(order);
        order.setStatus(request.status());
        order.setPriority(
            priorityCalculator.calculate(order.getStatus(), order.isUrgent(), order.getPrice()));
        order.setUpdatedBy(actor);
      }
      case ADD_TAG -> {
        OrderService.requireEditable(order);
        Set<String> tags = new LinkedHashSet<>(order.getTags());
        tags.add(OrderService.normalizeTag(request.tag()));
        order.setTags(OrderService.normalizeTags(tags));
        order.setUpdatedBy(actor);
      }
      case REMOVE_TAG -> {
        OrderService.requireEditable(order);
        Set<String> tags = new LinkedHashSet<>(order.getTags());
        tags.remove(OrderService.normalizeTag(request.tag()));
        order.setTags(tags);
        order.setUpdatedBy(actor);
      }
    }

    orders.flush();
    audit.record(
        "ORDER_BULK_" + request.action(),
        "DESIGN_ORDER",
        id,
        "Массовое действие " + request.action(),
        Map.of());
  }
}
