package com.designstudio.mobile.model;

import java.util.Set;

public class SessionData {
  public String accessToken, refreshToken;
  public User user;

  public static class User {
    public String id, email, displayName;
    public Set<String> roles;
    public boolean passwordChangeRequired;
  }
}
