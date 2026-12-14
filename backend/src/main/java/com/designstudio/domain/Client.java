package com.designstudio.domain;

import jakarta.persistence.*;
import java.util.UUID;

@Entity
@Table(name = "clients")
public class Client extends AuditedVersionedEntity {
  @Id private UUID id;

  @Column(name = "full_name", nullable = false, length = 150)
  private String fullName;

  @Column(nullable = false, unique = true, length = 150)
  private String email;

  @Column(nullable = false, length = 30)
  private String phone;

  @Column(nullable = false)
  private boolean active = true;

  protected Client() {}

  public Client(UUID id) {
    this.id = id;
  }

  public UUID getId() {
    return id;
  }

  public String getFullName() {
    return fullName;
  }

  public void setFullName(String value) {
    fullName = value;
  }

  public String getEmail() {
    return email;
  }

  public void setEmail(String value) {
    email = value;
  }

  public String getPhone() {
    return phone;
  }

  public void setPhone(String value) {
    phone = value;
  }

  public boolean isActive() {
    return active;
  }

  public void setActive(boolean value) {
    active = value;
  }
}
