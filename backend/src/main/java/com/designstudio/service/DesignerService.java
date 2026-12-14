package com.designstudio.service;

import com.designstudio.domain.Designer;
import com.designstudio.dto.ReferenceDtos.DesignerRequest;
import com.designstudio.dto.ReferenceDtos.DesignerResponse;
import com.designstudio.error.ConflictException;
import com.designstudio.error.NotFoundException;
import com.designstudio.mapper.DesignerMapper;
import com.designstudio.repository.DesignerRepository;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DesignerService {
  private final DesignerRepository designers;
  private final DesignerMapper mapper;
  private final AuditService audit;

  public DesignerService(DesignerRepository designers, DesignerMapper mapper, AuditService audit) {
    this.designers = designers;
    this.mapper = mapper;
    this.audit = audit;
  }

  @Transactional(readOnly = true)
  public List<DesignerResponse> designers() {
    return designers.findAllByOrderByFullNameAsc().stream()
        .map(mapper::toResponse)
        .toList();
  }

  @Transactional
  public DesignerResponse createDesigner(DesignerRequest request) {
    checkEmail(request.email(), null);
    Designer designer = new Designer(UUID.randomUUID());
    mapper.updateFromRequest(request, designer);
    designer = designers.saveAndFlush(designer);
    audit.record(
        "DESIGNER_CREATED", "DESIGNER", designer.getId(),
        "Создан дизайнер " + designer.getFullName(), Map.of());
    return mapper.toResponse(designer);
  }

  @Transactional
  public DesignerResponse updateDesigner(UUID id, DesignerRequest request) {
    Designer designer = requireDesigner(id);
    OrderService.verifyVersion(request.version(), designer.getVersion());
    checkEmail(request.email(), id);
    mapper.updateFromRequest(request, designer);
    designers.flush();
    audit.record(
        "DESIGNER_UPDATED", "DESIGNER", id,
        "Изменен дизайнер " + designer.getFullName(), Map.of("active", designer.isActive()));
    return mapper.toResponse(designer);
  }

  @Transactional
  public DesignerResponse disableDesigner(UUID id) {
    Designer designer = requireDesigner(id);
    designer.setActive(false);
    designers.flush();
    audit.record("DESIGNER_DISABLED", "DESIGNER", id, "Дизайнер отключен", Map.of());
    return mapper.toResponse(designer);
  }

  private Designer requireDesigner(UUID id) {
    return designers.findById(id)
        .orElseThrow(() -> new NotFoundException("Дизайнер не найден"));
  }

  private void checkEmail(String email, UUID currentId) {
    Designer existing = designers.findByEmailIgnoreCase(email.trim()).orElse(null);
    if (existing != null && !existing.getId().equals(currentId)) {
      throw new ConflictException("Email дизайнера уже используется");
    }
  }
}
