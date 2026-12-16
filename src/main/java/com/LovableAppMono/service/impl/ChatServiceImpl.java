package com.LovableAppMono.service.impl;

import com.LovableAppMono.dto.chat.ChatResponse;
import com.LovableAppMono.entity.ChatMessage;
import com.LovableAppMono.entity.ChatSession;
import com.LovableAppMono.entity.ChatSessionId;
import com.LovableAppMono.mapper.ChatMapper;
import com.LovableAppMono.repository.ChatMessageRepository;
import com.LovableAppMono.repository.ChatSessionRepository;
import com.LovableAppMono.security.AuthUtil;
import com.LovableAppMono.service.ChatService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class ChatServiceImpl implements ChatService {

    private final ChatMessageRepository chatMessageRepository;
    private final ChatSessionRepository chatSessionRepository;

    private final AuthUtil authUtil;
    private final ChatMapper chatMapper;

    @Override
    public List<ChatResponse> getProjectChatHistory(Long projectId) {

        Long userId= authUtil.getCurrentUserId();

        ChatSession chatSession= chatSessionRepository.getReferenceById( new ChatSessionId( projectId, userId));

        List<ChatMessage> chatMessageList=chatMessageRepository.findByChatSession(chatSession);

        return chatMapper.chatMessageListToChatResponseList(chatMessageList);
    }
}
