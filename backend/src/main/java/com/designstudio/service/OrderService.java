package com.designstudio.service;

import com.designstudio.config.AppProperties;
import com.designstudio.domain.*;
import com.designstudio.dto.ImportDtos.ImportMode;
import com.designstudio.dto.OrderDtos.*;
import com.designstudio.error.*;
import com.designstudio.filter.*;
import com.designstudio.mapper.DesignOrderMapper;
import com.designstudio.repository.*;
import com.designstudio.security.CurrentUserService;
import java.time.Instant;
import java.util.*;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrderService {
  private final DesignOrderRepository orders;
  private final OrderNoteRepository notes;
  private final ClientRepository clients;
  private final DesignerRepository designers;
  private final CurrentUserService currentUser;
  private final SmartFilterParser parser;
  private final DesignOrderMapper mapper;
  private final PriorityCalculator priorityCalculator;
  private final AuditService audit;
  private final AppProperties properties;
  private final OrderBulkService bulkService;

  public OrderService(
      DesignOrderRepository orders,
      OrderNoteRepository notes,
      ClientRepository clients,
      DesignerRepository designers,
      CurrentUserService currentUser,
      SmartFilterParser parser,
      DesignOrderMapper mapper,
      PriorityCalculator priorityCalculator,
      AuditService audit,
      AppProperties properties,
      OrderBulkService bulkService) {
    this.orders = orders;
    this.notes = notes;
    this.clients = clients;
    this.designers = designers;
    this.currentUser = currentUser;
    this.parser = parser;
    this.mapper = mapper;
    this.priorityCalculator = priorityCalculator;
    this.audit = audit;
    this.properties = properties;
    this.bulkService = bulkService;
  }

  @Transactional(readOnly = true)
  public Page<OrderResponse> search(String query, Pageable pageable) {
    return orders
        .findAll(OrderSpecifications.from(parser.parse(query)), pageable)
        .map(mapper::toResponse);
  }

  @Transactional(readOnly = true)
  public OrderResponse get(UUID id) {
    return mapper.toResponse(require(id));
  }

  @Transactional
  public OrderResponse create(OrderRequest request) {
    validateCode(request.externalId(), null);
    DesignOrder order = new DesignOrder(UUID.randomUUID(), currentUser.requireEntity());
    apply(order, request);
    order = orders.saveAndFlush(order);
    audit.record(
        "ORDER_CREATED",
        "DESIGN_ORDER",
        order.getId(),
        "Создан заказ " + order.getExternalId(),
        Map.of());
    return mapper.toResponse(order);
  }

  @Transactional
  public OrderResponse update(UUID id, OrderRequest request) {
    DesignOrder order = require(id);
    verifyVersion(request.version(), order.getVersion());
    requireEditable(order);
    validateCode(request.externalId(), id);
    apply(order, request);
    orders.flush();
    audit.record(
        "ORDER_UPDATED",
        "DESIGN_ORDER",
        id,
        "Изменен заказ " + order.getExternalId(),
        Map.of("version", order.getVersion()));
    return mapper.toResponse(order);
  }

  @Transactional
  public OrderResponse archive(UUID id) {
    DesignOrder order = require(id);
    archiveInternal(order, currentUser.requireEntity());
    orders.flush();
    audit.record("ORDER_ARCHIVED", "DESIGN_ORDER", id, "Заказ перемещен в архив", Map.of());
    return mapper.toResponse(order);
  }

  @Transactional
  public OrderResponse restore(UUID id) {
    DesignOrder order = require(id);
    restoreInternal(order, currentUser.requireEntity());
    orders.flush();
    audit.record("ORDER_RESTORED", "DESIGN_ORDER", id, "Заказ восстановлен из архива", Map.of());
    return mapper.toResponse(order);
  }

  @Transactional
  public void permanentDelete(UUID id, String confirmation) {
    if (!properties.permanentDeleteEnabled()) {
      throw new BadRequestException("Безвозвратное удаление отключено конфигурацией сервера");
    }
    if (!"PERMANENTLY_DELETE".equals(confirmation)) {
      throw new BadRequestException("Требуется X-Confirm-Delete: PERMANENTLY_DELETE");
    }
    DesignOrder order = require(id);
    if (!order.isArchived()) {
      throw new ConflictException("Перед окончательным удалением заказ нужно архивировать");
    }
    notes.deleteByOrderId(id);
    orders.delete(order);
    orders.flush();
    audit.record(
        "ORDER_PERMANENTLY_DELETED",
        "DESIGN_ORDER",
        id,
        "Окончательно удален заказ " + order.getExternalId(),
        Map.of());
  }

  public BulkResult bulk(BulkRequest request) {
    validateBulk(request);
    int succeeded = 0;
    List<BulkFailure> failures = new ArrayList<>();
    for (UUID id : request.ids()) {
      try {
        bulkService.applyToOneOrder(id, request);
        succeeded++;
      } catch (RuntimeException ex) {
        failures.add(new BulkFailure(id, safeFailure(ex)));
      }
    }
    return new BulkResult(request.ids().size(), succeeded, List.copyOf(failures));
  }

  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public boolean importOne(OrderRequest request, ImportMode mode) {
    DesignOrder order = orders.findByExternalIdIgnoreCase(request.externalId()).orElse(null);
    boolean created = order == null;
    if (!created && mode == ImportMode.CREATE_ONLY) {
      throw new ConflictException("Заказ с таким кодом уже существует");
    }
    if (created) {
      order = new DesignOrder(UUID.randomUUID(), currentUser.requireEntity());
    } else {
      requireEditable(order);
    }
    apply(order, request);
    order = orders.saveAndFlush(order);
    audit.record(
        created ? "ORDER_IMPORTED_CREATED" : "ORDER_IMPORTED_UPDATED",
        "DESIGN_ORDER",
        order.getId(),
        "Импортирован заказ " + order.getExternalId(),
        Map.of("mode", mode.name()));
    return created;
  }

  private void apply(DesignOrder order, OrderRequest request) {
    Client client =
        clients
            .findById(request.clientId())
            .orElseThrow(() -> new BadRequestException("Клиент не найден"));
    Designer designer =
        designers
            .findById(request.designerId())
            .orElseThrow(() -> new BadRequestException("Дизайнер не найден"));
    if (!client.isActive()
        && (order.getClient() == null || !order.getClient().getId().equals(client.getId()))) {
      throw new BadRequestException("Нельзя назначить отключенного клиента");
    }
    if (!designer.isActive()
        && (order.getDesigner() == null || !order.getDesigner().getId().equals(designer.getId()))) {
      throw new BadRequestException("Нельзя назначить отключенного дизайнера");
    }
    mapper.updateFromRequest(request, order);
    order.setClient(client);
    order.setDesigner(designer);
    order.setTags(normalizeTags(request.tags()));
    order.setUpdatedBy(currentUser.requireEntity());
    recalculate(order);
  }

  private void recalculate(DesignOrder order) {
    order.setPriority(
        priorityCalculator.calculate(order.getStatus(), order.isUrgent(), order.getPrice()));
  }

  private DesignOrder require(UUID id) {
    return orders.findById(id).orElseThrow(() -> new NotFoundException("Заказ не найден"));
  }

  private void validateCode(String code, UUID currentId) {
    DesignOrder existing = orders.findByExternalIdIgnoreCase(code.trim()).orElse(null);
    if (existing != null && !existing.getId().equals(currentId)) {
      throw new ConflictException("Код заказа уже используется");
    }
  }

  static void verifyVersion(Long requested, long actual) {
    if (requested == null) {
      throw new BadRequestException("Для изменения требуется поле version");
    }
    if (requested != actual) {
      throw new ConflictException("Запись уже изменена. Обновите данные и повторите операцию");
    }
  }

  static void requireEditable(DesignOrder order) {
    if (order.isArchived()) {
      throw new ConflictException("Архивный заказ сначала нужно восстановить");
    }
  }

  static String safeFailure(RuntimeException ex) {
    if (ex instanceof BadRequestException
        || ex instanceof NotFoundException
        || ex instanceof ConflictException) {
      return ex.getMessage();
    }
    if (ex instanceof org.springframework.dao.OptimisticLockingFailureException) {
      return "Конфликт версий. Обновите данные";
    }
    if (ex instanceof org.springframework.dao.DataIntegrityViolationException) {
      return "Нарушено ограничение данных или код уже занят";
    }
    return "Не удалось применить действие к записи";
  }

  private static void validateBulk(BulkRequest request) {
    if (request.action() == BulkAction.SET_STATUS && request.status() == null) {
      throw new BadRequestException("Для SET_STATUS требуется status");
    }
    if (request.action() == BulkAction.ADD_TAG || request.action() == BulkAction.REMOVE_TAG) {
      normalizeTag(request.tag());
    }
  }

  static void archiveInternal(DesignOrder order, UserAccount actor) {
    if (!order.isArchived()) {
      order.setArchived(true);
      order.setArchivedAt(Instant.now());
      order.setArchivedBy(actor);
      order.setUpdatedBy(actor);
    }
  }

  static void restoreInternal(DesignOrder order, UserAccount actor) {
    if (order.isArchived()) {
      order.setArchived(false);
      order.setArchivedAt(null);
      order.setArchivedBy(null);
      order.setUpdatedBy(actor);
    }
  }

  static Set<String> normalizeTags(Set<String> tags) {
    Set<String> result = new LinkedHashSet<>();
    if (tags != null) {
      for (String tag : tags) {
        result.add(normalizeTag(tag));
      }
    }
    if (result.size() > 20) {
      throw new BadRequestException("Допустимо не более 20 тегов");
    }
    return result;
  }

  static String normalizeTag(String value) {
    if (value == null || value.isBlank()) {
      throw new BadRequestException("Тег не может быть пустым");
    }
    String tag = value.trim().toLowerCase(Locale.ROOT);
    if (tag.length() > 50
        || tag.contains(";")
        || tag.contains("|")
        || tag.contains("\n")
        || tag.contains("\r")) {
      throw new BadRequestException("Недопустимый тег");
    }
    return tag;
  }
}
