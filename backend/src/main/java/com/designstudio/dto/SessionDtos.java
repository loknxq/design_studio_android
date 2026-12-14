package com.designstudio.dto;

import java.time.Instant;
import java.util.UUID;

public final class SessionDtos {
  private SessionDtos() {}

  public record SessionInfo(UUID id, UUID userId, Instant expiresAt, Instant revokedAt, UUID replacedBy) {}
}
