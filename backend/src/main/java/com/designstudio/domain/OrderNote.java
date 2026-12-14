package com.designstudio.domain;

import jakarta.persistence.*;
import java.util.UUID;

@Entity
@Table(name = "order_note")
public class OrderNote extends AuditedVersionedEntity {
  @Id private UUID id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "order_id", nullable = false)
  private DesignOrder order;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "author_id", nullable = false)
  private UserAccount author;

  @Column(nullable = false, length = 4000)
  private String body;

  @Column(nullable = false)
  private boolean pinned;

  protected OrderNote() {}

  public OrderNote(UUID id, DesignOrder order, UserAccount author, String body, boolean pinned) {
    this.id = id;
    this.order = order;
    this.author = author;
    this.body = body;
    this.pinned = pinned;
  }

  public UUID getId() {
    return id;
  }

  public DesignOrder getOrder() {
    return order;
  }

  public UserAccount getAuthor() {
    return author;
  }

  public String getBody() {
    return body;
  }

  public void setBody(String value) {
    body = value;
  }

  public boolean isPinned() {
    return pinned;
  }

  public void setPinned(boolean value) {
    pinned = value;
  }
}
