package com.designstudio.dto;

import jakarta.validation.constraints.*;
import java.time.Instant;
import java.util.UUID;

public final class ReferenceDtos {
  private ReferenceDtos() {}

  public record ClientRequest(
      @NotBlank @Size(max = 150) String fullName,
      @NotBlank @Email @Size(max = 150) String email,
      @NotBlank
          @Size(max = 30)
          @Pattern(regexp = "[+0-9() -]{7,30}", message = "некорректный телефон")
          String phone,
      Boolean active,
      @PositiveOrZero Long version) {}

  public record ClientResponse(
      UUID id,
      String fullName,
      String email,
      String phone,
      boolean active,
      Instant createdAt,
      Instant updatedAt,
      long version) {}

  public record DesignerRequest(
      @NotBlank @Size(max = 150) String fullName,
      @NotBlank @Size(max = 100) String specialization,
      @NotBlank @Email @Size(max = 150) String email,
      Boolean active,
      @PositiveOrZero Long version) {}

  public record DesignerResponse(
      UUID id,
      String fullName,
      String specialization,
      String email,
      boolean active,
      Instant createdAt,
      Instant updatedAt,
      long version) {}
}
