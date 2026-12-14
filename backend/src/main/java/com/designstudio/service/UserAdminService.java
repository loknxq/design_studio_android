package com.designstudio.service;

import com.designstudio.domain.Role;
import com.designstudio.domain.UserAccount;
import com.designstudio.dto.UserDtos.CreateUserRequest;
import com.designstudio.dto.UserDtos.ResetPasswordRequest;
import com.designstudio.dto.UserDtos.UpdateUserRequest;
import com.designstudio.dto.UserDtos.UserResponse;
import com.designstudio.error.ConflictException;
import com.designstudio.error.NotFoundException;
import com.designstudio.mapper.UserAccountMapper;
import com.designstudio.repository.RefreshSessionRepository;
import com.designstudio.repository.UserAccountRepository;
import com.designstudio.security.CurrentUserService;
import com.designstudio.security.PasswordPolicy;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserAdminService {
  private final UserAccountRepository users;
  private final RefreshSessionRepository sessions;
  private final PasswordEncoder encoder;
  private final PasswordPolicy policy;
  private final CurrentUserService currentUser;
  private final AuditService audit;
  private final UserAccountMapper mapper;

  public UserAdminService(
      UserAccountRepository users,
      RefreshSessionRepository sessions,
      PasswordEncoder encoder,
      PasswordPolicy policy,
      CurrentUserService currentUser,
      AuditService audit,
      UserAccountMapper mapper) {
    this.users = users;
    this.sessions = sessions;
    this.encoder = encoder;
    this.policy = policy;
    this.currentUser = currentUser;
    this.audit = audit;
    this.mapper = mapper;
  }

  @Transactional(readOnly = true)
  public Page<UserResponse> list(Pageable pageable) {
    return users.findAll(pageable).map(mapper::toResponse);
  }

  @Transactional
  public UserResponse create(CreateUserRequest request) {
    String email = normalizeEmail(request.email());
    if (users.existsByEmailIgnoreCase(email))
      throw new ConflictException("Пользователь с таким email уже существует");
    policy.validate(request.temporaryPassword(), email);
    UserAccount user =
        new UserAccount(
            UUID.randomUUID(),
            email,
            request.displayName().trim(),
            encoder.encode(request.temporaryPassword()),
            normalizeRoles(request.roles()));
    user.setPasswordChangeRequired(true);
    users.saveAndFlush(user);
    audit.record(
        "USER_CREATED",
        "USER",
        user.getId(),
        "Создан пользователь " + email,
        Map.of("roles", user.getRoles()));
    return mapper.toResponse(user);
  }

  @Transactional
  public UserResponse update(UUID id, UpdateUserRequest request) {
    UserAccount user = require(id);
    if (request.version() != user.getVersion())
      throw new ConflictException("Пользователь уже изменён. Обновите список");
    String email = normalizeEmail(request.email());
    UserAccount sameEmail = users.findByEmailIgnoreCase(email).orElse(null);
    if (sameEmail != null && !sameEmail.getId().equals(id)) {
      throw new ConflictException("Пользователь с таким email уже существует");
    }
    Set<Role> roles = normalizeRoles(request.roles());
    UserAccount actor = currentUser.requireEntity();
    if (actor.getId().equals(id) && (!request.enabled() || !roles.contains(Role.ADMIN))) {
      throw new AccessDeniedException(
          "Администратор не может отключить себя или снять свою последнюю роль ADMIN");
    }
    mapper.updateFromRequest(request, user);
    if (!request.enabled()) {
      user.invalidateAccessTokens();
      sessions.revokeAllForUser(id, Instant.now());
    }
    users.saveAndFlush(user);
    audit.record(
        "USER_UPDATED",
        "USER",
        id,
        "Изменён пользователь " + email,
        Map.of("roles", roles, "enabled", request.enabled()));
    return mapper.toResponse(user);
  }

  @Transactional
  public void resetPassword(UUID id, ResetPasswordRequest request) {
    UserAccount user = require(id);
    policy.validate(request.temporaryPassword(), user.getEmail());
    user.setPasswordHash(encoder.encode(request.temporaryPassword()));
    user.invalidateAccessTokens();
    user.setPasswordChangeRequired(true);
    user.setFailedLoginAttempts(0);
    user.setLockedUntil(null);
    users.saveAndFlush(user);
    sessions.revokeAllForUser(id, Instant.now());
    audit.record(
        "USER_PASSWORD_RESET", "USER", id, "Администратор сбросил пароль пользователя", Map.of());
  }

  private UserAccount require(UUID id) {
    return users.findById(id).orElseThrow(() -> new NotFoundException("Пользователь не найден"));
  }

  private static Set<Role> normalizeRoles(Set<Role> roles) {
    if (roles == null || roles.isEmpty())
      throw new ConflictException("У пользователя должна быть хотя бы одна роль");
    return Set.copyOf(roles);
  }

  private static String normalizeEmail(String email) {
    return email.trim().toLowerCase(Locale.ROOT);
  }
}
