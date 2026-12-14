package com.designstudio.service;

import com.designstudio.domain.Client;
import com.designstudio.dto.ReferenceDtos.ClientRequest;
import com.designstudio.dto.ReferenceDtos.ClientResponse;
import com.designstudio.error.ConflictException;
import com.designstudio.error.NotFoundException;
import com.designstudio.mapper.ClientMapper;
import com.designstudio.repository.ClientRepository;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ClientService {
  private final ClientRepository clients;
  private final ClientMapper mapper;
  private final AuditService audit;

  public ClientService(ClientRepository clients, ClientMapper mapper, AuditService audit) {
    this.clients = clients;
    this.mapper = mapper;
    this.audit = audit;
  }

  @Transactional(readOnly = true)
  public List<ClientResponse> clients() {
    return clients.findAllByOrderByFullNameAsc().stream()
        .map(mapper::toResponse)
        .toList();
  }

  @Transactional
  public ClientResponse createClient(ClientRequest request) {
    checkEmail(request.email(), null);
    Client client = new Client(UUID.randomUUID());
    mapper.updateFromRequest(request, client);
    client = clients.saveAndFlush(client);
    audit.record(
        "CLIENT_CREATED", "CLIENT", client.getId(),
        "Создан клиент " + client.getFullName(), Map.of());
    return mapper.toResponse(client);
  }

  @Transactional
  public ClientResponse updateClient(UUID id, ClientRequest request) {
    Client client = requireClient(id);
    OrderService.verifyVersion(request.version(), client.getVersion());
    checkEmail(request.email(), id);
    mapper.updateFromRequest(request, client);
    clients.flush();
    audit.record(
        "CLIENT_UPDATED", "CLIENT", id,
        "Изменен клиент " + client.getFullName(), Map.of("active", client.isActive()));
    return mapper.toResponse(client);
  }

  @Transactional
  public ClientResponse disableClient(UUID id) {
    Client client = requireClient(id);
    client.setActive(false);
    clients.flush();
    audit.record("CLIENT_DISABLED", "CLIENT", id, "Клиент отключен", Map.of());
    return mapper.toResponse(client);
  }

  private Client requireClient(UUID id) {
    return clients.findById(id)
        .orElseThrow(() -> new NotFoundException("Клиент не найден"));
  }

  private void checkEmail(String email, UUID currentId) {
    Client existing = clients.findByEmailIgnoreCase(email.trim()).orElse(null);
    if (existing != null && !existing.getId().equals(currentId)) {
      throw new ConflictException("Email клиента уже используется");
    }
  }
}
