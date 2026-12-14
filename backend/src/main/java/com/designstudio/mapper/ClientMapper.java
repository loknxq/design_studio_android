package com.designstudio.mapper;

import com.designstudio.domain.Client;
import com.designstudio.dto.ReferenceDtos.ClientRequest;
import com.designstudio.dto.ReferenceDtos.ClientResponse;
import java.util.Locale;
import org.mapstruct.AfterMapping;
import org.mapstruct.BeanMapping;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.NullValuePropertyMappingStrategy;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface ClientMapper {
  ClientResponse toResponse(Client client);

  @BeanMapping(ignoreByDefault = true, nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
  @Mapping(target = "fullName", source = "fullName")
  @Mapping(target = "email", source = "email")
  @Mapping(target = "phone", source = "phone")
  @Mapping(target = "active", source = "active")
  void updateFromRequest(ClientRequest request, @MappingTarget Client client);

  @AfterMapping
  default void normalize(@MappingTarget Client client) {
    client.setFullName(client.getFullName().trim());
    client.setEmail(client.getEmail().trim().toLowerCase(Locale.ROOT));
    client.setPhone(client.getPhone().trim());
  }
}
