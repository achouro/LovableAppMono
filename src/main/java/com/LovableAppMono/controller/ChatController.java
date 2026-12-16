package com.LovableAppMono.controller;


import com.LovableAppMono.dto.chat.ChatRequest;
import com.LovableAppMono.dto.chat.ChatResponse;
import com.LovableAppMono.service.AiGenerationService;

import com.LovableAppMono.service.ChatService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Flux;


import java.util.List;
import java.util.Map;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/chat")
public class ChatController {

    public final AiGenerationService aiGenerationService;

    public final ChatService chatService;

    @PostMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ServerSentEvent<Map<String, String>>> streamChat(@RequestBody ChatRequest chatRequest) {
        return aiGenerationService.streamResponse(chatRequest.message(), chatRequest.projectId())
                .map(data -> ServerSentEvent.<Map<String, String>>builder()
                        .data(Map.of("content", data))
                        .build());
    }

    @GetMapping("/projects/{projectId}")
    public ResponseEntity<List<ChatResponse>> getChatHistory(@PathVariable Long projectId){

        return ResponseEntity.ok(chatService.getProjectChatHistory(projectId));
    }


}
