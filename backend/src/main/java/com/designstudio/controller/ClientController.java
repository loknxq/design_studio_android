package com.designstudio.controller;

import com.designstudio.dto.ReferenceDtos.*;
import com.designstudio.service.ClientService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/clients")
@SecurityRequirement(name = "bearerAuth")
public class ClientController {
  private final ClientService service;

  public ClientController(ClientService service) {
    this.service = service;
  }

  @GetMapping
  @PreAuthorize("hasAnyRole('VIEWER','MANAGER','ADMIN')")
  public List<ClientResponse> list() {
    return service.clients();
  }

  @PostMapping
  @PreAuthorize("hasRole('ADMIN')")
  public ResponseEntity<ClientResponse> create(@Valid @RequestBody ClientRequest request) {
    return ResponseEntity.status(201).body(service.createClient(request));
  }

  @PutMapping("/{id}")
  @PreAuthorize("hasRole('ADMIN')")
  public ClientResponse update(@PathVariable UUID id, @Valid @RequestBody ClientRequest request) {
    return service.updateClient(id, request);
  }

  @DeleteMapping("/{id}")
  @PreAuthorize("hasRole('ADMIN')")
  public ClientResponse disable(@PathVariable UUID id) {
    return service.disableClient(id);
  }
}
