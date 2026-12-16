package com.LovableAppMono.mapper;

import com.LovableAppMono.dto.chat.ChatRequest;
import com.LovableAppMono.dto.chat.ChatResponse;
import com.LovableAppMono.entity.ChatMessage;
import org.mapstruct.Mapper;

import java.util.List;

@Mapper(componentModel = "spring")
public interface ChatMapper {

    List<ChatResponse> chatMessageListToChatResponseList(List<ChatMessage> chatMessageList);
}
