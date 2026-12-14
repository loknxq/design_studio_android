package com.designstudio.mapper;

import com.designstudio.domain.UserAccount;
import com.designstudio.dto.AuthDtos.CurrentUser;
import com.designstudio.dto.UserDtos.UpdateUserRequest;
import com.designstudio.dto.UserDtos.UserResponse;
import org.mapstruct.BeanMapping;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface UserAccountMapper {
  @Mapping(target = "roles", expression = "java(java.util.Set.copyOf(user.getRoles()))")
  UserResponse toResponse(UserAccount user);

  @Mapping(target = "roles", expression = "java(java.util.Set.copyOf(user.getRoles()))")
  CurrentUser toCurrentUser(UserAccount user);

  @BeanMapping(ignoreByDefault = true)
  @Mapping(target = "email", expression = "java(request.email().trim().toLowerCase(java.util.Locale.ROOT))")
  @Mapping(target = "displayName", expression = "java(request.displayName().trim())")
  @Mapping(target = "enabled", source = "enabled")
  @Mapping(target = "roles", expression = "java(java.util.Set.copyOf(request.roles()))")
  void updateFromRequest(UpdateUserRequest request, @MappingTarget UserAccount user);
}
