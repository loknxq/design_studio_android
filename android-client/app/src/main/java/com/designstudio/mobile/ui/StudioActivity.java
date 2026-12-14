package com.designstudio.mobile.ui;

import static com.designstudio.mobile.net.StudioClient.execute;
import static com.designstudio.mobile.ui.Screen.*;

import android.os.Bundle;
import android.view.*;
import android.widget.*;
import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.*;
import com.designstudio.mobile.R;
import com.designstudio.mobile.net.*;
import com.designstudio.mobile.util.StudioRules;
import com.google.gson.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

public class StudioActivity extends AppCompatActivity {
  StudioClient client;
  Screen ui;
  Orders orders;
  Directory directory;
  private Runnable back;
  private FrameLayout content;
  private final ExecutorService worker = Executors.newSingleThreadExecutor();
  private int screen;

  @Override
  public void onCreate(Bundle state) {
    super.onCreate(state);
    setContentView(R.layout.screen);
    content = findViewById(R.id.content);
    View root = findViewById(android.R.id.content);
    ViewCompat.setOnApplyWindowInsetsListener(
        root,
        (v, insets) -> {
          var bars =
              insets.getInsets(
                  WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.ime());
          v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
          return insets;
        });
    client = StudioClient.get(this);
    ui = new Screen(this);
    orders = new Orders(this);
    directory = new Directory(this);
    getOnBackPressedDispatcher()
        .addCallback(
            this,
            new OnBackPressedCallback(true) {
              @Override
              public void handleOnBackPressed() {
                if (back == null) finish();
                else back.run();
              }
            });
    if (client.user() != null) route();
    else {
      page("Восстановление сессии", null);
      run(
          client::restore,
          ok -> {
            if (ok) route();
            else login();
          });
    }
  }

  @Override
  protected void onDestroy() {
    worker.shutdown();
    super.onDestroy();
  }

  LinearLayout page(String title, Runnable parent) {
    screen++;
    back = parent;
    ((TextView) findViewById(R.id.heading)).setText(title);
    content.removeAllViews();
    ScrollView scroll = new ScrollView(this);
    content.addView(scroll);
    LinearLayout box = new LinearLayout(this);
    box.setOrientation(1);
    scroll.addView(box);
    return box;
  }

  void message(String text) {
    Toast.makeText(this, text, Toast.LENGTH_LONG).show();
  }

  <T> void run(Callable<T> work, Consumer<T> done) {
    int generation = screen;
    getWindow().addFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE);
    worker.submit(
        () -> {
          try {
            T result = work.call();
            runOnUiThread(
                () -> {
                  if (!isDestroyed()) {
                    getWindow().clearFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE);
                    if (generation == screen) done.accept(result);
                  }
                });
          } catch (Exception e) {
            runOnUiThread(
                () -> {
                  if (isDestroyed()) return;
                  getWindow().clearFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE);
                  if (client.user() == null) login();
                  message(e.getLocalizedMessage());
                });
          }
        });
  }

  private void login() {
    orders.reset();
    LinearLayout box = page("Вход в дизайн-студию", null);
    EditText email = ui.field(box, "Электронная почта", ""), pass = ui.password(box, "Пароль");
    ui.button(
        box,
        "Войти",
        () -> {
          JsonObject body =
              obj(
                  "email",
                  required(email),
                  "password",
                  pass.getText().toString(),
                  "clientType",
                  "NATIVE");
          run(
              () -> {
                client.login(body);
                return true;
              },
              v -> route());
        });
  }

  private void route() {
    if (client.user().passwordChangeRequired) changePassword(true);
    else menu();
  }

  void menu() {
    LinearLayout box = page("Дизайн-студия", null);
    ui.label(
        box,
        client.user().displayName
            + "\n"
            + client.user().email
            + "\n"
            + String.join(", ", client.user().roles));
    ui.button(box, "Аналитика", this::analytics);
    ui.button(box, "Заказы", orders::list);
    ui.button(box, "Клиенты", () -> directory.references("clients"));
    ui.button(box, "Дизайнеры", () -> directory.references("designers"));
    if (ui.admin()) {
      ui.button(box, "Пользователи", () -> directory.users(0));
      ui.button(box, "Журнал аудита", () -> directory.audit("", 0));
    }
    ui.button(box, "Сменить пароль", () -> changePassword(false));
    ui.button(box, "Выйти", this::logout);
  }

  void logout() {
    run(
        () -> {
          client.logout();
          return true;
        },
        v -> login());
  }

  void changePassword(boolean initial) {
    LinearLayout box =
        page(initial ? "Замена временного пароля" : "Смена пароля", initial ? null : this::menu);
    EditText old = initial ? null : ui.password(box, "Текущий пароль"),
        next = ui.password(box, "Новый пароль");
    ui.label(
        box, "От 12 символов, до 72 байт. Нужны заглавная и строчная буквы, цифра и спецсимвол.");
    ui.button(
        box,
        "Сохранить",
        () -> {
          String value = next.getText().toString();
          if (!StudioRules.password(value, client.user().email))
            throw new IllegalArgumentException("Проверьте сложность пароля и отсутствие логина");
          JsonObject data = obj("newPassword", value);
          if (old != null) data.addProperty("currentPassword", old.getText().toString());
          run(
              () -> {
                execute(
                    client.api.create(
                        initial ? "auth/change-initial-password" : "auth/change-password", data));
                client.clear();
                return true;
              },
              v -> {
                login();
                message("Пароль изменён. Войдите с новым паролем.");
              });
        });
    if (initial) ui.button(box, "Выйти", this::logout);
  }

  void analytics() {
    LinearLayout box = page("Аналитика заказов", this::menu);
    run(
        () -> execute(client.api.analytics()),
        data -> {
          ui.label(box, "Всего заказов — " + data.total);
          ui.label(box, "Активные — " + data.active);
          ui.label(box, "Архивные — " + data.archived);
          ui.label(box, "Срочные — " + data.urgent);
          ui.label(
              box,
              "Средняя стоимость — "
                  + (data.averagePrice == null ? "—" : data.averagePrice + " ₽"));
          group(box, "По клиентам", data.byClient);
          group(box, "По дизайнерам", data.byDesigner);
          group(box, "По статусам", data.byStatus);
          group(box, "По приоритету", data.byPriority);
        });
  }

  private void group(LinearLayout box, String title, java.util.Map<String, Long> counts) {
    ui.label(box, title);
    counts.forEach((key, count) -> ui.label(box, "    " + StudioRules.status(key) + " — " + count));
  }
}
