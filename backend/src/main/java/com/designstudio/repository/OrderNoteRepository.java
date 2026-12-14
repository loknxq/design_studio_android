package com.designstudio.repository;

import com.designstudio.domain.OrderNote;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrderNoteRepository extends JpaRepository<OrderNote, UUID> {
  List<OrderNote> findByOrderIdOrderByPinnedDescCreatedAtDesc(UUID orderId);

  void deleteByOrderId(UUID orderId);
}
