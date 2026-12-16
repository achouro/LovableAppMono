package com.LovableAppMono.dto.chat;

import com.LovableAppMono.enums.ChatEventType;

public record ChatEventResponse(
        Long id,
        ChatEventType type,
        Integer sequenceOrder,
        String content,
        String filePath,
        String metadata

) {
}
