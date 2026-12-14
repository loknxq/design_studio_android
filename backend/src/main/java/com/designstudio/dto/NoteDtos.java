package com.designstudio.dto;

import jakarta.validation.constraints.*;
import java.time.Instant;
import java.util.UUID;

public final class NoteDtos {
  private NoteDtos() {}

  public record NoteRequest(
      @NotBlank @Size(max = 4000) String body, boolean pinned, @PositiveOrZero Long version) {}

  public record NoteResponse(
      UUID id,
      UUID orderId,
      UUID authorId,
      String authorName,
      String body,
      boolean pinned,
      Instant createdAt,
      Instant updatedAt,
      long version) {}
}
