package com.designstudio.controller;

import com.designstudio.config.AppProperties;
import com.designstudio.domain.Role;
import com.designstudio.dto.AuthDtos.AuthResponse;
import com.designstudio.dto.AuthDtos.ChangePasswordRequest;
import com.designstudio.dto.AuthDtos.ClientType;
import com.designstudio.dto.AuthDtos.CurrentUser;
import com.designstudio.dto.AuthDtos.InitialPasswordChangeRequest;
import com.designstudio.dto.AuthDtos.LoginRequest;
import com.designstudio.dto.AuthDtos.RefreshRequest;
import com.designstudio.service.AuthService;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.time.Duration;
import java.time.Instant;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
  private static final String REFRESH_COOKIE = "designstudio_refresh";
  private static final String SWAGGER_COOKIE = "designstudio_swagger";
  private final AuthService auth;
  private final AppProperties properties;

  public AuthController(AuthService auth, AppProperties properties) {
    this.auth = auth;
    this.properties = properties;
  }

  @PostMapping("/login")
  public AuthResponse login(
      @Valid @RequestBody LoginRequest request, HttpServletResponse response) {
    AuthResponse issued = auth.login(request);
    if (request.effectiveClientType() == ClientType.WEB) {
      setRefreshCookie(response, issued.refreshToken(), issued.refreshExpiresAt());
      syncSwaggerCookie(response, issued);
      return withoutRefreshToken(issued);
    }
    return issued;
  }

  @PostMapping("/refresh")
  public AuthResponse refresh(
      @Valid @RequestBody(required = false) RefreshRequest request,
      @CookieValue(name = REFRESH_COOKIE, required = false) String cookie,
      HttpServletResponse response) {
    boolean web = cookie != null && !cookie.isBlank();
    String raw = web ? cookie : request == null ? null : request.refreshToken();
    AuthResponse issued = auth.refresh(raw);
    if (web) {
      setRefreshCookie(response, issued.refreshToken(), issued.refreshExpiresAt());
      syncSwaggerCookie(response, issued);
      return withoutRefreshToken(issued);
    }
    return issued;
  }

  @PostMapping("/logout")
  public ResponseEntity<Void> logout(
      @Valid @RequestBody(required = false) RefreshRequest request,
      @CookieValue(name = REFRESH_COOKIE, required = false) String cookie,
      HttpServletResponse response) {
    auth.logout(cookie != null ? cookie : request == null ? null : request.refreshToken());
    clearRefreshCookie(response);
    clearSwaggerCookie(response);
    return ResponseEntity.noContent().build();
  }

  @GetMapping("/me")
  public CurrentUser me() {
    return auth.me();
  }

  @PostMapping("/change-password")
  public ResponseEntity<Void> changePassword(
      @Valid @RequestBody ChangePasswordRequest request, HttpServletResponse response) {
    auth.changePassword(request);
    clearRefreshCookie(response);
    clearSwaggerCookie(response);
    return ResponseEntity.noContent().build();
  }


  @PostMapping("/change-initial-password")
  public ResponseEntity<Void> changeInitialPassword(
      @Valid @RequestBody InitialPasswordChangeRequest request, HttpServletResponse response) {
    auth.changeInitialPassword(request);
    clearRefreshCookie(response);
    clearSwaggerCookie(response);
    return ResponseEntity.noContent().build();
  }

  private void setRefreshCookie(HttpServletResponse response, String value, Instant expiresAt) {
    Duration maxAge = Duration.between(Instant.now(), expiresAt);
    ResponseCookie cookie =
        ResponseCookie.from(REFRESH_COOKIE, value)
            .httpOnly(true)
            .secure(properties.cookieSecure())
            .sameSite("Strict")
            .path("/api/auth")
            .maxAge(maxAge.isNegative() ? Duration.ZERO : maxAge)
            .build();
    response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
  }

  private void clearRefreshCookie(HttpServletResponse response) {
    ResponseCookie cookie =
        ResponseCookie.from(REFRESH_COOKIE, "")
            .httpOnly(true)
            .secure(properties.cookieSecure())
            .sameSite("Strict")
            .path("/api/auth")
            .maxAge(Duration.ZERO)
            .build();
    response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
  }


  private void syncSwaggerCookie(HttpServletResponse response, AuthResponse issued) {
    boolean admin = issued.user().roles().contains(Role.ADMIN);
    boolean permanentPassword = !issued.user().passwordChangeRequired();

    if (!admin || !permanentPassword) {
      clearSwaggerCookie(response);
      return;
    }

    Duration maxAge = Duration.between(Instant.now(), issued.accessExpiresAt());

    ResponseCookie cookie =
        ResponseCookie.from(SWAGGER_COOKIE, issued.accessToken())
            .httpOnly(true)
            .secure(properties.cookieSecure())
            .sameSite("Strict")
            .path("/")
            .maxAge(maxAge.isNegative() ? Duration.ZERO : maxAge)
            .build();

    response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
  }

  private void clearSwaggerCookie(HttpServletResponse response) {
    ResponseCookie cookie =
        ResponseCookie.from(SWAGGER_COOKIE, "")
            .httpOnly(true)
            .secure(properties.cookieSecure())
            .sameSite("Strict")
            .path("/")
            .maxAge(Duration.ZERO)
            .build();

    response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
  }

  private static AuthResponse withoutRefreshToken(AuthResponse source) {
    return new AuthResponse(
        source.accessToken(),
        source.accessExpiresAt(),
        null,
        source.refreshExpiresAt(),
        source.user());
  }
}
