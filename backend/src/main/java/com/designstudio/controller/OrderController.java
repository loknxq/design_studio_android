package com.designstudio.controller;

import com.designstudio.dto.ImportDtos.*;
import com.designstudio.dto.OrderDtos.*;
import com.designstudio.dto.PageResponse;
import com.designstudio.service.*;
import com.designstudio.web.PageableFactory;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.io.IOException;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/orders")
@SecurityRequirement(name = "bearerAuth")
public class OrderController {
  private final OrderService orders;
  private final CsvOrderService csv;
  private final PageableFactory pages;

  public OrderController(OrderService orders, CsvOrderService csv, PageableFactory pages) {
    this.orders = orders;
    this.csv = csv;
    this.pages = pages;
  }

  @GetMapping
  @PreAuthorize("hasAnyRole('VIEWER','MANAGER','ADMIN')")
  public PageResponse<OrderResponse> search(
      @RequestParam(defaultValue = "") String q,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "25") int size,
      @RequestParam(defaultValue = "createdDate,desc") String sort) {
    return PageResponse.from(orders.search(q, pages.orders(page, size, sort)));
  }

  @GetMapping("/{id}")
  @PreAuthorize("hasAnyRole('VIEWER','MANAGER','ADMIN')")
  public OrderResponse get(@PathVariable UUID id) {
    return orders.get(id);
  }

  @PostMapping
  @PreAuthorize("hasAnyRole('MANAGER','ADMIN')")
  public ResponseEntity<OrderResponse> create(@Valid @RequestBody OrderRequest request) {
    return ResponseEntity.status(201).body(orders.create(request));
  }

  @PutMapping("/{id}")
  @PreAuthorize("hasAnyRole('MANAGER','ADMIN')")
  public OrderResponse update(@PathVariable UUID id, @Valid @RequestBody OrderRequest request) {
    return orders.update(id, request);
  }

  @DeleteMapping("/{id}")
  @PreAuthorize("hasAnyRole('MANAGER','ADMIN')")
  public OrderResponse archive(@PathVariable UUID id) {
    return orders.archive(id);
  }

  @PostMapping("/{id}/restore")
  @PreAuthorize("hasAnyRole('MANAGER','ADMIN')")
  public OrderResponse restore(@PathVariable UUID id) {
    return orders.restore(id);
  }

  @DeleteMapping("/{id}/permanent")
  @PreAuthorize("hasRole('ADMIN')")
  public ResponseEntity<Void> permanent(
      @PathVariable UUID id,
      @RequestHeader(name = "X-Confirm-Delete", required = false) String confirm) {
    orders.permanentDelete(id, confirm);
    return ResponseEntity.noContent().build();
  }

  @PostMapping("/bulk")
  @PreAuthorize("hasAnyRole('MANAGER','ADMIN')")
  public BulkResult bulk(@Valid @RequestBody BulkRequest request) {
    return orders.bulk(request);
  }

  @PostMapping(value = "/import/preview", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @PreAuthorize("hasAnyRole('MANAGER','ADMIN')")
  public ImportPreview preview(
      @RequestPart("file") MultipartFile file,
      @RequestParam(defaultValue = "CREATE_ONLY") ImportMode mode) {
    return csv.preview(file, mode);
  }

  @PostMapping(value = "/import/apply", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @PreAuthorize("hasAnyRole('MANAGER','ADMIN')")
  public ImportResult apply(
      @RequestPart("file") MultipartFile file,
      @RequestParam(defaultValue = "CREATE_ONLY") ImportMode mode) {
    return csv.apply(file, mode);
  }

  @GetMapping(value = "/export", produces = "text/csv;charset=UTF-8")
  @PreAuthorize("hasAnyRole('VIEWER','MANAGER','ADMIN')")
  public void export(@RequestParam(defaultValue = "") String q, HttpServletResponse response)
      throws IOException {
    response.setContentType("text/csv;charset=UTF-8");
    response.setHeader(
        HttpHeaders.CONTENT_DISPOSITION,
        "attachment; filename=design-orders-" + LocalDate.now() + ".csv");
    csv.export(q, response.getOutputStream());
  }
}
