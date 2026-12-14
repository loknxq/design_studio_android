package com.designstudio.repository;

import com.designstudio.domain.Client;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ClientRepository extends JpaRepository<Client, UUID> {
  List<Client> findAllByOrderByFullNameAsc();

  Optional<Client> findByEmailIgnoreCase(String email);
}
