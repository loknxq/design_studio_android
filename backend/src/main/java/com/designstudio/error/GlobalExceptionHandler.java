package com.designstudio.error;

import com.designstudio.dto.ApiError;
import jakarta.persistence.OptimisticLockException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@RestControllerAdvice
public class GlobalExceptionHandler {
  private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

  @ExceptionHandler(NoResourceFoundException.class)
  public ResponseEntity<ApiError> noResource(
      NoResourceFoundException ex, HttpServletRequest request) {
    return build(
        HttpStatus.NOT_FOUND, "NOT_FOUND", "Страница или ресурс не найдены", request, Map.of());
  }

  @ExceptionHandler(NotFoundException.class)
  public ResponseEntity<ApiError> notFound(NotFoundException ex, HttpServletRequest request) {
    return build(HttpStatus.NOT_FOUND, "NOT_FOUND", ex.getMessage(), request, Map.of());
  }

  @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
  public ResponseEntity<ApiError> methodNotAllowed(
      HttpRequestMethodNotSupportedException ex, HttpServletRequest request) {
    return build(
        HttpStatus.METHOD_NOT_ALLOWED,
        "METHOD_NOT_ALLOWED",
        "HTTP-метод не поддерживается",
        request,
        Map.of());
  }

  @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
  public ResponseEntity<ApiError> unsupportedMediaType(
      HttpMediaTypeNotSupportedException ex, HttpServletRequest request) {
    return build(
        HttpStatus.UNSUPPORTED_MEDIA_TYPE,
        "UNSUPPORTED_MEDIA_TYPE",
        "Неподдерживаемый формат данных",
        request,
        Map.of());
  }

  @ExceptionHandler({
    HttpMessageNotReadableException.class,
    MissingServletRequestParameterException.class,
    MissingServletRequestPartException.class,
    HandlerMethodValidationException.class,
    MethodArgumentTypeMismatchException.class
  })
  public ResponseEntity<ApiError> malformedRequest(Exception ex, HttpServletRequest request) {
    return build(HttpStatus.BAD_REQUEST, "BAD_REQUEST", "Некорректный запрос", request, Map.of());
  }

  @ExceptionHandler({
    ConflictException.class,
    OptimisticLockException.class,
    OptimisticLockingFailureException.class
  })
  public ResponseEntity<ApiError> conflict(Exception ex, HttpServletRequest request) {
    return build(
        HttpStatus.CONFLICT,
        "CONFLICT",
        ex instanceof ConflictException
            ? ex.getMessage()
            : "Объект уже изменён другим пользователем",
        request,
        Map.of());
  }

  @ExceptionHandler({BadRequestException.class, ConstraintViolationException.class})
  public ResponseEntity<ApiError> badRequest(Exception ex, HttpServletRequest request) {
    return build(HttpStatus.BAD_REQUEST, "BAD_REQUEST", ex.getMessage(), request, Map.of());
  }

  @ExceptionHandler(AuthenticationFailedException.class)
  public ResponseEntity<ApiError> authentication(
      AuthenticationFailedException ex, HttpServletRequest request) {
    return build(
        HttpStatus.UNAUTHORIZED, "AUTHENTICATION_FAILED", ex.getMessage(), request, Map.of());
  }

  @ExceptionHandler(AccessDeniedException.class)
  public ResponseEntity<ApiError> accessDenied(
      AccessDeniedException ex, HttpServletRequest request) {
    return build(
        HttpStatus.FORBIDDEN, "ACCESS_DENIED", "Недостаточно прав для операции", request, Map.of());
  }

  @ExceptionHandler(MethodArgumentNotValidException.class)
  public ResponseEntity<ApiError> validation(
      MethodArgumentNotValidException ex, HttpServletRequest request) {
    Map<String, String> fields = new LinkedHashMap<>();
    ex.getBindingResult()
        .getFieldErrors()
        .forEach(error -> fields.putIfAbsent(error.getField(), error.getDefaultMessage()));

    return build(
        HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Проверьте заполнение полей", request, fields);
  }

  @ExceptionHandler(DataIntegrityViolationException.class)
  public ResponseEntity<ApiError> integrity(
      DataIntegrityViolationException ex, HttpServletRequest request) {
    // Имя SQL constraint не возвращается клиенту, так как раскрывает внутреннюю схему БД.
    return build(
        HttpStatus.CONFLICT,
        "DATA_CONFLICT",
        "Запись конфликтует с уже существующими данными",
        request,
        Map.of());
  }

  @ExceptionHandler(MaxUploadSizeExceededException.class)
  public ResponseEntity<ApiError> tooLarge(
      MaxUploadSizeExceededException ex, HttpServletRequest request) {
    return build(
        HttpStatus.PAYLOAD_TOO_LARGE,
        "FILE_TOO_LARGE",
        "Файл превышает допустимый размер",
        request,
        Map.of());
  }

  @ExceptionHandler(Exception.class)
  public ResponseEntity<ApiError> unexpected(Exception ex, HttpServletRequest request) {
    String correlationId = MDC.get("correlationId");
    log.error("Unhandled error, correlationId={}", correlationId, ex);

    return build(
        HttpStatus.INTERNAL_SERVER_ERROR,
        "INTERNAL_ERROR",
        "Внутренняя ошибка. Сообщите администратору correlation ID",
        request,
        Map.of());
  }

  private ResponseEntity<ApiError> build(
      HttpStatus status,
      String code,
      String message,
      HttpServletRequest request,
      Map<String, String> fields) {
    ApiError body =
        new ApiError(
            Instant.now(),
            status.value(),
            code,
            message,
            request.getRequestURI(),
            MDC.get("correlationId"),
            fields);

    return ResponseEntity.status(status)
        .contentType(MediaType.APPLICATION_JSON)
        .cacheControl(CacheControl.noStore())
        .body(body);
  }
}
