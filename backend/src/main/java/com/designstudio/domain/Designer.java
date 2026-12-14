package com.designstudio.domain;

import jakarta.persistence.*;
import java.util.UUID;

@Entity
@Table(name = "designers")
public class Designer extends AuditedVersionedEntity {
  @Id private UUID id;

  @Column(name = "full_name", nullable = false, length = 150)
  private String fullName;

  @Column(nullable = false, length = 100)
  private String specialization;

  @Column(nullable = false, unique = true, length = 150)
  private String email;

  @Column(nullable = false)
  private boolean active = true;

  protected Designer() {}

  public Designer(UUID id) {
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

  public String getSpecialization() {
    return specialization;
  }

  public void setSpecialization(String value) {
    specialization = value;
  }

  public String getEmail() {
    return email;
  }

  public void setEmail(String value) {
    email = value;
  }

  public boolean isActive() {
    return active;
  }

  public void setActive(boolean value) {
    active = value;
  }
}
