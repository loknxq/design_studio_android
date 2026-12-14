package com.designstudio.security;

import com.designstudio.domain.UserAccount;
import com.designstudio.repository.UserAccountRepository;
import io.jsonwebtoken.Claims;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.UUID;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;


@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {
  private final JwtService jwtService;
  private final UserAccountRepository users;

  public JwtAuthenticationFilter(JwtService jwtService, UserAccountRepository users) {
    this.jwtService = jwtService;
    this.users = users;
  }

  private static final String SWAGGER_COOKIE = "designstudio_swagger";

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
      throws ServletException, IOException {
    if (SecurityContextHolder.getContext().getAuthentication() == null) {
      String token = bearerToken(request);

      if (token == null && isSwaggerRequest(request)) {
        token = cookieValue(request, SWAGGER_COOKIE);
      }

      authenticate(token);
    }

    filterChain.doFilter(request, response);
  }

  private String bearerToken(HttpServletRequest request) {
    String header = request.getHeader("Authorization");
    return header != null && header.startsWith("Bearer ") ? header.substring(7) : null;
  }

  private boolean isSwaggerRequest(HttpServletRequest request) {
    String uri = request.getRequestURI();
    return uri.equals("/swagger-ui.html")
        || uri.startsWith("/swagger-ui/")
        || uri.equals("/v3/api-docs")
        || uri.startsWith("/v3/api-docs/");
  }

  private String cookieValue(HttpServletRequest request, String name) {
    Cookie[] cookies = request.getCookies();
    if (cookies == null) {
      return null;
    }

    for (Cookie cookie : cookies) {
      if (name.equals(cookie.getName())
          && cookie.getValue() != null
          && !cookie.getValue().isBlank()) {
        return cookie.getValue();
      }
    }

    return null;
  }

  private void authenticate(String token) {
    if (token == null || token.isBlank()) {
      return;
    }

    try {
      Claims claims = jwtService.parse(token);
      UUID userId = UUID.fromString(claims.getSubject());

      UserAccount user = users.findById(userId).orElse(null);
      Long tokenVersion = claims.get("av", Long.class);
      if (user == null || !user.isEnabled() || tokenVersion == null) {
        return;
      }
      // При смене пароля или отключении пользователя версия в БД увеличивается.
      if (tokenVersion.longValue() != user.getAuthVersion()) {
        return;
      }

      UserPrincipal principal = UserPrincipal.from(user);
      UsernamePasswordAuthenticationToken authentication =
          new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities());
      SecurityContextHolder.getContext().setAuthentication(authentication);
    } catch (RuntimeException ignored) {
      SecurityContextHolder.clearContext();
    }
  }
}
