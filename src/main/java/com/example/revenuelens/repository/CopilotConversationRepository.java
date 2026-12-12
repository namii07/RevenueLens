package com.example.revenuelens.repository;

import com.example.revenuelens.entity.CopilotConversation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CopilotConversationRepository extends JpaRepository<CopilotConversation, Long> {

    List<CopilotConversation> findByUserIdOrderByUpdatedAtDescIdDesc(Long userId);

    List<CopilotConversation> findByUserIdAndTitleContainingIgnoreCaseOrderByUpdatedAtDescIdDesc(
            Long userId, String title);

    Optional<CopilotConversation> findByIdAndUserEmail(Long id, String email);
}
