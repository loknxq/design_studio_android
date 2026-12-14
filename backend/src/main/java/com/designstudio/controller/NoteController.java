package com.designstudio.controller;

import com.designstudio.dto.NoteDtos.*;
import com.designstudio.service.NoteService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/orders/{orderId}/notes")
@SecurityRequirement(name = "bearerAuth")
public class NoteController {
  private final NoteService notes;

  public NoteController(NoteService notes) {
    this.notes = notes;
  }

  @GetMapping
  @PreAuthorize("hasAnyRole('VIEWER','MANAGER','ADMIN')")
  public List<NoteResponse> list(@PathVariable UUID orderId) {
    return notes.list(orderId);
  }

  @PostMapping
  @PreAuthorize("hasAnyRole('MANAGER','ADMIN')")
  public ResponseEntity<NoteResponse> create(
      @PathVariable UUID orderId, @Valid @RequestBody NoteRequest request) {
    return ResponseEntity.status(201).body(notes.create(orderId, request));
  }

  @PutMapping("/{noteId}")
  @PreAuthorize("hasAnyRole('MANAGER','ADMIN')")
  public NoteResponse update(
      @PathVariable UUID orderId,
      @PathVariable UUID noteId,
      @Valid @RequestBody NoteRequest request) {
    return notes.update(orderId, noteId, request);
  }

  @DeleteMapping("/{noteId}")
  @PreAuthorize("hasAnyRole('MANAGER','ADMIN')")
  public ResponseEntity<Void> delete(
      @PathVariable UUID orderId,
      @PathVariable UUID noteId,
      @RequestParam(required = false) Long version) {
    notes.delete(orderId, noteId, version);
    return ResponseEntity.noContent().build();
  }
}
