package com.example.revenuelens.controller;

import com.example.revenuelens.entity.Business;
import com.example.revenuelens.entity.User;
import com.example.revenuelens.exception.ResourceNotFoundException;
import com.example.revenuelens.repository.BusinessRepository;
import com.example.revenuelens.repository.UserRepository;
import com.example.revenuelens.service.AiAnalystService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.springframework.http.HttpStatus.BAD_GATEWAY;

@RestController
@RequestMapping("/api/ai")
public class AiProxyController {

    private final RestTemplate restTemplate;
    private final BusinessRepository businessRepository;
    private final UserRepository userRepository;
    private final AiAnalystService aiAnalystService;

    @Value("${rag.service.url:http://localhost:8001}")
    private String ragServiceUrl;

    @Value("${rag.service.token:}")
    private String ragServiceToken;

    public AiProxyController(
            RestTemplate restTemplate,
            BusinessRepository businessRepository,
            UserRepository userRepository,
            AiAnalystService aiAnalystService) {
        this.restTemplate = restTemplate;
        this.businessRepository = businessRepository;
        this.userRepository = userRepository;
        this.aiAnalystService = aiAnalystService;
    }

    private Scope resolveScope(Long businessId, Authentication authentication) {
        String email = authentication.getName();
        Business business = businessRepository.findByIdAndOwnerEmail(businessId, email)
                .orElseThrow(() -> new ResourceNotFoundException("Business not found"));
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        return new Scope(String.valueOf(user.getId()), String.valueOf(business.getId()), business.getId(), business.getName(), email);
    }

    private HttpHeaders ragHeaders(Scope scope) {
        HttpHeaders headers = new HttpHeaders();
        headers.set("X-Revenuelens-Service-Token", ragServiceToken);
        headers.set("X-Revenuelens-User-Id", scope.userId);
        headers.set("X-Revenuelens-Business-Id", scope.businessId);
        return headers;
    }

    private void requireServiceToken() {
        if (ragServiceToken == null || ragServiceToken.isBlank()) {
            throw new ResponseStatusException(BAD_GATEWAY, "RAG service token is not configured");
        }
    }

    private ResponseEntity<String> forwardError(HttpStatusCodeException exception) {
        MediaType contentType = exception.getResponseHeaders() != null && exception.getResponseHeaders().getContentType() != null
                ? exception.getResponseHeaders().getContentType()
                : MediaType.APPLICATION_JSON;
        return ResponseEntity.status(exception.getStatusCode())
                .contentType(contentType)
                .body(exception.getResponseBodyAsString());
    }

    @GetMapping("/documents")
    public ResponseEntity<?> listDocuments(
            @RequestParam Long businessId,
            Authentication authentication) {
        requireServiceToken();
        Scope scope = resolveScope(businessId, authentication);
        HttpHeaders headers = ragHeaders(scope);
        String url = ragServiceUrl + "/documents?user_id=" + scope.userId + "&business_id=" + scope.businessId;
        try {
            Object body = restTemplate.exchange(url, org.springframework.http.HttpMethod.GET,
                    new HttpEntity<>(headers), Object.class).getBody();
            return ResponseEntity.ok(body);
        } catch (HttpStatusCodeException exception) {
            return forwardError(exception);
        } catch (RestClientException exception) {
            throw new ResponseStatusException(BAD_GATEWAY, "RAG service is unavailable", exception);
        }
    }

