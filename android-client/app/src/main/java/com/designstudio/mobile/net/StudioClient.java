package com.designstudio.mobile.net;

import android.content.Context;
import com.designstudio.mobile.BuildConfig;
import com.designstudio.mobile.model.SessionData;
import com.designstudio.mobile.security.TokenVault;
import com.google.gson.*;
import java.io.IOException;
import java.util.UUID;
import okhttp3.*;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

public final class StudioClient {
  private static StudioClient instance;

  public static synchronized StudioClient get(Context context) {
    if (instance == null) instance = new StudioClient(context.getApplicationContext());
    return instance;
  }

  public final DesignStudioApi api;
  private final DesignStudioApi auth;
  private final TokenVault vault;
  private volatile SessionData session;

  public SessionData.User user() {
    return session == null ? null : session.user;
  }

  private StudioClient(Context context) {
    vault = new TokenVault(context);
    OkHttpClient base =
        new OkHttpClient.Builder()
            .addInterceptor(
                chain ->
                    chain.proceed(
                        chain
                            .request()
                            .newBuilder()
                            .header("X-Correlation-ID", UUID.randomUUID().toString())
                            .build()))
            .build();
    Retrofit.Builder retrofit =
        new Retrofit.Builder()
            .baseUrl(BuildConfig.API_BASE_URL)
            .addConverterFactory(GsonConverterFactory.create());
    auth = retrofit.client(base).build().create(DesignStudioApi.class);
    OkHttpClient client =
        base.newBuilder()
            .addInterceptor(
                chain -> {
                  SessionData current = session;
                  return chain.proceed(
                      current == null
                          ? chain.request()
                          : chain
                              .request()
                              .newBuilder()
                              .header("Authorization", "Bearer " + current.accessToken)
                              .build());
                })
            .authenticator(
                (route, response) -> {
                  synchronized (this) {
                    if (session == null || response.priorResponse() != null) return null;
                    if (("Bearer " + session.accessToken)
                        .equals(response.request().header("Authorization"))) {
                      if (!restore()) return null;
                    }
                    return response
                        .request()
                        .newBuilder()
                        .header("Authorization", "Bearer " + session.accessToken)
                        .build();
                  }
                })
            .build();
    api = retrofit.client(client).build().create(DesignStudioApi.class);
  }

  public static <T> T execute(retrofit2.Call<T> call) throws IOException {
    retrofit2.Response<T> response = call.execute();
    if (response.isSuccessful()) return response.body();
    String message =
        response.code() == 401
            ? "Неверные данные входа или истекла сессия"
            : "Ошибка HTTP " + response.code();
    try (ResponseBody error = response.errorBody()) {
      if (error != null) {
        JsonObject json = JsonParser.parseString(error.string()).getAsJsonObject();
        if (json.has("message")) message = json.get("message").getAsString();
        if (json.has("validationErrors") && json.get("validationErrors").isJsonObject())
          for (var entry : json.getAsJsonObject("validationErrors").entrySet())
            message += "\n" + entry.getKey() + " — " + entry.getValue().getAsString();
      }
    } catch (RuntimeException ignored) {
    }
    throw new IOException(message);
  }

  private void accept(SessionData data) throws Exception {
    vault.save(data.refreshToken);
    data.refreshToken = null;
    session = data;
  }

  public synchronized void login(JsonObject body) throws Exception {
    accept(execute(auth.login(body)));
  }

  public synchronized boolean restore() throws IOException {
    try {
      String token = vault.read();
      if (token == null) return false;
      JsonObject body = new JsonObject();
      body.addProperty("refreshToken", token);
      accept(execute(auth.refresh(body)));
      return true;
    } catch (Exception e) {
      clear();
      throw new IOException("Сессия истекла. Войдите снова.", e);
    }
  }

  public void logout() throws Exception {
    try {
      JsonObject body = new JsonObject();
      body.addProperty("refreshToken", vault.read());
      execute(api.create("auth/logout", body));
    } finally {
      clear();
    }
  }

  public synchronized void clear() {
    session = null;
    vault.clear();
  }
}
