package com.designstudio.mobile.ui;

import static com.designstudio.mobile.net.StudioClient.execute;
import static com.designstudio.mobile.util.StudioRules.*;

import android.app.AlertDialog;
import android.widget.*;
import androidx.activity.result.*;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.recyclerview.widget.*;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;
import com.designstudio.mobile.ui.adapter.OrderAdapter;
import com.designstudio.mobile.util.StudioRules;
import com.google.gson.*;
import java.io.*;
import java.time.LocalDate;
import java.util.*;
import okhttp3.*;

class Orders extends Screen {
  String query = "";
  int index;
  final Set<String> selected = new LinkedHashSet<>();
  final ActivityResultLauncher<String[]> pick;
  final ActivityResultLauncher<String> destination;

  Orders(StudioActivity a) {
    super(a);
    pick =
        a.registerForActivityResult(
            new ActivityResultContracts.OpenDocument(),
            uri -> {
              if (uri != null) preview(uri);
            });
    destination =
        a.registerForActivityResult(
            new ActivityResultContracts.CreateDocument("text/csv"),
            uri -> {
              if (uri != null)
                run(
                    () -> {
                      try (ResponseBody csv = execute(api.export(query));
                          InputStream in = csv.byteStream();
                          OutputStream out = a.getContentResolver().openOutputStream(uri, "wt")) {
                        if (out == null) throw new IOException("Не удалось открыть файл");
                        copy(in, out, Long.MAX_VALUE);
                      }
                      return true;
                    },
                    v -> a.message("CSV сохранён"));
            });
  }

  void reset() {
    query = "";
    index = 0;
    selected.clear();
  }

  void list() {
    LinearLayout box = page("Заказы", a::menu);
    EditText search = field(box, "Поиск и фильтр", query);
    label(box, "Например: status:NEW urgent:true или archived:all");
    button(
        box,
        "Найти",
        () -> {
          query = input(search);
          index = 0;
          selected.clear();
          list();
        });
    Button actions = new Button(a);
    actions.setText("Действия");
    actions.setAllCaps(false);
    box.addView(actions);
    actions.setOnClickListener(
        v -> {
          PopupMenu menu = new PopupMenu(a, actions);
          menu.inflate(com.designstudio.mobile.R.menu.order_actions);
          menu.getMenu().setGroupVisible(com.designstudio.mobile.R.id.edit_actions, editor());
          menu.setOnMenuItemClickListener(
              item -> {
                int action = item.getItemId();
                if (action == com.designstudio.mobile.R.id.new_order) form(null);
                else if (action == com.designstudio.mobile.R.id.bulk_orders) bulk();
                else if (action == com.designstudio.mobile.R.id.import_orders)
                  pick.launch(
                      new String[] {"text/*", "application/csv", "application/octet-stream"});
                else destination.launch("design-orders.csv");
                return true;
              });
          menu.show();
        });
    run(
        () -> execute(api.orders(query, index)),
        result -> {
          pager(
              box,
              result,
              p -> {
                index = p;
                list();
              });
          JsonArray rows = result.getAsJsonArray("content");
          if (rows.size() == 0) label(box, "Заказов по этому запросу нет");
          SwipeRefreshLayout refresh = new SwipeRefreshLayout(a);
          RecyclerView rv = new RecyclerView(a);
          rv.setLayoutManager(new LinearLayoutManager(a));
          rv.setAdapter(new OrderAdapter(rows, editor() ? selected : null, this::detail));
          refresh.addView(rv);
          box.addView(
              refresh,
              new LinearLayout.LayoutParams(
                  -1, Math.max(240, a.getResources().getDisplayMetrics().heightPixels / 2)));
          refresh.setOnRefreshListener(this::list);
        });
  }

  void bulk() {
    if (selected.isEmpty()) {
      a.message("Отметьте заказы в списке");
      return;
    }
    LinearLayout box = page("Массовая операция", this::list);
    label(box, "Выбрано заказов: " + selected.size());
    Spinner action =
        spinner(
            box,
            "Действие",
            new String[] {
              "Архивировать", "Восстановить", "Изменить статус", "Добавить тег", "Удалить тег"
            },
            0);
    Spinner status = spinner(box, "Статус для изменения", STATUS_NAMES, 0);
    EditText tag = field(box, "Тег для добавления или удаления", "");
    button(
        box,
        "Применить",
        () -> {
          int i = action.getSelectedItemPosition();
          JsonObject body =
              obj(
                  "ids",
                  selected,
                  "action",
                  new String[] {"ARCHIVE", "RESTORE", "SET_STATUS", "ADD_TAG", "REMOVE_TAG"}[i]);
          if (i == 2) body.addProperty("status", STATUSES[status.getSelectedItemPosition()]);
          if (i >= 3) body.addProperty("tag", required(tag));
          confirm(
              "Применить операцию к выбранным заказам?",
              () ->
                  run(
                      () -> execute(api.create("orders/bulk", body)).getAsJsonObject(),
                      result -> {
                        selected.clear();
                        list();
                        new AlertDialog.Builder(a)
                            .setMessage(
                                "Успешно: "
                                    + s(result, "succeeded")
                                    + "\nОшибок: "
                                    + result.getAsJsonArray("failures").size())
                            .setPositiveButton("ОК", null)
                            .show();
                      }));
        });
  }

