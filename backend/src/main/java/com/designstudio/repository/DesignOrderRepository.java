package com.designstudio.repository;

import com.designstudio.domain.DesignOrder;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

public interface DesignOrderRepository
    extends JpaRepository<DesignOrder, UUID>, JpaSpecificationExecutor<DesignOrder> {
  Optional<DesignOrder> findByExternalIdIgnoreCase(String externalId);

  boolean existsByExternalIdIgnoreCase(String externalId);

  long countByArchived(boolean archived);

  long countByUrgentTrueAndArchivedFalse();

  @Query("select sum(o.price) from DesignOrder o where o.archived=false")
  BigDecimal sumActivePrice();

  @Query(
      "select o.client.id,o.client.fullName,count(o) from DesignOrder o where o.archived=false"
          + " group by o.client.id,o.client.fullName")
  List<Object[]> countByClient();

  @Query(
      "select o.designer.id,o.designer.fullName,count(o) from DesignOrder o where o.archived=false"
          + " group by o.designer.id,o.designer.fullName")
  List<Object[]> countByDesigner();

  @Query("select o.status,count(o) from DesignOrder o where o.archived=false group by o.status")
  List<Object[]> countByStatus();

  @Query("select o.priority,count(o) from DesignOrder o where o.archived=false group by o.priority")
  List<Object[]> countByPriority();
}
