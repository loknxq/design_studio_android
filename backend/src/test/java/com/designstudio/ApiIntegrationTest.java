package com.designstudio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.designstudio.domain.Role;
import com.designstudio.domain.UserAccount;
import com.designstudio.repository.UserAccountRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Полные HTTP-сценарии: роли, версии, архив, CSV, заметки и отзыв токенов. */
@SpringBootTest(properties = "app.permanent-delete-enabled=true")
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ApiIntegrationTest {
  private static final String PASSWORD = "Secure!2026TestPass";
  private static final String NEW_PASSWORD = "Replaced!2026Pass";
  @Autowired MockMvc mvc;
  @Autowired ObjectMapper json;
  @Autowired UserAccountRepository users;
  @Autowired PasswordEncoder encoder;
  private String adminEmail, managerEmail, viewerEmail;

  @BeforeAll
  void fixture() {
    adminEmail = account(Role.ADMIN, false);
    managerEmail = account(Role.MANAGER, false);
    viewerEmail = account(Role.VIEWER, false);
  }

  private String account(Role role, boolean temporary) {
    String email = "test-" + UUID.randomUUID() + "@example.org";
    UserAccount u =
        new UserAccount(
            UUID.randomUUID(), email, "Тест " + role, encoder.encode(PASSWORD), Set.of(role));
    u.setPasswordChangeRequired(temporary);
    users.saveAndFlush(u);
    return email;
  }

  private JsonNode login(String email, String password) throws Exception {
    return body(
        mvc.perform(
                post("/api/auth/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        json.writeValueAsString(
                            Map.of("email", email, "password", password, "clientType", "NATIVE"))))
            .andExpect(status().isOk()));
  }

  private String token(String email) throws Exception {
    return login(email, PASSWORD).get("accessToken").asText();
  }

  private JsonNode body(ResultActions result) throws Exception {
    return json.readTree(
        result.andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8));
  }

  private ResultActions call(MockHttpServletRequestBuilder req, String token, Object data)
      throws Exception {
    if (token != null) req.header("Authorization", "Bearer " + token);
    if (data != null)
      req.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(data));
    return mvc.perform(req);
  }

  private JsonNode client(String t) throws Exception {
    return body(
        call(
                post("/api/clients"),
                t,
                Map.of(
                    "fullName",
                    "Заказчик " + UUID.randomUUID(),
                    "email",
                    "client-" + UUID.randomUUID() + "@example.org",
                    "phone",
                    "+79001234567",
                    "active",
                    true))
            .andExpect(status().isCreated()));
  }

  private JsonNode designer(String t) throws Exception {
    return body(
        call(
                post("/api/designers"),
                t,
                Map.of(
                    "fullName",
                    "Дизайнер " + UUID.randomUUID(),
                    "email",
                    "designer-" + UUID.randomUUID() + "@example.org",
                    "specialization",
                    "Веб-дизайн",
                    "active",
                    true))
            .andExpect(status().isCreated()));
  }

  private ObjectNode orderInput(String t) throws Exception {
    ObjectNode n = json.createObjectNode();
    n.put("externalId", "TEST-" + UUID.randomUUID());
    n.put("title", "Новый дизайн упаковки");
    n.put("description", "Фирменный стиль и макеты");
    n.put("price", 150000);
    n.put("status", "NEW");
    n.put("createdDate", "2026-01-15");
    n.put("clientId", client(t).get("id").asText());
    n.put("designerId", designer(t).get("id").asText());
    n.put("urgent", true);
    n.putArray("tags").add("брендинг");
    return n;
  }

  private JsonNode create(String t, ObjectNode n) throws Exception {
    return body(call(post("/api/orders"), t, n).andExpect(status().isCreated()));
  }

  @Test
  void anonymousRequestsHaveUnifiedErrorsAndCorrelationId() throws Exception {
    mvc.perform(get("/api/orders").header("X-Correlation-ID", "kr3-integration"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("status").value(401))
        .andExpect(jsonPath("correlationId").value("kr3-integration"))
        .andExpect(jsonPath("trace").doesNotExist())
        .andExpect(header().string("X-Correlation-ID", "kr3-integration"));
    mvc.perform(get("/actuator/health"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("status").value("UP"));
  }

  @Test
  void rolesAreEnforcedByServer() throws Exception {
    String v = token(viewerEmail), m = token(managerEmail), a = token(adminEmail);
    call(get("/api/orders"), v, null).andExpect(status().isOk());
    ObjectNode input = orderInput(a);
    call(post("/api/orders"), v, input).andExpect(status().isForbidden());
    call(post("/api/orders"), m, input).andExpect(status().isCreated());
    call(get("/api/admin/users"), v, null).andExpect(status().isForbidden());
    call(get("/api/admin/audit"), m, null).andExpect(status().isForbidden());
    call(
            post("/api/clients"),
            m,
            Map.of(
                "fullName",
                "Клиент",
                "email",
                "x@example.org",
                "phone",
                "+79001234567",
                "active",
                true))
        .andExpect(status().isForbidden());
    call(get("/v3/api-docs"), a, null)
        .andExpect(status().isOk())
        .andExpect(jsonPath("info.title").value(containsString("Дизайн")));
  }

  @Test
  void temporaryPasswordGateAndPasswordChangeRevokeExistingCredentials() throws Exception {
    String email = account(Role.MANAGER, true);
    JsonNode auth = login(email, PASSWORD);
    String old = auth.get("accessToken").asText();
    call(get("/api/orders"), old, null)
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("code").value("PASSWORD_CHANGE_REQUIRED"));
    call(post("/api/auth/change-initial-password"), old, Map.of("newPassword", NEW_PASSWORD))
        .andExpect(status().isNoContent());
    call(get("/api/auth/me"), old, null).andExpect(status().isUnauthorized());
    call(post("/api/auth/refresh"), null, Map.of("refreshToken", auth.get("refreshToken").asText()))
        .andExpect(status().isUnauthorized());
    JsonNode next = login(email, NEW_PASSWORD);
    assertThat(next.path("user").path("passwordChangeRequired").asBoolean()).isFalse();
    call(get("/api/orders"), next.get("accessToken").asText(), null).andExpect(status().isOk());
  }

  @Test
  void refreshRotationDetectsReplayAndPersistsRevocation() throws Exception {
    String email = account(Role.VIEWER, false);
    JsonNode first = login(email, PASSWORD);
    JsonNode next =
        body(
            call(
                    post("/api/auth/refresh"),
                    null,
                    Map.of("refreshToken", first.get("refreshToken").asText()))
                .andExpect(status().isOk()));
    assertThat(next.get("refreshToken").asText()).isNotEqualTo(first.get("refreshToken").asText());
    call(
            post("/api/auth/refresh"),
            null,
            Map.of("refreshToken", first.get("refreshToken").asText()))
        .andExpect(status().isUnauthorized());
    call(post("/api/auth/refresh"), null, Map.of("refreshToken", next.get("refreshToken").asText()))
        .andExpect(status().isUnauthorized());
    call(get("/api/auth/me"), next.get("accessToken").asText(), null)
        .andExpect(status().isUnauthorized());
  }

  @Test
  void logoutRevokesRefreshSessionAndWebTokenStaysHttpOnly() throws Exception {
    JsonNode auth = login(viewerEmail, PASSWORD);
    call(post("/api/auth/logout"), null, Map.of("refreshToken", auth.get("refreshToken").asText()))
        .andExpect(status().isNoContent());
    call(post("/api/auth/refresh"), null, Map.of("refreshToken", auth.get("refreshToken").asText()))
        .andExpect(status().isUnauthorized());
    mvc.perform(
            post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    json.writeValueAsString(
                        Map.of("email", viewerEmail, "password", PASSWORD, "clientType", "WEB"))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("refreshToken").doesNotExist())
        .andExpect(
            header()
                .stringValues(
                    "Set-Cookie",
                    hasItem(
                        allOf(
                            containsString("designstudio_refresh="),
                            containsString("HttpOnly"),
                            containsString("SameSite=Strict")))));
  }

  @Test
  void orderVersionsAndComputedPriorityAreServerControlled() throws Exception {
    String a = token(adminEmail);
    ObjectNode input = orderInput(a);
    JsonNode made = create(a, input);
    assertThat(made.get("priority").asText()).isEqualTo("HIGH");
    assertThat(made.get("createdAt").isTextual()).isTrue();
    input.put("version", made.get("version").asLong());
    input.put("status", "DONE");
    JsonNode updated =
        body(
            call(put("/api/orders/" + made.get("id").asText()), a, input)
                .andExpect(status().isOk()));
    assertThat(updated.get("priority").asText()).isEqualTo("LOW");
    assertThat(updated.get("version").asLong()).isGreaterThan(made.get("version").asLong());
    call(put("/api/orders/" + made.get("id").asText()), a, input).andExpect(status().isConflict());
    input.remove("version");
    call(put("/api/orders/" + made.get("id").asText()), a, input)
        .andExpect(status().isBadRequest());
  }

  @Test
  void searchAllFiltersPaginationSortAndInvalidQueries() throws Exception {
    String a = token(adminEmail);
    ObjectNode input = orderInput(a);
    JsonNode made = create(a, input);
    String q =
        input.get("externalId").asText()
            + " client:"
            + input.get("clientId").asText()
            + " designer:"
            + input.get("designerId").asText()
            + " status:NEW urgent:true priority:HIGH tag:брендинг archived:false price>=100000";
    call(get("/api/orders").param("q", q).param("size", "1").param("sort", "price,desc"), a, null)
        .andExpect(status().isOk())
        .andExpect(jsonPath("totalElements").value(1))
        .andExpect(jsonPath("content[0].id").value(made.get("id").asText()));
    for (String sort : List.of("title,asc", "createdDate,desc", "externalId,asc"))
      call(get("/api/orders").param("sort", sort), a, null).andExpect(status().isOk());
    call(get("/api/orders").param("size", "101"), a, null).andExpect(status().isBadRequest());
    call(get("/api/orders").param("page", "-1"), a, null).andExpect(status().isBadRequest());
    call(get("/api/orders").param("sort", "passwordHash,asc"), a, null)
        .andExpect(status().isBadRequest());
    call(get("/api/orders").param("q", "price>=bad"), a, null).andExpect(status().isBadRequest());
    call(get("/api/orders").param("q", "' OR 1=1 --"), a, null)
        .andExpect(status().isOk())
        .andExpect(jsonPath("totalElements").value(0));
  }

  @Test
  void archiveRestoreAndAdminOnlyPermanentDeletion() throws Exception {
    String a = token(adminEmail), m = token(managerEmail);
    ObjectNode input = orderInput(a);
    JsonNode made = create(a, input);
    String path = "/api/orders/" + made.get("id").asText();
    call(delete(path + "/permanent").header("X-Confirm-Delete", "PERMANENTLY_DELETE"), m, null)
        .andExpect(status().isForbidden());
    JsonNode archived =
        body(
            call(delete(path), m, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("archived").value(true)));
    input.put("version", archived.get("version").asLong());
    call(put(path), m, input).andExpect(status().isConflict());
    call(post(path + "/restore"), m, null)
        .andExpect(status().isOk())
        .andExpect(jsonPath("archived").value(false));
    call(delete(path), m, null).andExpect(status().isOk());
    call(delete(path + "/permanent"), a, null).andExpect(status().isBadRequest());
    call(delete(path + "/permanent").header("X-Confirm-Delete", "PERMANENTLY_DELETE"), a, null)
        .andExpect(status().isNoContent());
    call(get(path), a, null).andExpect(status().isNotFound());
  }

  @Test
  void bulkCommitsValidRecordsAndReportsEachFailure() throws Exception {
    String a = token(adminEmail);
    JsonNode made = create(a, orderInput(a));
    String id = made.get("id").asText();
    call(
            post("/api/orders/bulk"),
            a,
            Map.of("ids", List.of(id, UUID.randomUUID().toString()), "action", "ARCHIVE"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("requested").value(2))
        .andExpect(jsonPath("succeeded").value(1))
        .andExpect(jsonPath("failures", hasSize(1)));
    call(get("/api/orders/" + id), a, null).andExpect(jsonPath("archived").value(true));
    call(post("/api/orders/bulk"), a, Map.of("ids", List.of(id), "action", "RESTORE"))
        .andExpect(status().isOk());
    call(
            post("/api/orders/bulk"),
            a,
            Map.of("ids", List.of(id), "action", "SET_STATUS", "status", "IN_PROGRESS"))
        .andExpect(status().isOk());
    call(
            post("/api/orders/bulk"),
            a,
            Map.of("ids", List.of(id), "action", "ADD_TAG", "tag", "согласовано"))
        .andExpect(status().isOk());
    call(get("/api/orders/" + id), a, null).andExpect(jsonPath("tags", hasItem("согласовано")));
    call(
            post("/api/orders/bulk"),
            a,
            Map.of("ids", List.of(id), "action", "REMOVE_TAG", "tag", "согласовано"))
        .andExpect(status().isOk());
    call(get("/api/orders/" + id), a, null)
        .andExpect(jsonPath("tags", not(hasItem("согласовано"))));
  }

  @Test
  void notesKeepAuthorAndSupportVersionedEditing() throws Exception {
    String a = token(adminEmail);
    JsonNode made = create(a, orderInput(a));
    String path = "/api/orders/" + made.get("id").asText() + "/notes";
    JsonNode note =
        body(
            call(post(path), a, Map.of("body", "Согласовать палитру", "pinned", true))
                .andExpect(status().isCreated()));
    assertThat(note.get("authorId").asText()).isNotBlank();
    assertThat(note.get("createdAt").asText()).isNotBlank();
    call(get(path), a, null)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[0].pinned").value(true));
    ObjectNode edit =
        json.createObjectNode()
            .put("body", "Палитра согласована")
            .put("pinned", false)
            .put("version", note.get("version").asLong());
    call(put(path + "/" + note.get("id").asText()), a, edit).andExpect(status().isOk());
    call(put(path + "/" + note.get("id").asText()), a, edit).andExpect(status().isConflict());
    call(delete(path + "/" + note.get("id").asText()), a, null).andExpect(status().isNoContent());
    call(get(path), a, null).andExpect(jsonPath("$", hasSize(0)));
  }

  @Test
  void csvPreviewApplyUpsertAndFilteredExport() throws Exception {
    String a = token(adminEmail);
    JsonNode c = client(a), d = designer(a);
    String code = "CSV-" + UUID.randomUUID();
    String header =
        "externalId,title,description,price,status,createdDate,clientEmail,designerEmail,urgent,tags\n";
    String line =
        code
            + ",CSV заказ,Макеты,120000,NEW,2026-01-15,"
            + c.get("email").asText()
            + ","
            + d.get("email").asText()
            + ",true,web\n";
    MockMultipartFile file =
        new MockMultipartFile(
            "file", "orders.csv", "text/csv", (header + line).getBytes(StandardCharsets.UTF_8));
    mvc.perform(
            multipart("/api/orders/import/preview")
                .file(file)
                .header("Authorization", "Bearer " + a))
        .andExpect(status().isOk())
        .andExpect(jsonPath("validRows").value(1))
        .andExpect(jsonPath("invalidRows").value(0));
    call(get("/api/orders").param("q", code), a, null)
        .andExpect(jsonPath("totalElements").value(0));
    mvc.perform(
            multipart("/api/orders/import/apply").file(file).header("Authorization", "Bearer " + a))
        .andExpect(status().isOk())
        .andExpect(jsonPath("created").value(1));
    mvc.perform(
            multipart("/api/orders/import/preview")
                .file(file)
                .header("Authorization", "Bearer " + a))
        .andExpect(status().isOk())
        .andExpect(jsonPath("invalidRows").value(1));
    mvc.perform(
            multipart("/api/orders/import/apply")
                .file(file)
                .param("mode", "UPSERT_BY_EXTERNAL_ID")
                .header("Authorization", "Bearer " + a))
        .andExpect(status().isOk())
        .andExpect(jsonPath("updated").value(1));
    call(get("/api/orders/export").param("q", code), a, null)
        .andExpect(status().isOk())
        .andExpect(content().string(containsString(code.toUpperCase(java.util.Locale.ROOT))))
        .andExpect(header().string("Content-Disposition", containsString(".csv")));
    MockMultipartFile bad =
        new MockMultipartFile(
            "file",
            "bad.csv",
            "text/csv",
            (header + line.replace("120000", "-1")).getBytes(StandardCharsets.UTF_8));
    mvc.perform(
            multipart("/api/orders/import/preview")
                .file(bad)
                .param("mode", "UPSERT_BY_EXTERNAL_ID")
                .header("Authorization", "Bearer " + a))
        .andExpect(status().isOk())
        .andExpect(jsonPath("invalidRows").value(1));
  }

  @Test
  void adminCreateResetAndDisableUserWithoutExposingPassword() throws Exception {
    String a = token(adminEmail), email = "new-" + UUID.randomUUID() + "@example.org";
    JsonNode u =
        body(
            call(
                    post("/api/admin/users"),
                    a,
                    Map.of(
                        "email",
                        email,
                        "displayName",
                        "Новый менеджер",
                        "temporaryPassword",
                        PASSWORD,
                        "roles",
                        List.of("MANAGER")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("passwordHash").doesNotExist())
                .andExpect(jsonPath("temporaryPassword").doesNotExist()));
    JsonNode old = login(email, PASSWORD);
    call(
            post("/api/admin/users/" + u.get("id").asText() + "/reset-password"),
            a,
            Map.of("temporaryPassword", NEW_PASSWORD))
        .andExpect(status().isNoContent());
    call(get("/api/auth/me"), old.get("accessToken").asText(), null)
        .andExpect(status().isUnauthorized());
    JsonNode beforeDisable = login(email, NEW_PASSWORD);
    UserAccount current = users.findById(UUID.fromString(u.get("id").asText())).orElseThrow();
    call(
            put("/api/admin/users/" + u.get("id").asText()),
            a,
            Map.of(
                "email",
                email,
                "displayName",
                "Отключён",
                "roles",
                List.of("MANAGER"),
                "enabled",
                false,
                "version",
                current.getVersion()))
        .andExpect(status().isOk());
    call(post("/api/auth/login"), null, Map.of("email", email, "password", NEW_PASSWORD))
        .andExpect(status().isUnauthorized());
    current = users.findById(UUID.fromString(u.get("id").asText())).orElseThrow();
    call(
            put("/api/admin/users/" + u.get("id").asText()),
            a,
            Map.of(
                "email",
                email,
                "displayName",
                "Включён повторно",
                "roles",
                List.of("MANAGER"),
                "enabled",
                true,
                "version",
                current.getVersion()))
        .andExpect(status().isOk());
    call(get("/api/auth/me"), beforeDisable.get("accessToken").asText(), null)
        .andExpect(status().isUnauthorized());
  }

  @Test
  void unsuccessfulLoginIsAuditedAndRateLimited() throws Exception {
    String email = account(Role.VIEWER, false);
    for (int i = 0; i < 5; i++)
      call(post("/api/auth/login"), null, Map.of("email", email, "password", "Wrong!2026Password"))
          .andExpect(status().isUnauthorized());
    call(post("/api/auth/login"), null, Map.of("email", email, "password", PASSWORD))
        .andExpect(status().isUnauthorized());
    assertThat(users.findByEmailIgnoreCase(email).orElseThrow().getLockedUntil()).isNotNull();
    String a = token(adminEmail);
    call(get("/api/admin/audit").param("q", email).param("sort", "occurred,desc"), a, null)
        .andExpect(status().isOk())
        .andExpect(jsonPath("totalElements", greaterThanOrEqualTo(5)))
        .andExpect(jsonPath("content[0].actorEmail").value(email))
        .andExpect(jsonPath("content[0].eventType").value("LOGIN_FAILED"));
  }

  @Test
  void invalidInputsReturn400AndMissingRecordReturns404() throws Exception {
    String a = token(adminEmail);
    ObjectNode n = orderInput(a);
    n.put("price", -1);
    call(post("/api/orders"), a, n)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("validationErrors.price").exists());
    call(get("/api/orders/not-a-uuid"), a, null).andExpect(status().isBadRequest());
    call(get("/api/orders/" + UUID.randomUUID()), a, null).andExpect(status().isNotFound());
    call(
            post("/api/auth/change-password"),
            a,
            Map.of("currentPassword", PASSWORD, "newPassword", "Аа1!".repeat(25)))
        .andExpect(status().isBadRequest());
    call(get("/api/analytics/summary"), a, null)
        .andExpect(status().isOk())
        .andExpect(jsonPath("total").isNumber())
        .andExpect(jsonPath("averagePrice").isNumber())
        .andExpect(jsonPath("byStatus").exists())
        .andExpect(jsonPath("byDesigner").exists());
  }
}
