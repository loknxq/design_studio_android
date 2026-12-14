package com.designstudio.mapper;

import com.designstudio.domain.DesignOrder;
import com.designstudio.dto.OrderDtos.OrderRequest;
import com.designstudio.dto.OrderDtos.OrderResponse;
import org.mapstruct.BeanMapping;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface DesignOrderMapper {
  @Mapping(target = "clientId", source = "client.id")
  @Mapping(target = "clientName", source = "client.fullName")
  @Mapping(target = "designerId", source = "designer.id")
  @Mapping(target = "designerName", source = "designer.fullName")
  OrderResponse toResponse(DesignOrder order);

  @BeanMapping(ignoreByDefault = true)
  @Mapping(target = "externalId", expression = "java(request.externalId().trim().toUpperCase(java.util.Locale.ROOT))")
  @Mapping(target = "title", expression = "java(request.title().trim())")
  @Mapping(target = "description", expression = "java(request.description().trim())")
  @Mapping(target = "price", source = "price")
  @Mapping(target = "status", source = "status")
  @Mapping(target = "createdDate", source = "createdDate")
  @Mapping(target = "urgent", source = "urgent")
  void updateFromRequest(OrderRequest request, @MappingTarget DesignOrder order);
}