  void detail(String key) {
    LinearLayout box = page("Карточка заказа", this::list);
    run(
        () -> execute(api.order(key)),
        o -> {
          String[] fields = {
            "title",
            "externalId",
            "description",
            "createdDate",
            "clientName",
            "designerName",
            "price",
            "status",
            "priority"
          };
          String[] names = {
            "Название",
            "Код",
            "Описание",
            "Дата",
            "Клиент",
            "Дизайнер",
            "Стоимость, ₽",
            "Статус",
            "Приоритет"
          };
          for (int i = 0; i < fields.length; i++)
            label(box, names[i] + " — " + StudioRules.status(s(o, fields[i])));
          label(
              box,
              (yes(o, "urgent") ? "Срочный" : "Обычный")
                  + " · "
                  + (yes(o, "archived") ? "В архиве" : "Активный"));
          label(box, "Теги — " + String.join(", ", strings(o.getAsJsonArray("tags"))));
          boolean archived = yes(o, "archived");
          String path = "orders/" + key;
          if (editor()) {
            if (!archived) button(box, "Редактировать", () -> form(o));
            button(
                box,
                archived ? "Восстановить" : "Архивировать",
                () ->
                    confirm(
                        archived ? "Восстановить заказ?" : "Архивировать заказ?",
                        () ->
                            run(
                                () ->
                                    execute(
                                        archived
                                            ? api.create(path + "/restore", obj())
                                            : api.remove(path, null)),
                                v -> detail(key))));
            if (archived && admin())
              button(
                  box,
                  "Удалить навсегда",
                  () ->
                      confirm(
                          "Удалить заказ и его заметки навсегда?",
                          () ->
                              run(
                                  () -> execute(api.permanent(key)),
                                  v -> {
                                    selected.remove(key);
                                    list();
                                  })));
          }
          label(box, "Заметки");
          if (editor() && !archived) button(box, "Добавить заметку", () -> note(key, null));
          run(
              () -> execute(api.collection(path + "/notes")),
              notes -> {
                for (JsonElement item : notes) {
                  JsonObject n = item.getAsJsonObject();
                  label(
                      box,
                      (yes(n, "pinned") ? "★ " : "")
                          + s(n, "authorName")
                          + " · "
                          + s(n, "createdAt")
                          + "\n"
                          + s(n, "body"));
                  if (!archived
                      && editor()
                      && (admin() || a.client.user().id.equals(s(n, "authorId")))) {
                    button(box, "Изменить заметку", () -> note(key, n));
                    button(
                        box,
                        "Удалить заметку",
                        () ->
                            confirm(
                                "Удалить заметку?",
                                () ->
                                    run(
                                        () ->
                                            execute(
                                                api.remove(
                                                    path + "/notes/" + id(n),
                                                    n.get("version").getAsLong())),
                                        v -> detail(key))));
                  }
                }
              });
        });
  }

  void note(String key, JsonObject n) {
    LinearLayout box = page("Заметка", () -> detail(key));
    EditText text = field(box, "Текст", s(n, "body"));
    text.setSingleLine(false);
    CheckBox pin = check(box, "Закрепить", yes(n, "pinned"));
    button(
        box,
        "Сохранить",
        () ->
            save(
                "orders/" + key + "/notes",
                n,
                obj("body", required(text), "pinned", pin.isChecked()),
                () -> detail(key)));
  }

  static List<String> strings(JsonArray array) {
    List<String> values = new ArrayList<>();
    if (array != null) for (var v : array) values.add(v.getAsString());
    return values;
  }

  record Reference(Spinner view, List<String> ids) {
    String chosen() {
      return ids.get(view.getSelectedItemPosition());
    }
  }

  Reference reference(LinearLayout box, String title, JsonArray options, String current) {
    List<String> ids = new ArrayList<>(), names = new ArrayList<>();
    for (var item : options) {
      var o = item.getAsJsonObject();
      if (yes(o, "active") || id(o).equals(current)) {
        ids.add(id(o));
        names.add(s(o, "fullName"));
      }
    }
    return new Reference(
        spinner(box, title, names.toArray(new String[0]), ids.indexOf(current)), ids);
  }

