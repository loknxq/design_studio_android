package com.designstudio.mapper;

import com.designstudio.domain.AuditEvent;
import com.designstudio.dto.AuditDtos.AuditResponse;
import org.mapstruct.Mapper;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface AuditEventMapper {
  AuditResponse toResponse(AuditEvent event);
}
