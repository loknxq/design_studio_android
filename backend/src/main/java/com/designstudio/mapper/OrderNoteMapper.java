package com.designstudio.mapper;

import com.designstudio.domain.OrderNote;
import com.designstudio.dto.NoteDtos.NoteRequest;
import com.designstudio.dto.NoteDtos.NoteResponse;
import org.mapstruct.AfterMapping;
import org.mapstruct.BeanMapping;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface OrderNoteMapper {
  @Mapping(target = "orderId", source = "order.id")
  @Mapping(target = "authorId", source = "author.id")
  @Mapping(target = "authorName", source = "author.displayName")
  NoteResponse toResponse(OrderNote note);

  @BeanMapping(ignoreByDefault = true)
  @Mapping(target = "body", source = "body")
  @Mapping(target = "pinned", source = "pinned")
  void updateFromRequest(NoteRequest request, @MappingTarget OrderNote note);

  @AfterMapping
  default void trimBody(@MappingTarget OrderNote note) {
    note.setBody(note.getBody().trim());
  }
}
