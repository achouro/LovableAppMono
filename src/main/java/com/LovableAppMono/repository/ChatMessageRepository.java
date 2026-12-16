package com.LovableAppMono.repository;

import com.LovableAppMono.entity.ChatMessage;
import com.LovableAppMono.entity.ChatSession;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface ChatMessageRepository extends JpaRepository<ChatMessage, Long> {

    @Query("""
            SELECT DISTINCT message FROM ChatMessage message
            LEFT JOIN FETCH message.events event
            WHERE message.chatSession= :chatSession
            ORDER BY message.createdAt ASC, event.sequenceOrder ASC
            """)
    List<ChatMessage> findByChatSession(ChatSession chatSession);
}