  void form(JsonObject o) {
    Runnable back = o == null ? this::list : () -> detail(id(o));
    LinearLayout box = page(o == null ? "Новый заказ" : "Изменение заказа", back);
    run(
        () ->
            new JsonArray[] {
              execute(api.collection("clients")), execute(api.collection("designers"))
            },
        refs -> {
          EditText code = field(box, "Код заказа", s(o, "externalId")),
              title = field(box, "Название", s(o, "title")),
              desc = field(box, "Описание", s(o, "description"));
          desc.setSingleLine(false);
          EditText price = field(box, "Стоимость, ₽", s(o, "price")),
              date =
                  field(
                      box,
                      "Дата (ГГГГ-ММ-ДД)",
                      o == null ? LocalDate.now().toString() : s(o, "createdDate"));
          Reference customer = reference(box, "Клиент", refs[0], s(o, "clientId")),
              designer = reference(box, "Дизайнер", refs[1], s(o, "designerId"));
          Spinner status =
              spinner(box, "Статус", STATUS_NAMES, Arrays.asList(STATUSES).indexOf(s(o, "status")));
          CheckBox urgent = check(box, "Срочный", yes(o, "urgent"));
          EditText tags =
              field(
                  box,
                  "Теги через точку с запятой",
                  o == null ? "" : String.join("; ", strings(o.getAsJsonArray("tags"))));
          if (customer.ids.isEmpty() || designer.ids.isEmpty()) {
            label(
                box,
                "Для заказа нужны активный клиент и дизайнер. Администратор может добавить их в"
                    + " справочниках.");
            return;
          }
          button(
              box,
              "Сохранить",
              () -> {
                String external = required(code);
                if (!external.matches("[A-Za-z0-9][A-Za-z0-9._-]{0,99}"))
                  throw new IllegalArgumentException("Проверьте код заказа");
                String day = required(date);
                try {
                  LocalDate.parse(day);
                } catch (Exception e) {
                  throw new IllegalArgumentException("Проверьте дату");
                }
                Set<String> values = new LinkedHashSet<>();
                for (String t : input(tags).split(";"))
                  if (!t.trim().isEmpty()) values.add(t.trim());
                JsonObject body =
                    obj(
                        "externalId",
                        external,
                        "title",
                        required(title),
                        "description",
                        required(desc),
                        "price",
                        StudioRules.price(required(price)),
                        "createdDate",
                        day,
                        "clientId",
                        customer.chosen(),
                        "designerId",
                        designer.chosen(),
                        "status",
                        STATUSES[status.getSelectedItemPosition()],
                        "urgent",
                        urgent.isChecked(),
                        "tags",
                        values);
                save("orders", o, body, back);
              });
        });
  }

  static void copy(InputStream input, OutputStream output, long limit) throws IOException {
    byte[] buffer = new byte[16384];
    long total = 0;
    int n;
    while ((n = input.read(buffer)) != -1) {
      total += n;
      if (total > limit) throw new IOException("Файл слишком большой");
      output.write(buffer, 0, n);
    }
  }

  void preview(android.net.Uri uri) {
    run(
        () -> {
          try (InputStream input = a.getContentResolver().openInputStream(uri);
              ByteArrayOutputStream bytes = new ByteArrayOutputStream()) {
            if (input == null) throw new IOException("Файл недоступен");
            copy(input, bytes, 10 * 1024 * 1024);
            var file =
                MultipartBody.Part.createFormData(
                    "file",
                    "orders.csv",
                    RequestBody.create(MediaType.parse("text/csv"), bytes.toByteArray()));
            return new Preview(file, execute(api.upload("preview", file)));
          }
        },
        preview -> {
          JsonObject result = preview.report;
          int errors = result.get("invalidRows").getAsInt();
          StringBuilder text =
              new StringBuilder(
                  "Корректных строк: " + s(result, "validRows") + "\nОшибочных строк: " + errors);
          for (var issue : result.getAsJsonArray("issues")) {
            var o = issue.getAsJsonObject();
            text.append("\nСтрока ").append(s(o, "row")).append(" — ").append(s(o, "message"));
          }
          var dialog =
              new AlertDialog.Builder(a)
                  .setTitle("Проверка CSV")
                  .setMessage(text)
                  .setNegativeButton("Закрыть", null);
          if (errors == 0)
            dialog.setPositiveButton(
                "Импортировать",
                (d, i) ->
                    run(
                        () -> execute(api.upload("apply", preview.file)),
                        r -> {
                          list();
                          a.message(
                              "Создано: "
                                  + s(r, "created")
                                  + ", обновлено: "
                                  + s(r, "updated")
                                  + ", пропущено: "
                                  + s(r, "skipped"));
                        }));
          dialog.show();
        });
  }

  record Preview(MultipartBody.Part file, JsonObject report) {}
}
