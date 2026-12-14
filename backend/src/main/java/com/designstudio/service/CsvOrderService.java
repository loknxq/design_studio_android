package com.designstudio.service;

import com.designstudio.config.AppProperties;
import com.designstudio.domain.*;
import com.designstudio.dto.ImportDtos.*;
import com.designstudio.dto.OrderDtos.OrderRequest;
import com.designstudio.error.BadRequestException;
import com.designstudio.filter.*;
import com.designstudio.repository.*;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import java.io.*;
import java.math.BigDecimal;
import java.nio.charset.*;
import java.time.LocalDate;
import java.util.*;
import org.apache.commons.csv.*;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class CsvOrderService {
  private static final String[] HEADERS = {
    "externalId",
    "title",
    "description",
    "price",
    "status",
    "createdDate",
    "clientEmail",
    "designerEmail",
    "urgent",
    "tags"
  };
  private final DesignOrderRepository orders;
  private final ClientRepository clients;
  private final DesignerRepository designers;
  private final OrderService orderService;
  private final SmartFilterParser filter;
  private final Validator validator;
  private final AppProperties properties;
  private final AuditService audit;

  public CsvOrderService(
      DesignOrderRepository orders,
      ClientRepository clients,
      DesignerRepository designers,
      OrderService orderService,
      SmartFilterParser filter,
      Validator validator,
      AppProperties properties,
      AuditService audit) {
    this.orders = orders;
    this.clients = clients;
    this.designers = designers;
    this.orderService = orderService;
    this.filter = filter;
    this.validator = validator;
    this.properties = properties;
    this.audit = audit;
  }

  @Transactional(readOnly = true)
  public ImportPreview preview(MultipartFile file, ImportMode mode) {
    ParsedFile parsed = parse(file, effective(mode));
    return new ImportPreview(
        parsed.total(),
        parsed.rows().size(),
        parsed.total() - parsed.rows().size(),
        parsed.issues());
  }

  public ImportResult apply(MultipartFile file, ImportMode mode) {
    ImportMode actual = effective(mode);
    ParsedFile parsed = parse(file, actual);
    int created = 0;
    int updated = 0;
    int skipped = parsed.total() - parsed.rows().size();
    List<RowIssue> issues = new ArrayList<>(parsed.issues());
    for (ParsedRow row : parsed.rows()) {
      try {
        if (orderService.importOne(row.request(), actual)) {
          created++;
        } else {
          updated++;
        }
      } catch (RuntimeException ex) {
        issues.add(new RowIssue(row.number(), "row", OrderService.safeFailure(ex)));
        skipped++;
      }
    }
    audit.record(
        "ORDER_CSV_IMPORTED",
        "DESIGN_ORDER",
        null,
        "Завершен импорт CSV",
        Map.of("created", created, "updated", updated, "skipped", skipped, "mode", actual.name()));
    return new ImportResult(parsed.total(), created, updated, skipped, List.copyOf(issues));
  }

  @Transactional
  public void export(String query, OutputStream output) throws IOException {
    Specification<DesignOrder> specification = OrderSpecifications.from(filter.parse(query));
    output.write("\ufeff".getBytes(StandardCharsets.UTF_8));
    // Не закрываем servlet output: его жизненным циклом управляет контейнер.
    Writer writer = new OutputStreamWriter(output, StandardCharsets.UTF_8);
    CSVPrinter csv = new CSVPrinter(writer, CSVFormat.DEFAULT.builder().setHeader(HEADERS).get());
    int page = 0;
    while (true) {
      Page<DesignOrder> chunk =
          orders.findAll(
              specification, PageRequest.of(page, 250, Sort.by("externalId").and(Sort.by("id"))));
      for (DesignOrder order : chunk) {
        csv.printRecord(
            safeCell(order.getExternalId()),
            safeCell(order.getTitle()),
            safeCell(order.getDescription()),
            order.getPrice(),
            order.getStatus(),
            order.getCreatedDate(),
            safeCell(order.getClient().getEmail()),
            safeCell(order.getDesigner().getEmail()),
            order.isUrgent(),
            safeCell(String.join(";", new TreeSet<>(order.getTags()))));
      }
      if (chunk.isLast()) {
        break;
      }
      page++;
    }
    csv.flush();
    audit.record(
        "ORDER_CSV_EXPORTED",
        "DESIGN_ORDER",
        null,
        "Экспортирована выборка заказов",
        Map.of("query", query == null ? "" : query));
  }

  private ParsedFile parse(MultipartFile file, ImportMode mode) {
    if (file == null || file.isEmpty()) {
      throw new BadRequestException("Выберите непустой CSV-файл");
    }
    if (file.getSize() > 5 * 1024 * 1024) {
      throw new BadRequestException("Размер CSV не должен превышать 5 МБ");
    }
    CSVFormat format =
        CSVFormat.DEFAULT
            .builder()
            .setHeader()
            .setSkipHeaderRecord(true)
            .setIgnoreEmptyLines(true)
            .setTrim(true)
            .setDuplicateHeaderMode(DuplicateHeaderMode.DISALLOW)
            .setAllowMissingColumnNames(false)
            .get();
    CharsetDecoder decoder =
        StandardCharsets.UTF_8
            .newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT);
    try (PushbackReader reader =
        new PushbackReader(
            new BufferedReader(new InputStreamReader(file.getInputStream(), decoder)), 1)) {
      int first = reader.read();
      if (first != -1 && first != '\ufeff') {
        reader.unread(first);
      }
      try (CSVParser csv = CSVParser.parse(reader, format)) {
        for (String header : HEADERS) {
          if (!csv.getHeaderMap().containsKey(header)) {
            throw new BadRequestException("Отсутствует колонка: " + header);
          }
        }
        return readRows(csv, mode);
      }
    } catch (BadRequestException ex) {
      throw ex;
    } catch (IOException | UncheckedIOException ex) {
      throw new BadRequestException(
          "Не удалось прочитать CSV. Нужен корректный файл UTF-8 с разделителем запятой");
    } catch (IllegalArgumentException ex) {
      throw new BadRequestException("Некорректный CSV: проверьте заголовок и кавычки");
    }
  }

  private ParsedFile readRows(CSVParser csv, ImportMode mode) {
    List<ParsedRow> rows = new ArrayList<>();
    List<RowIssue> issues = new ArrayList<>();
    Map<String, Long> codeRows = new HashMap<>();
    Set<String> duplicateCodes = new HashSet<>();
    int total = 0;

    for (CSVRecord record : csv) {
      total++;
      long number = record.getRecordNumber() + 1;
      if (total > properties.importLimits().maxRows()) {
        throw new BadRequestException(
            "CSV содержит больше " + properties.importLimits().maxRows() + " записей");
      }
      try {
        if (!record.isConsistent()) {
          throw new BadRequestException("Количество полей не совпадает с заголовком");
        }
        OrderRequest request = toRequest(record);
        String code = request.externalId().toUpperCase(Locale.ROOT);
        Long earlier = codeRows.putIfAbsent(code, number);
        if (earlier != null) {
          // При повторном коде отклоняем обе строки, включая уже проверенную первую.
          if (duplicateCodes.add(code)) {
            rows.removeIf(row -> row.number() == earlier);
            issues.add(new RowIssue(earlier, "externalId", "Дубликат кода внутри файла"));
          }
          issues.add(new RowIssue(number, "externalId", "Дубликат кода внутри файла"));
          continue;
        }
        if (!validateFields(request, number, issues)) {
          continue;
        }
        DesignOrder existing = orders.findByExternalIdIgnoreCase(request.externalId()).orElse(null);
        if (existing != null && mode == ImportMode.CREATE_ONLY) {
          issues.add(new RowIssue(number, "externalId", "Заказ с таким кодом уже существует"));
          continue;
        }
        if (existing != null && existing.isArchived()) {
          issues.add(
              new RowIssue(number, "externalId", "Архивный заказ сначала нужно восстановить"));
          continue;
        }
        checkReferences(request, existing);
        rows.add(new ParsedRow(number, request));
      } catch (RuntimeException ex) {
        issues.add(new RowIssue(number, "row", rowMessage(ex)));
      }
    }
    return new ParsedFile(total, List.copyOf(rows), List.copyOf(issues));
  }

  private boolean validateFields(OrderRequest request, long number, List<RowIssue> issues) {
    List<ConstraintViolation<OrderRequest>> violations =
        new ArrayList<>(validator.validate(request));
    violations.sort(Comparator.comparing(violation -> violation.getPropertyPath().toString()));
    for (ConstraintViolation<OrderRequest> violation : violations) {
      issues.add(
          new RowIssue(number, violation.getPropertyPath().toString(), violation.getMessage()));
    }
    return violations.isEmpty();
  }

  private void checkReferences(OrderRequest request, DesignOrder existing) {
    Client client =
        clients
            .findById(request.clientId())
            .orElseThrow(() -> new BadRequestException("Клиент не найден"));
    Designer designer =
        designers
            .findById(request.designerId())
            .orElseThrow(() -> new BadRequestException("Дизайнер не найден"));
    // Отключенную запись можно оставить в старом заказе, но нельзя назначить заново.
    if (!client.isActive()
        && (existing == null || !existing.getClient().getId().equals(client.getId()))) {
      throw new BadRequestException("Клиент отключен");
    }
    if (!designer.isActive()
        && (existing == null || !existing.getDesigner().getId().equals(designer.getId()))) {
      throw new BadRequestException("Дизайнер отключен");
    }
  }

  private OrderRequest toRequest(CSVRecord record) {
    Client client =
        clients
            .findByEmailIgnoreCase(required(record, "clientEmail"))
            .orElseThrow(
                () -> new BadRequestException("Не найден clientEmail в справочнике клиентов"));
    Designer designer =
        designers
            .findByEmailIgnoreCase(required(record, "designerEmail"))
            .orElseThrow(
                () -> new BadRequestException("Не найден designerEmail в справочнике дизайнеров"));
    BigDecimal price;
    LocalDate date;
    OrderStatus status;
    try {
      price = new BigDecimal(required(record, "price").replace(',', '.'));
    } catch (NumberFormatException ex) {
      throw new BadRequestException("Некорректная цена");
    }
    try {
      date = LocalDate.parse(required(record, "createdDate"));
    } catch (java.time.format.DateTimeParseException ex) {
      throw new BadRequestException("Дата должна иметь формат YYYY-MM-DD");
    }
    try {
      status = OrderStatus.valueOf(required(record, "status").toUpperCase(Locale.ROOT));
    } catch (IllegalArgumentException ex) {
      throw new BadRequestException("Статус: NEW, IN_PROGRESS, DONE или CANCELLED");
    }
    boolean urgent =
        switch (required(record, "urgent").toLowerCase(Locale.ROOT)) {
          case "true", "1", "да" -> true;
          case "false", "0", "нет" -> false;
          default -> throw new BadRequestException("urgent принимает true или false");
        };
    Set<String> tags = new LinkedHashSet<>();
    String tagCell = cell(record, "tags");
    if (!tagCell.isBlank()) {
      for (String tag : tagCell.split("[;|]", -1)) {
        if (tag.isBlank()) {
          throw new BadRequestException("Пустой тег между разделителями");
        }
        tags.add(tag.trim().toLowerCase(Locale.ROOT));
      }
    }
    return new OrderRequest(
        required(record, "externalId"),
        required(record, "title"),
        required(record, "description"),
        price,
        status,
        date,
        client.getId(),
        designer.getId(),
        urgent,
        tags,
        null);
  }

  private static String required(CSVRecord record, String field) {
    String value = cell(record, field);
    if (value.isBlank()) {
      throw new BadRequestException("Не заполнено поле " + field);
    }
    return value;
  }

  private static String cell(CSVRecord record, String field) {
    String value = record.get(field).trim();
    // safeCell удваивает ведущий апостроф и добавляет один перед формулой.
    if (value.startsWith("''")) {
      return value.substring(1);
    }
    if (value.startsWith("'") && formulaPrefix(value.substring(1))) {
      return value.substring(1);
    }
    return value;
  }

  static String safeCell(String value) {
    if (value == null) {
      return "";
    }
    if (value.startsWith("'") || formulaPrefix(value)) {
      return "'" + value;
    }
    return value;
  }

  private static boolean formulaPrefix(String value) {
    String stripped = value.stripLeading();
    return !stripped.isEmpty() && "=+-@".indexOf(stripped.charAt(0)) >= 0;
  }

  private static String rowMessage(RuntimeException ex) {
    return ex instanceof BadRequestException ? ex.getMessage() : "Некорректные данные строки";
  }

  private static ImportMode effective(ImportMode mode) {
    return mode == null ? ImportMode.CREATE_ONLY : mode;
  }

  private record ParsedRow(long number, OrderRequest request) {}

  private record ParsedFile(int total, List<ParsedRow> rows, List<RowIssue> issues) {}
}
