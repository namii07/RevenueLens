package com.example.revenuelens.repository;

import com.example.revenuelens.entity.CopilotMessage;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CopilotMessageRepository extends JpaRepository<CopilotMessage, Long> {

    List<CopilotMessage> findByConversationIdOrderByCreatedAtAscIdAsc(Long conversationId);

    long countByConversationId(Long conversationId);

    OptionalMessageHolder findTopByConversationIdOrderByCreatedAtDescIdDesc(Long conversationId);

    interface OptionalMessageHolder {
        Long getId();
        String getRole();
        String getContent();
    }
}
