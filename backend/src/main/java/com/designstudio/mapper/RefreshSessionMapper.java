package com.designstudio.mapper;

import com.designstudio.domain.RefreshSession;
import com.designstudio.dto.SessionDtos.SessionInfo;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface RefreshSessionMapper {
  @Mapping(target = "userId", source = "user.id")
  SessionInfo toInfo(RefreshSession session);
}
