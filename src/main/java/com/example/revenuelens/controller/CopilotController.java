package com.example.revenuelens.controller;

import com.example.revenuelens.dto.CopilotDTOs.*;
import com.example.revenuelens.service.BusinessPulseService;
import com.example.revenuelens.service.CopilotService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/copilot")
public class CopilotController {

    private final CopilotService copilotService;
    private final BusinessPulseService businessPulseService;

    public CopilotController(CopilotService copilotService, BusinessPulseService businessPulseService) {
        this.copilotService = copilotService;
        this.businessPulseService = businessPulseService;
    }

    @GetMapping("/conversations")
    public List<CopilotConversationSummaryDTO> listConversations(
            @RequestParam(required = false) String search,
            Authentication authentication) {
        return copilotService.listConversations(authentication.getName(), search);
    }

    @PostMapping("/conversations")
    public CopilotConversationSummaryDTO createConversation(
            @Valid @RequestBody(required = false) CopilotCreateConversationRequest request,
            Authentication authentication) {
        return copilotService.createConversation(request, authentication.getName());
    }

    @GetMapping("/conversations/{id}")
    public CopilotConversationDetailDTO getConversation(
            @PathVariable Long id,
            Authentication authentication) {
        return copilotService.getConversation(id, authentication.getName());
    }

    @PatchMapping("/conversations/{id}")
    public CopilotConversationSummaryDTO renameConversation(
            @PathVariable Long id,
            @Valid @RequestBody CopilotRenameRequest request,
            Authentication authentication) {
        return copilotService.renameConversation(id, request.title(), authentication.getName());
    }

    @DeleteMapping("/conversations/{id}")
    public ResponseEntity<Map<String, Object>> deleteConversation(
            @PathVariable Long id,
            Authentication authentication) {
        copilotService.deleteConversation(id, authentication.getName());
        return ResponseEntity.ok(Map.of("deleted", true, "id", id));
    }

    @PostMapping("/chat")
    public CopilotChatResponseDTO chat(
            @Valid @RequestBody CopilotChatRequest request,
            Authentication authentication) {
        return copilotService.sendMessage(request, authentication.getName());
    }

    @PostMapping("/conversations/{id}/regenerate")
    public CopilotChatResponseDTO regenerate(
            @PathVariable Long id,
            @RequestBody(required = false) Map<String, Object> body,
            Authentication authentication) {
        Long businessId = null;
        String currentPage = null;
        if (body != null) {
            Object rawBiz = body.get("businessId");
            if (rawBiz != null && !String.valueOf(rawBiz).isBlank()) {
                businessId = Long.valueOf(String.valueOf(rawBiz));
            }
            Object rawPage = body.get("currentPage");
            if (rawPage != null) {
                currentPage = String.valueOf(rawPage);
            }
        }
        return copilotService.regenerateLastResponse(id, businessId, currentPage, authentication.getName());
    }

    @GetMapping("/pulse")
    public BusinessPulseResponseDTO getBusinessPulse(
            @RequestParam(required = false) Long businessId,
            @RequestParam(required = false) String currentPage,
            Authentication authentication) {
        return businessPulseService.getPulse(businessId, currentPage, authentication.getName());
    }
}
