package com.designstudio.mobile.ui;

import static com.designstudio.mobile.net.StudioClient.execute;

import android.app.AlertDialog;
import android.text.InputType;
import android.widget.*;
import com.designstudio.mobile.net.*;
import com.google.gson.*;
import java.util.*;
import java.util.concurrent.Callable;
import java.util.function.Consumer;

class Screen {
  final StudioActivity a;
  final DesignStudioApi api;

  Screen(StudioActivity a) {
    this.a = a;
    api = a.client.api;
  }

  static JsonObject obj(Object... fields) {
    JsonObject o = new JsonObject();
    Gson gson = new Gson();
    for (int i = 0; i < fields.length; i += 2)
      o.add((String) fields[i], gson.toJsonTree(fields[i + 1]));
    return o;
  }

  static String s(JsonObject o, String key) {
    return o == null || !o.has(key) || o.get(key).isJsonNull() ? "" : o.get(key).getAsString();
  }

  static boolean yes(JsonObject o, String key) {
    return Boolean.parseBoolean(s(o, key));
  }

  static String id(JsonObject o) {
    return s(o, "id");
  }

  boolean admin() {
    return a.client.user().roles.contains("ADMIN");
  }

  boolean editor() {
    return admin() || a.client.user().roles.contains("MANAGER");
  }

  LinearLayout page(String title, Runnable back) {
    return a.page(title, back);
  }

  TextView label(LinearLayout box, String text) {
    TextView t = new TextView(a);
    t.setText(text);
    t.setTextSize(16);
    t.setPadding(0, 8, 0, 8);
    box.addView(t);
    return t;
  }

  Button button(LinearLayout box, String title, Runnable action) {
    Button b = new Button(a);
    b.setText(title);
    b.setAllCaps(false);
    box.addView(b);
    b.setOnClickListener(
        v -> {
          try {
            action.run();
          } catch (IllegalArgumentException ex) {
            a.message(ex.getMessage());
          }
        });
    return b;
  }

  EditText field(LinearLayout box, String title, String value) {
    label(box, title);
    EditText e = new EditText(a);
    e.setSingleLine(true);
    e.setText(value);
    box.addView(e);
    return e;
  }

  EditText password(LinearLayout box, String title) {
    EditText e = field(box, title, "");
    e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
    e.setSaveEnabled(false);
    return e;
  }

  static String input(EditText e) {
    return e.getText().toString().trim();
  }

  static String required(EditText e) {
    String value = input(e);
    if (value.isEmpty()) {
      e.requestFocus();
      e.setError("Обязательное поле");
      throw new IllegalArgumentException("Заполните обязательные поля");
    }
    return value;
  }

  Spinner spinner(LinearLayout box, String title, String[] names, int selected) {
    label(box, title);
    Spinner v = new Spinner(a);
    ArrayAdapter<String> adapter =
        new ArrayAdapter<>(a, android.R.layout.simple_spinner_item, names);
    adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
    v.setAdapter(adapter);
    v.setSelection(Math.max(0, selected));
    box.addView(v);
    return v;
  }

  CheckBox check(LinearLayout box, String title, boolean value) {
    CheckBox c = new CheckBox(a);
    c.setText(title);
    c.setChecked(value);
    box.addView(c);
    return c;
  }

  void confirm(String question, Runnable action) {
    new AlertDialog.Builder(a)
        .setMessage(question)
        .setNegativeButton("Отмена", null)
        .setPositiveButton("Подтвердить", (d, w) -> action.run())
        .show();
  }

  <T> void run(Callable<T> work, Consumer<T> done) {
    a.run(work, done);
  }

  void save(String path, JsonObject old, JsonObject body, Runnable done) {
    if (old != null) body.add("version", old.get("version"));
    run(
        () ->
            execute(old == null ? api.create(path, body) : api.update(path + "/" + id(old), body)),
        v -> done.run());
  }

  void pager(LinearLayout box, JsonObject result, java.util.function.IntConsumer load) {
    int index = result.get("page").getAsInt();
    int pages = result.get("totalPages").getAsInt();
    label(
        box,
        "Страница "
            + (index + 1)
            + " из "
            + Math.max(1, pages)
            + " · Всего "
            + s(result, "totalElements"));
    LinearLayout row = new LinearLayout(a);
    box.addView(row);
    if (index > 0) button(row, "Назад", () -> load.accept(index - 1));
    if (index + 1 < pages) button(row, "Далее", () -> load.accept(index + 1));
  }
}
