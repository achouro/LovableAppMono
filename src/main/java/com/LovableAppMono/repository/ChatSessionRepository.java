package com.LovableAppMono.repository;

import com.LovableAppMono.entity.ChatSession;
import com.LovableAppMono.entity.ChatSessionId;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ChatSessionRepository extends JpaRepository<ChatSession, ChatSessionId> {
    boolean existsByUserIdAndProjectId(Long userId, Long projectId);
}
