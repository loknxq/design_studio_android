package com.designstudio.mobile.ui;

import static com.designstudio.mobile.net.StudioClient.execute;

import android.widget.*;
import com.designstudio.mobile.util.StudioRules;
import com.google.gson.*;
import java.util.*;

class Directory extends Screen {
  Directory(StudioActivity a) {
    super(a);
  }

  void references(String path) {
    boolean clients = path.equals("clients");
    LinearLayout box = page(clients ? "Клиенты" : "Дизайнеры", a::menu);
    if (admin()) button(box, "Добавить", () -> referenceForm(path, null));
    run(
        () -> execute(api.collection(path)),
        rows -> {
          for (var item : rows) {
            var ref = item.getAsJsonObject();
            label(
                box,
                s(ref, "fullName")
                    + " · "
                    + (yes(ref, "active") ? "Активен" : "Отключён")
                    + "\n"
                    + s(ref, "email")
                    + "\n"
                    + s(ref, clients ? "phone" : "specialization"));
            if (admin())
              button(box, "Изменить " + s(ref, "fullName"), () -> referenceForm(path, ref));
          }
        });
  }

  void referenceForm(String path, JsonObject ref) {
    boolean clients = path.equals("clients");
    LinearLayout box =
        page(clients ? "Карточка клиента" : "Карточка дизайнера", () -> references(path));
    EditText name = field(box, "Имя", s(ref, "fullName")),
        email = field(box, "Электронная почта", s(ref, "email"));
    String key = clients ? "phone" : "specialization";
    EditText extra = field(box, clients ? "Телефон" : "Специализация", s(ref, key));
    CheckBox active = check(box, "Активен", ref == null || yes(ref, "active"));
    button(
        box,
        "Сохранить",
        () ->
            save(
                path,
                ref,
                obj(
                    "fullName",
                    required(name),
                    "email",
                    required(email),
                    key,
                    required(extra),
                    "active",
                    active.isChecked()),
                () -> references(path)));
  }

  void users(int page) {
    LinearLayout box = page("Пользователи", a::menu);
    button(box, "Создать пользователя", () -> userForm(null, page));
    run(
        () -> execute(api.users(page)),
        result -> {
          pager(box, result, this::users);
          for (var item : result.getAsJsonArray("content")) {
            var user = item.getAsJsonObject();
            label(
                box,
                s(user, "displayName")
                    + " · "
                    + s(user, "email")
                    + "\n"
                    + String.join(", ", Orders.strings(user.getAsJsonArray("roles")))
                    + " · "
                    + (yes(user, "enabled") ? "Включён" : "Отключён"));
            button(box, "Изменить", () -> userForm(user, page));
            button(box, "Сбросить временный пароль", () -> resetPassword(user, page));
          }
        });
  }

  void resetPassword(JsonObject user, int page) {
    LinearLayout box = page("Сброс пароля", () -> users(page));
    label(box, s(user, "email"));
    EditText pass = password(box, "Новый временный пароль");
    button(
        box,
        "Сбросить",
        () -> {
          String value = validPassword(pass, s(user, "email"));
          confirm(
              "Сбросить пароль для " + s(user, "email") + "?",
              () ->
                  run(
                      () ->
                          execute(
                              api.create(
                                  "admin/users/" + id(user) + "/reset-password",
                                  obj("temporaryPassword", value))),
                      v -> users(page)));
        });
  }

  String validPassword(EditText pass, String email) {
    String value = pass.getText().toString();
    if (!StudioRules.password(value, email))
      throw new IllegalArgumentException(
          "Пароль: от 12 символов до 72 байт, два регистра, цифра и спецсимвол, без логина");
    return value;
  }

  void userForm(JsonObject user, int page) {
    LinearLayout box = page("Учётная запись", () -> users(page));
    EditText name = field(box, "Отображаемое имя", s(user, "displayName")),
        email = field(box, "Электронная почта", s(user, "email"));
    List<String> roles =
        user == null ? List.of("VIEWER") : Orders.strings(user.getAsJsonArray("roles"));
    Map<String, CheckBox> choices = new LinkedHashMap<>();
    for (String role : new String[] {"VIEWER", "MANAGER", "ADMIN"})
      choices.put(role, check(box, role, roles.contains(role)));
    CheckBox enabled =
        user == null ? null : check(box, "Учётная запись включена", yes(user, "enabled"));
    EditText pass = user == null ? password(box, "Временный пароль") : null;
    button(
        box,
        "Сохранить",
        () -> {
          List<String> chosen = new ArrayList<>();
          choices.forEach(
              (role, c) -> {
                if (c.isChecked()) chosen.add(role);
              });
          if (chosen.isEmpty()) throw new IllegalArgumentException("Выберите хотя бы одну роль");
          JsonObject body =
              obj("displayName", required(name), "email", required(email), "roles", chosen);
          if (user == null)
            body.addProperty("temporaryPassword", validPassword(pass, input(email)));
          else body.addProperty("enabled", enabled.isChecked());
          save("admin/users", user, body, () -> users(page));
        });
  }

  void audit(String query, int page) {
    LinearLayout box = page("Журнал аудита", a::menu);
    EditText search = field(box, "Поиск событий", query);
    button(box, "Найти", () -> audit(input(search), 0));
    run(
        () -> execute(api.audit(query, page)),
        result -> {
          pager(box, result, p -> audit(query, p));
          if (result.getAsJsonArray("content").size() == 0) label(box, "Событий нет");
          for (var item : result.getAsJsonArray("content")) {
            var event = item.getAsJsonObject();
            label(
                box,
                s(event, "occurredAt")
                    + " · "
                    + s(event, "actorEmail")
                    + "\n"
                    + s(event, "eventType")
                    + " · "
                    + s(event, "entityType")
                    + "\n"
                    + s(event, "summary"));
          }
        });
  }
}
