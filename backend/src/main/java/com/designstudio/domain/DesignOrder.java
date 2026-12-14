package com.designstudio.domain;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

@Entity
@Table(name = "design_orders")
public class DesignOrder extends AuditedVersionedEntity {
  @Id private UUID id;

  @Column(name = "external_id", nullable = false, unique = true, length = 100)
  private String externalId;

  @Column(nullable = false, length = 200)
  private String title;

  @Column(nullable = false, columnDefinition = "text")
  private String description;

  @Column(nullable = false, precision = 12, scale = 2)
  private BigDecimal price;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 30)
  private OrderStatus status = OrderStatus.NEW;

  @Column(name = "created_date", nullable = false)
  private LocalDate createdDate;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "client_id", nullable = false)
  private Client client;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "designer_id", nullable = false)
  private Designer designer;

  @Column(nullable = false)
  private boolean urgent;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 16)
  private OrderPriority priority = OrderPriority.LOW;

  @Column(nullable = false)
  private boolean archived;

  @Column(name = "archived_at")
  private Instant archivedAt;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "archived_by")
  private UserAccount archivedBy;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "created_by")
  private UserAccount createdBy;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "updated_by")
  private UserAccount updatedBy;

  @ElementCollection
  @CollectionTable(name = "order_tag", joinColumns = @JoinColumn(name = "order_id"))
  @Column(name = "tag", nullable = false, length = 50)
  private Set<String> tags = new LinkedHashSet<>();

  protected DesignOrder() {}

  public DesignOrder(UUID id, UserAccount creator) {
    this.id = id;
    this.createdBy = creator;
    this.updatedBy = creator;
  }

  public UUID getId() {
    return id;
  }

  public String getExternalId() {
    return externalId;
  }

  public void setExternalId(String value) {
    externalId = value;
  }

  public String getTitle() {
    return title;
  }

  public void setTitle(String value) {
    title = value;
  }

  public String getDescription() {
    return description;
  }

  public void setDescription(String value) {
    description = value;
  }

  public BigDecimal getPrice() {
    return price;
  }

  public void setPrice(BigDecimal value) {
    price = value;
  }

  public OrderStatus getStatus() {
    return status;
  }

  public void setStatus(OrderStatus value) {
    status = value;
  }

  public LocalDate getCreatedDate() {
    return createdDate;
  }

  public void setCreatedDate(LocalDate value) {
    createdDate = value;
  }

  public Client getClient() {
    return client;
  }

  public void setClient(Client value) {
    client = value;
  }

  public Designer getDesigner() {
    return designer;
  }

  public void setDesigner(Designer value) {
    designer = value;
  }

  public boolean isUrgent() {
    return urgent;
  }

  public void setUrgent(boolean value) {
    urgent = value;
  }

  public OrderPriority getPriority() {
    return priority;
  }

  public void setPriority(OrderPriority value) {
    priority = value;
  }

  public boolean isArchived() {
    return archived;
  }

  public void setArchived(boolean value) {
    archived = value;
  }

  public Instant getArchivedAt() {
    return archivedAt;
  }

  public void setArchivedAt(Instant value) {
    archivedAt = value;
  }

  public UserAccount getArchivedBy() {
    return archivedBy;
  }

  public void setArchivedBy(UserAccount value) {
    archivedBy = value;
  }

  public UserAccount getCreatedBy() {
    return createdBy;
  }

  public UserAccount getUpdatedBy() {
    return updatedBy;
  }

  public void setUpdatedBy(UserAccount value) {
    updatedBy = value;
  }

  public Set<String> getTags() {
    return tags;
  }

  public void setTags(Set<String> value) {
    tags = new LinkedHashSet<>(value);
  }
}
