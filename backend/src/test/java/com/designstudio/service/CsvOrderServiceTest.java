package com.designstudio.service;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.designstudio.config.AppProperties;
import com.designstudio.domain.*;
import com.designstudio.dto.ImportDtos.*;
import com.designstudio.error.BadRequestException;
import com.designstudio.filter.SmartFilterParser;
import com.designstudio.repository.*;
import jakarta.validation.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.mock.web.MockMultipartFile;

class CsvOrderServiceTest {
  private static final String HEADER =
      "externalId,title,description,price,status,createdDate,clientEmail,designerEmail,urgent,tags\n";
  private static ValidatorFactory factory;
  private CsvOrderService csv;
  private DesignOrderRepository orders;
  private OrderService orderService;

  @BeforeAll
  static void validator() {
    factory = Validation.buildDefaultValidatorFactory();
  }

  @AfterAll
  static void closeValidator() {
    factory.close();
  }

  @BeforeEach
  void setup() {
    orders = mock(DesignOrderRepository.class);
    orderService = mock(OrderService.class);
    var clients = mock(ClientRepository.class);
    var designers = mock(DesignerRepository.class);
    Client client = new Client(UUID.randomUUID());
    client.setEmail("client@example.org");
    client.setFullName("Клиент");
    Designer designer = new Designer(UUID.randomUUID());
    designer.setEmail("designer@example.org");
    designer.setFullName("Дизайнер");
    when(clients.findByEmailIgnoreCase(client.getEmail())).thenReturn(Optional.of(client));
    when(clients.findById(client.getId())).thenReturn(Optional.of(client));
    when(designers.findByEmailIgnoreCase(designer.getEmail())).thenReturn(Optional.of(designer));
    when(designers.findById(designer.getId())).thenReturn(Optional.of(designer));
    var properties =
        new AppProperties(
            null, null, null, false, false, new AppProperties.ImportLimits(100), null);
    csv =
        new CsvOrderService(
            orders,
            clients,
            designers,
            orderService,
            new SmartFilterParser(),
            factory.getValidator(),
            properties,
            mock(AuditService.class));
  }

  @Test
  void previewCountsRecordsRatherThanIndividualValidationIssues() {
    String bad = row("BAD", "x".repeat(201), "-1.001", "бренд");
    var result =
        csv.preview(
            file(HEADER + row("GOOD", "Логотип", "25000", "бренд;веб") + bad),
            ImportMode.CREATE_ONLY);
    assertThat(result.totalRows()).isEqualTo(2);
    assertThat(result.validRows()).isEqualTo(1);
    assertThat(result.invalidRows()).isEqualTo(1);
    assertThat(result.issues()).hasSizeGreaterThanOrEqualTo(3);
  }

  @Test
  void duplicateCodesRejectEveryConflictingRowCaseInsensitively() {
    var result =
        csv.preview(
            file(HEADER + row("DS-1", "Первый", "100", "a") + row("ds-1", "Второй", "200", "b")),
            ImportMode.CREATE_ONLY);
    assertThat(result.validRows()).isZero();
    assertThat(result.invalidRows()).isEqualTo(2);
    assertThat(result.issues()).extracting(RowIssue::row).containsExactlyInAnyOrder(2L, 3L);
  }

  @Test
  void missingAndDuplicatedHeadersAreRejected() {
    assertThatThrownBy(
            () -> csv.preview(file("externalId,title\nDS-1,Title\n"), ImportMode.CREATE_ONLY))
        .isInstanceOf(BadRequestException.class);
    assertThatThrownBy(() -> csv.preview(file(HEADER.strip() + ",title\n"), ImportMode.CREATE_ONLY))
        .isInstanceOf(BadRequestException.class);
  }

  @Test
  void bomAndBothTagDelimitersAreAccepted() {
    var result =
        csv.preview(
            file(
                "\ufeff"
                    + HEADER
                    + row("A-1", "Логотип", "100", "бренд;веб")
                    + row("A-2", "Сайт", "200", "бренд|сайт")),
            ImportMode.CREATE_ONLY);
    assertThat(result.validRows()).isEqualTo(2);
    assertThat(result.issues()).isEmpty();
  }

  @Test
  void malformedColumnCountCreatesOneRowIssue() {
    var result = csv.preview(file(HEADER + "DS-1,Incomplete\n"), ImportMode.CREATE_ONLY);
    assertThat(result.totalRows()).isEqualTo(1);
    assertThat(result.invalidRows()).isEqualTo(1);
  }

  @Test
  void applyReportsOnlyCommittedRowsAndKeepsOtherRows() {
    when(orderService.importOne(any(), eq(ImportMode.CREATE_ONLY)))
        .thenReturn(true)
        .thenThrow(new com.designstudio.error.ConflictException("Код занят"));
    var result =
        csv.apply(
            file(
                HEADER + row("A-1", "Логотип", "100", "бренд") + row("A-2", "Сайт", "200", "сайт")),
            ImportMode.CREATE_ONLY);
    assertThat(result.created()).isEqualTo(1);
    assertThat(result.skipped()).isEqualTo(1);
    assertThat(result.issues()).hasSize(1);
  }

  @Test
  void protectedCsvCellsRoundTripWithoutChangingApostropheContent() {
    when(orderService.importOne(any(), eq(ImportMode.CREATE_ONLY))).thenReturn(true);
    String[] titles = {"'=1+1", "'literal", "=SUM(A1)"};
    for (int i = 0; i < titles.length; i++)
      csv.apply(
          file(HEADER + row("RT-" + i, CsvOrderService.safeCell(titles[i]), "100", "tag")),
          ImportMode.CREATE_ONLY);
    var captured =
        org.mockito.ArgumentCaptor.forClass(com.designstudio.dto.OrderDtos.OrderRequest.class);
    verify(orderService, times(3)).importOne(captured.capture(), eq(ImportMode.CREATE_ONLY));
    assertThat(captured.getAllValues())
        .extracting(com.designstudio.dto.OrderDtos.OrderRequest::title)
        .containsExactly(titles);
  }

  private static String row(String code, String title, String price, String tags) {
    return code
        + ","
        + title
        + ",Описание,"
        + price
        + ",NEW,2026-01-01,client@example.org,designer@example.org,false,"
        + tags
        + "\n";
  }

  private static MockMultipartFile file(String text) {
    return new MockMultipartFile(
        "file", "orders.csv", "text/csv", text.getBytes(StandardCharsets.UTF_8));
  }
}
