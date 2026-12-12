package com.example.revenuelens.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

public class CopilotDTOs {

    public record CopilotContextDTO(
            Long userId,
            String userEmail,
            Long businessId,
            String businessName,
            String currentPage
    ) {}

    public record CopilotCreateConversationRequest(
            @Size(max = 150, message = "Title cannot exceed 150 characters")
            String title,
            Long businessId,
            @Size(max = 120)
            String currentPage
    ) {}

    public record CopilotRenameRequest(
            @NotBlank(message = "Conversation title is required")
            @Size(max = 150, message = "Title cannot exceed 150 characters")
            String title
    ) {}

    public record CopilotChatRequest(
            Long conversationId,
            @NotBlank(message = "Message cannot be empty")
            @Size(max = 8000, message = "Message exceeds the 8000 character limit")
            String message,
            Long businessId,
            @Size(max = 120)
            String currentPage
    ) {}

    public record CopilotMessageDTO(
            Long id,
            String role,
            String content,
            String route,
            String pageContext,
            Long businessIdContext,
            LocalDateTime createdAt,
            List<Map<String, Object>> sources,
            List<Map<String, Object>> trace,
            Map<String, Object> visuals,
            List<String> dataBadges
    ) {
        public CopilotMessageDTO(
                Long id,
                String role,
                String content,
                String route,
                String pageContext,
                Long businessIdContext,
                LocalDateTime createdAt) {
            this(id, role, content, route, pageContext, businessIdContext, createdAt,
                    List.of(), List.of(), Map.of(), List.of());
        }
    }

    public record CopilotConversationSummaryDTO(
            Long id,
            String title,
            Long activeBusinessId,
            String currentPage,
            String lastRoute,
            long messageCount,
            String lastMessagePreview,
            LocalDateTime createdAt,
            LocalDateTime updatedAt
    ) {}

    public record CopilotConversationDetailDTO(
            Long id,
            String title,
            Long activeBusinessId,
            String currentPage,
            String lastRoute,
            LocalDateTime createdAt,
            LocalDateTime updatedAt,
            List<CopilotMessageDTO> messages
    ) {}

    public record CopilotChatResponseDTO(
            Long conversationId,
            String title,
            String route,
            CopilotMessageDTO userMessage,
            CopilotMessageDTO assistantMessage,
            List<Map<String, Object>> sources,
            List<Map<String, Object>> trace,
            Map<String, Object> visuals,
            List<String> dataBadges,
            String executionStatus
    ) {
        public CopilotChatResponseDTO(
                Long conversationId,
                String title,
                String route,
                CopilotMessageDTO userMessage,
                CopilotMessageDTO assistantMessage) {
            this(conversationId, title, route, userMessage, assistantMessage,
                    List.of(), List.of(), Map.of(), List.of(), "COMPLETED");
        }
    }

    public record BusinessPulseInsightDTO(
            String id,
            String category,
            String severity,
            String title,
            String summary,
            String comparisonPeriod,
            String derivation,
            String followUpPrompt
    ) {}

    public record BusinessPulseResponseDTO(
            Long businessId,
            String businessName,
            boolean sufficientData,
            String statusMessage,
            List<BusinessPulseInsightDTO> insights
    ) {}
}
