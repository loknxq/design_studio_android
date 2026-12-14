package com.designstudio.repository;

import com.designstudio.domain.Designer;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DesignerRepository extends JpaRepository<Designer, UUID> {
  List<Designer> findAllByOrderByFullNameAsc();

  Optional<Designer> findByEmailIgnoreCase(String email);
}
