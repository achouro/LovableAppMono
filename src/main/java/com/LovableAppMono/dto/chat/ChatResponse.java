package com.LovableAppMono.dto.chat;

import com.LovableAppMono.entity.ChatEvent;
import com.LovableAppMono.entity.ChatSession;
import com.LovableAppMono.enums.MessageRole;

import java.time.Instant;
import java.util.List;

public record ChatResponse(
        Long id,
        ChatSession chatSession,
        MessageRole role,
        List<ChatEventResponse> events,
        String content,
        Integer tokensUsed,
        Instant createdAt

) {
}
