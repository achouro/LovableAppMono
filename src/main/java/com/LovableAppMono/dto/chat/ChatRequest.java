package com.LovableAppMono.dto.chat;

public record ChatRequest(
        String message,
        Long projectId) {
}