    @PostMapping(value = "/documents", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<?> uploadDocument(
            @RequestParam("file") MultipartFile file,
            @RequestParam Long businessId,
            Authentication authentication) {
        requireServiceToken();
        Scope scope = resolveScope(businessId, authentication);

        if (file == null || file.isEmpty()) {
            throw new ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST,
                    "Uploaded file is empty");
        }
        if (file.getSize() > 10 * 1024 * 1024) {
            throw new ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST,
                    "File exceeds the 10 MB limit");
        }
        String fileName = file.getOriginalFilename();
        String extension = fileName == null || !fileName.contains(".")
                ? "" : fileName.substring(fileName.lastIndexOf('.') + 1).toLowerCase();
        if (!List.of("pdf", "docx", "txt").contains(extension)) {
            throw new ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST,
                    "Only PDF, DOCX and TXT files are supported");
        }

        HttpHeaders headers = ragHeaders(scope);
        headers.setContentType(MediaType.MULTIPART_FORM_DATA);

        ByteArrayResource fileResource;
        try {
            fileResource = new ByteArrayResource(file.getBytes()) {
                @Override
                public String getFilename() {
                    return file.getOriginalFilename();
                }
            };
        } catch (Exception exception) {
            throw new ResponseStatusException(BAD_GATEWAY, "Unable to read uploaded file", exception);
        }

        MultiValueMap<String, Object> parts = new LinkedMultiValueMap<>();
        parts.add("file", fileResource);
        parts.add("user_id", scope.userId);
        parts.add("business_id", scope.businessId);

        try {
            ResponseEntity<Object> response = restTemplate.postForEntity(
                    ragServiceUrl + "/documents/upload",
                    new HttpEntity<>(parts, headers),
                    Object.class);
            return ResponseEntity.status(response.getStatusCode()).body(response.getBody());
        } catch (HttpStatusCodeException exception) {
            return forwardError(exception);
        } catch (RestClientException exception) {
            throw new ResponseStatusException(BAD_GATEWAY, "RAG service is unavailable", exception);
        }
    }

    @DeleteMapping("/documents/{documentId}")
    public ResponseEntity<?> deleteDocument(
            @PathVariable String documentId,
            @RequestParam Long businessId,
            Authentication authentication) {
        requireServiceToken();
        Scope scope = resolveScope(businessId, authentication);
        HttpHeaders headers = ragHeaders(scope);
        String url = ragServiceUrl + "/documents/" + documentId
                + "?user_id=" + scope.userId + "&business_id=" + scope.businessId;
        try {
            restTemplate.exchange(url, org.springframework.http.HttpMethod.DELETE,
                    new HttpEntity<>(headers), Object.class);
            return ResponseEntity.ok(Map.of("deleted", true, "id", documentId));
        } catch (HttpStatusCodeException exception) {
            return forwardError(exception);
        } catch (RestClientException exception) {
            throw new ResponseStatusException(BAD_GATEWAY, "RAG service is unavailable", exception);
        }
    }

    @PostMapping("/chat")
    public ResponseEntity<?> chat(
            @RequestBody Map<String, Object> request,
            Authentication authentication) {

        Object businessIdValue = request.get("businessId");
        if (businessIdValue == null) {
            throw new ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST, "businessId is required");
        }

        Long businessId;
        try {
            businessId = Long.valueOf(String.valueOf(businessIdValue));
        } catch (NumberFormatException exception) {
            throw new ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST, "Invalid businessId");
        }

        Object questionValue = request.get("question");
        if (questionValue == null || String.valueOf(questionValue).trim().length() < 2) {
            throw new ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST, "Question is required");
        }

        String question = String.valueOf(questionValue).trim();
        String conversationId = request.get("conversationId") != null ? String.valueOf(request.get("conversationId")) : null;

        // Always resolve active business and user from trusted Spring Security context
        Scope scope = resolveScope(businessId, authentication);

        // Route database-driven analytics questions directly to Spring Boot / MySQL analytics
        if (aiAnalystService.isDatabaseQuestion(question)) {
            return ResponseEntity.ok(aiAnalystService.answerDatabaseQuestion(
                    scope.businessIdLong,
                    scope.businessName,
                    scope.userEmail,
                    question,
                    conversationId
            ));
        }

        // Route document-based questions to the Python FastAPI RAG pipeline
        requireServiceToken();
        Map<String, Object> payload = new HashMap<>();
        payload.put("user_id", scope.userId);
        payload.put("business_id", scope.businessId);
        payload.put("question", question);
        payload.put("conversation_id", conversationId);
        payload.put("history", request.getOrDefault("history", java.util.Collections.emptyList()));

        HttpHeaders headers = ragHeaders(scope);
        headers.setContentType(MediaType.APPLICATION_JSON);

        try {
            Object body = restTemplate.postForEntity(
                    ragServiceUrl + "/chat",
                    new HttpEntity<>(payload, headers),
                    Object.class).getBody();
            return ResponseEntity.ok(body);
        } catch (HttpStatusCodeException exception) {
            return forwardError(exception);
        } catch (RestClientException exception) {
            throw new ResponseStatusException(BAD_GATEWAY, "RAG service is unavailable", exception);
        }
    }

    private record Scope(String userId, String businessId, Long businessIdLong, String businessName, String userEmail) {}
}
