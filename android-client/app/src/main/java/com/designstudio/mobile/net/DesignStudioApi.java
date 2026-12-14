package com.designstudio.mobile.net;

import com.designstudio.mobile.model.SessionData;
import com.google.gson.*;
import okhttp3.MultipartBody;
import okhttp3.ResponseBody;
import retrofit2.Call;
import retrofit2.http.*;

public interface DesignStudioApi {
  @POST("auth/login")
  Call<SessionData> login(@Body JsonObject body);

  @POST("auth/refresh")
  Call<SessionData> refresh(@Body JsonObject body);

  @GET("orders")
  Call<JsonObject> orders(@Query("q") String query, @Query("page") int page);

  @GET("orders/{id}")
  Call<JsonObject> order(@Path("id") String id);

  @GET("analytics/summary")
  Call<com.designstudio.mobile.model.OrderAnalytics> analytics();

  @GET("admin/audit")
  Call<JsonObject> audit(@Query("q") String query, @Query("page") int page);

  @GET("admin/users")
  Call<JsonObject> users(@Query("page") int page);

  @GET
  Call<JsonArray> collection(@Url String path);

  @POST
  Call<JsonElement> create(@Url String path, @Body JsonObject body);

  @PUT
  Call<JsonElement> update(@Url String path, @Body JsonObject body);

  @DELETE
  Call<JsonElement> remove(@Url String path, @Query("version") Long version);

  @Headers("X-Confirm-Delete: PERMANENTLY_DELETE")
  @DELETE("orders/{id}/permanent")
  Call<Void> permanent(@Path("id") String id);

  @Multipart
  @POST("orders/import/{stage}")
  Call<JsonObject> upload(@Path("stage") String stage, @Part MultipartBody.Part file);

  @Streaming
  @GET("orders/export")
  Call<ResponseBody> export(@Query("q") String query);
}
