package com.designstudio.mapper;

import com.designstudio.domain.Designer;
import com.designstudio.dto.ReferenceDtos.DesignerRequest;
import com.designstudio.dto.ReferenceDtos.DesignerResponse;
import java.util.Locale;
import org.mapstruct.AfterMapping;
import org.mapstruct.BeanMapping;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.NullValuePropertyMappingStrategy;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface DesignerMapper {
  DesignerResponse toResponse(Designer designer);

  @BeanMapping(ignoreByDefault = true, nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
  @Mapping(target = "fullName", source = "fullName")
  @Mapping(target = "specialization", source = "specialization")
  @Mapping(target = "email", source = "email")
  @Mapping(target = "active", source = "active")
  void updateFromRequest(DesignerRequest request, @MappingTarget Designer designer);

  @AfterMapping
  default void normalize(@MappingTarget Designer designer) {
    designer.setFullName(designer.getFullName().trim());
    designer.setSpecialization(designer.getSpecialization().trim());
    designer.setEmail(designer.getEmail().trim().toLowerCase(Locale.ROOT));
  }
}
