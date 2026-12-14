package com.designstudio.mapper;

import static org.assertj.core.api.Assertions.assertThat;

import com.designstudio.domain.Client;
import com.designstudio.domain.Designer;
import com.designstudio.dto.ReferenceDtos.ClientRequest;
import com.designstudio.dto.ReferenceDtos.DesignerRequest;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

class ReferenceMapperTest {
  private final ClientMapper clients = Mappers.getMapper(ClientMapper.class);
  private final DesignerMapper designers = Mappers.getMapper(DesignerMapper.class);

  @Test
  void clientMapperNormalizesFieldsWithoutChangingDefaultActiveFlag() {
    Client client = new Client(UUID.randomUUID());
    clients.updateFromRequest(
        new ClientRequest("  Тестовый клиент  ", "  CLIENT@EXAMPLE.ORG  ", " +79998887766 ", null, null),
        client);

    assertThat(client.getFullName()).isEqualTo("Тестовый клиент");
    assertThat(client.getEmail()).isEqualTo("client@example.org");
    assertThat(client.isActive()).isTrue();
    assertThat(clients.toResponse(client).id()).isEqualTo(client.getId());
  }

  @Test
  void designerMapperUpdatesSpecializationAndActivity() {
    Designer designer = new Designer(UUID.randomUUID());
    designers.updateFromRequest(
        new DesignerRequest("  Иван  ", "  Веб-дизайн  ", "  IVAN@EXAMPLE.ORG  ", false, null),
        designer);

    assertThat(designer.getSpecialization()).isEqualTo("Веб-дизайн");
    assertThat(designer.getEmail()).isEqualTo("ivan@example.org");
    assertThat(designer.isActive()).isFalse();
    assertThat(designers.toResponse(designer).fullName()).isEqualTo("Иван");
  }
}
