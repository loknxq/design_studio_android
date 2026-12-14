package com.designstudio.controller;

import com.designstudio.dto.ReferenceDtos.*;
import com.designstudio.service.DesignerService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/designers")
@SecurityRequirement(name = "bearerAuth")
public class DesignerController {
  private final DesignerService service;

  public DesignerController(DesignerService service) {
    this.service = service;
  }

  @GetMapping
  @PreAuthorize("hasAnyRole('VIEWER','MANAGER','ADMIN')")
  public List<DesignerResponse> list() {
    return service.designers();
  }

  @PostMapping
  @PreAuthorize("hasRole('ADMIN')")
  public ResponseEntity<DesignerResponse> create(@Valid @RequestBody DesignerRequest request) {
    return ResponseEntity.status(201).body(service.createDesigner(request));
  }

  @PutMapping("/{id}")
  @PreAuthorize("hasRole('ADMIN')")
  public DesignerResponse update(
      @PathVariable UUID id, @Valid @RequestBody DesignerRequest request) {
    return service.updateDesigner(id, request);
  }

  @DeleteMapping("/{id}")
  @PreAuthorize("hasRole('ADMIN')")
  public DesignerResponse disable(@PathVariable UUID id) {
    return service.disableDesigner(id);
  }
}
