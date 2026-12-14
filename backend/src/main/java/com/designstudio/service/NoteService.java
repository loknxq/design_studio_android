package com.designstudio.service;

import com.designstudio.domain.*;
import com.designstudio.dto.NoteDtos.*;
import com.designstudio.error.*;
import com.designstudio.mapper.OrderNoteMapper;
import com.designstudio.repository.*;
import com.designstudio.security.CurrentUserService;
import java.util.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class NoteService {
  private final OrderNoteRepository notes;
  private final DesignOrderRepository orders;
  private final CurrentUserService currentUser;
  private final AuditService audit;
  private final OrderNoteMapper mapper;

  public NoteService(
      OrderNoteRepository notes,
      DesignOrderRepository orders,
      CurrentUserService currentUser,
      AuditService audit,
      OrderNoteMapper mapper) {
    this.notes = notes;
    this.orders = orders;
    this.currentUser = currentUser;
    this.audit = audit;
    this.mapper = mapper;
  }

  @Transactional(readOnly = true)
  public List<NoteResponse> list(UUID orderId) {
    requireOrder(orderId);
    return notes.findByOrderIdOrderByPinnedDescCreatedAtDesc(orderId).stream()
        .map(mapper::toResponse)
        .toList();
  }

  @Transactional
  public NoteResponse create(UUID orderId, NoteRequest request) {
    DesignOrder order = requireOrder(orderId);
    OrderService.requireEditable(order);
    OrderNote note =
        notes.saveAndFlush(
            new OrderNote(
                UUID.randomUUID(),
                order,
                currentUser.requireEntity(),
                request.body().trim(),
                request.pinned()));
    audit.record(
        "NOTE_CREATED",
        "ORDER_NOTE",
        note.getId(),
        "Добавлена заметка к заказу",
        Map.of("orderId", orderId));
    return mapper.toResponse(note);
  }

  @Transactional
  public NoteResponse update(UUID orderId, UUID noteId, NoteRequest request) {
    OrderNote note = requireNote(orderId, noteId);
    OrderService.requireEditable(note.getOrder());
    checkAuthor(note);
    OrderService.verifyVersion(request.version(), note.getVersion());
    mapper.updateFromRequest(request, note);
    notes.flush();
    audit.record(
        "NOTE_UPDATED", "ORDER_NOTE", noteId, "Изменена заметка", Map.of("orderId", orderId));
    return mapper.toResponse(note);
  }

  @Transactional
  public void delete(UUID orderId, UUID noteId, Long version) {
    OrderNote note = requireNote(orderId, noteId);
    OrderService.requireEditable(note.getOrder());
    checkAuthor(note);
    if (version != null) {
      OrderService.verifyVersion(version, note.getVersion());
    }
    notes.delete(note);
    notes.flush();
    audit.record(
        "NOTE_DELETED", "ORDER_NOTE", noteId, "Удалена заметка", Map.of("orderId", orderId));
  }

  private DesignOrder requireOrder(UUID id) {
    return orders.findById(id).orElseThrow(() -> new NotFoundException("Заказ не найден"));
  }

  private OrderNote requireNote(UUID orderId, UUID noteId) {
    OrderNote note =
        notes.findById(noteId).orElseThrow(() -> new NotFoundException("Заметка не найдена"));
    if (!note.getOrder().getId().equals(orderId)) {
      throw new NotFoundException("Заметка не найдена");
    }
    return note;
  }

  private void checkAuthor(OrderNote note) {
    UserAccount actor = currentUser.requireEntity();
    if (!note.getAuthor().getId().equals(actor.getId()) && !actor.getRoles().contains(Role.ADMIN)) {
      throw new AccessDeniedException("Изменять заметку может ее автор или администратор");
    }
  }

}
