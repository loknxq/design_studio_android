package com.designstudio.error;

import com.designstudio.dto.ApiError;
import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.time.Instant;
import java.util.Map;
import org.slf4j.MDC;
import org.springframework.boot.web.servlet.error.ErrorController;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AppErrorController implements ErrorController {

  @RequestMapping("/error")
  public ResponseEntity<ApiError> error(HttpServletRequest request, HttpServletResponse response) {
    Object statusAttribute = request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE);
    int status = statusAttribute instanceof Integer value ? value : 500;
    if (status < 400 || status > 599) {
      status = 500;
    }
    Object pathAttribute = request.getAttribute(RequestDispatcher.ERROR_REQUEST_URI);
    String path = pathAttribute == null ? request.getRequestURI() : pathAttribute.toString();
    String correlationId = MDC.get("correlationId");
    if (correlationId == null) {
      correlationId = response.getHeader("X-Correlation-ID");
    }

    HttpStatus httpStatus = HttpStatus.resolve(status);
    String code = httpStatus == null ? "HTTP_ERROR" : httpStatus.name();
    String message =
        switch (status) {
          case 400 -> "Некорректный запрос";
          case 401 -> "Требуется авторизация";
          case 403 -> "Недостаточно прав для операции";
          case 404 -> "Ресурс не найден";
          case 405 -> "HTTP-метод не поддерживается";
          case 409 -> "Конфликт данных";
          case 413 -> "Файл превышает допустимый размер";
          case 415 -> "Неподдерживаемый формат данных";
          default -> status >= 500 ? "Внутренняя ошибка сервера" : "Не удалось выполнить запрос";
        };
    ApiError body =
        new ApiError(Instant.now(), status, code, message, path, correlationId, Map.of());

    return ResponseEntity.status(status)
        .contentType(MediaType.APPLICATION_JSON)
        .cacheControl(CacheControl.noStore())
        .body(body);
  }
}
