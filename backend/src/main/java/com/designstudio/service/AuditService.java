package com.designstudio.service;

import com.designstudio.domain.AuditEvent;
import com.designstudio.dto.AuditDtos.AuditResponse;
import com.designstudio.mapper.AuditEventMapper;
import com.designstudio.repository.AuditEventRepository;
import com.designstudio.security.UserPrincipal;
import com.designstudio.web.RequestMetadata;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuditService {
  private final AuditEventRepository events;
  private final ObjectMapper objectMapper;
  private final RequestMetadata metadata;
  private final AuditEventMapper mapper;

  public AuditService(
      AuditEventRepository events, ObjectMapper objectMapper, RequestMetadata metadata,
      AuditEventMapper mapper) {
    this.events = events;
    this.objectMapper = objectMapper;
    this.metadata = metadata;
    this.mapper = mapper;
  }

  @Transactional
  public void record(
      String eventType,
      String entityType,
      UUID entityId,
      String summary,
      Map<String, ?> safeDetails) {
    UserPrincipal principal = currentPrincipal();
    write(
        principal == null ? null : principal.id(),
        principal == null ? null : principal.email(),
        eventType,
        entityType,
        entityId,
        summary,
        safeDetails);
  }

  @Transactional
  public void recordForUser(
      UUID actorId,
      String actorEmail,
      String eventType,
      String summary,
      Map<String, ?> safeDetails) {
    write(actorId, actorEmail, eventType, "USER", actorId, summary, safeDetails);
  }

  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public void recordLoginFailure(UUID actorId, String attemptedEmail) {
    write(
        actorId,
        attemptedEmail,
        "LOGIN_FAILED",
        "USER",
        actorId,
        "Неудачная попытка входа",
        Map.of());
  }

  private void write(
      UUID actorId,
      String actorEmail,
      String eventType,
      String entityType,
      UUID entityId,
      String summary,
      Map<String, ?> safeDetails) {
    String json = null;
    if (safeDetails != null && !safeDetails.isEmpty()) {
      try {
        json = objectMapper.writeValueAsString(safeDetails);
      } catch (JsonProcessingException ignored) {
        json = "{\"serialization\":\"failed\"}";
      }
    }
    events.save(
        new AuditEvent(
            UUID.randomUUID(),
            actorId,
            actorEmail,
            eventType,
            entityType,
            entityId,
            summary,
            metadata.correlationId(),
            metadata.ipAddress(),
            metadata.userAgent(),
            json));
  }

  @Transactional(readOnly = true)
  public Page<AuditResponse> search(String query, Pageable pageable) {
    String normalized = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
    if (normalized.length() > 500)
      throw new com.designstudio.error.BadRequestException("Поисковый запрос слишком длинный");
    Specification<AuditEvent> spec =
        (root, cq, cb) -> {
          if (normalized.isBlank()) return cb.conjunction();
          String like =
              "%" + normalized.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
          return cb.or(
              cb.like(cb.lower(root.get("actorEmail")), like, '\\'),
              cb.like(cb.lower(root.get("eventType")), like, '\\'),
              cb.like(cb.lower(root.get("entityType")), like, '\\'),
              cb.like(cb.lower(root.get("summary")), like, '\\'),
              cb.like(cb.lower(root.get("correlationId")), like, '\\'));
        };
    return events.findAll(spec, pageable).map(mapper::toResponse);
  }

  private static UserPrincipal currentPrincipal() {
    Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
    return authentication != null
            && authentication.getPrincipal() instanceof UserPrincipal principal
        ? principal
        : null;
  }
}
