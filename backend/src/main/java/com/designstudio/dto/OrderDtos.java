package com.designstudio.dto;

import com.designstudio.domain.OrderPriority;
import com.designstudio.domain.OrderStatus;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public final class OrderDtos {
  private OrderDtos() {}

  public record OrderRequest(
      @NotBlank
          @Size(max = 100)
          @Pattern(
              regexp = "[A-Za-z0-9][A-Za-z0-9._-]{0,99}",
              message = "код содержит латинские буквы, цифры, точку, дефис или подчеркивание")
          String externalId,
      @NotBlank @Size(max = 200) String title,
      @NotBlank @Size(max = 10000) String description,
      @NotNull @DecimalMin("0.01") @DecimalMax("9999999999.99") @Digits(integer = 10, fraction = 2)
          BigDecimal price,
      @NotNull OrderStatus status,
      @NotNull LocalDate createdDate,
      @NotNull UUID clientId,
      @NotNull UUID designerId,
      boolean urgent,
      @Size(max = 20)
          Set<
                  @NotBlank @Size(max = 50)
                  @Pattern(
                      regexp = "[^;|\r\n]+",
                      message = "тег не должен содержать разделители ; | или перевод строки")
                  String>
              tags,
      @PositiveOrZero Long version) {}

  public record OrderResponse(
      UUID id,
      String externalId,
      String title,
      String description,
      BigDecimal price,
      OrderStatus status,
      LocalDate createdDate,
      UUID clientId,
      String clientName,
      UUID designerId,
      String designerName,
      boolean urgent,
      OrderPriority priority,
      boolean archived,
      Instant archivedAt,
      Set<String> tags,
      Instant createdAt,
      Instant updatedAt,
      long version) {}

  public enum BulkAction {
    ARCHIVE,
    RESTORE,
    SET_STATUS,
    ADD_TAG,
    REMOVE_TAG
  }

  public record BulkRequest(
      @NotNull @Size(min = 1, max = 500) Set<@NotNull UUID> ids,
      @NotNull BulkAction action,
      OrderStatus status,
      @Size(max = 50) String tag) {}

  public record BulkResult(int requested, int succeeded, List<BulkFailure> failures) {}

  public record BulkFailure(UUID id, String message) {}
}
