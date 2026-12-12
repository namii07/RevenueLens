package com.example.revenuelens.service;

import com.example.revenuelens.copilot.CopilotRouteType;
import com.example.revenuelens.copilot.CopilotRouterService;
import com.example.revenuelens.dto.CopilotDTOs.*;
import com.example.revenuelens.entity.Business;
import com.example.revenuelens.entity.CopilotConversation;
import com.example.revenuelens.entity.CopilotMessage;
import com.example.revenuelens.entity.User;
import com.example.revenuelens.exception.InvalidRequestException;
import com.example.revenuelens.exception.ResourceNotFoundException;
import com.example.revenuelens.repository.BusinessRepository;
import com.example.revenuelens.repository.CopilotConversationRepository;
import com.example.revenuelens.repository.CopilotMessageRepository;
import com.example.revenuelens.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.json.JsonParserFactory;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDateTime;
import java.util.*;

@Service
public class CopilotService {

    private static final Logger logger = LoggerFactory.getLogger(CopilotService.class);
    private static final int MAX_HISTORY_TURNS = 12;

    private final CopilotConversationRepository conversationRepository;
    private final CopilotMessageRepository messageRepository;
    private final UserRepository userRepository;
    private final BusinessRepository businessRepository;
    private final CopilotRouterService routerService;
    private final RestTemplate restTemplate;
    private final ObjectMapper jsonMapper = new ObjectMapper();

    @Value("${rag.service.url:http://localhost:8001}")
    private String ragServiceUrl;

    @Value("${rag.service.token:}")
    private String ragServiceToken;

    @Autowired
    public CopilotService(
            CopilotConversationRepository conversationRepository,
            CopilotMessageRepository messageRepository,
            UserRepository userRepository,
            BusinessRepository businessRepository,
            CopilotRouterService routerService,
            RestTemplate restTemplate) {
        this.conversationRepository = conversationRepository;
        this.messageRepository = messageRepository;
        this.userRepository = userRepository;
        this.businessRepository = businessRepository;
        this.routerService = routerService;
        this.restTemplate = restTemplate;
    }

    public CopilotService(
            CopilotConversationRepository conversationRepository,
            CopilotMessageRepository messageRepository,
            UserRepository userRepository,
            BusinessRepository businessRepository,
            CopilotRouterService routerService,
            RestTemplate restTemplate,
            String ragServiceUrl,
            String ragServiceToken) {
        this(conversationRepository, messageRepository, userRepository, businessRepository, routerService, restTemplate);
        this.ragServiceUrl = ragServiceUrl;
        this.ragServiceToken = ragServiceToken;
    }

    private User requireUser(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }

    private CopilotContextDTO buildVerifiedContext(User user, Long businessId, String currentPage) {
        String verifiedBusinessName = null;
        Long verifiedBusinessId = null;
        if (businessId != null) {
            Business biz = businessRepository.findByIdAndOwnerId(businessId, user.getId())
                    .orElseThrow(() -> new ResourceNotFoundException("Business not found or access denied"));
            verifiedBusinessId = biz.getId();
            verifiedBusinessName = biz.getName();
        }
        String page = currentPage != null ? currentPage.trim() : null;
        if (page != null && page.length() > 120) {
            page = page.substring(0, 120);
        }
        return new CopilotContextDTO(user.getId(), user.getEmail(), verifiedBusinessId, verifiedBusinessName, page);
    }

    private CopilotConversation requireOwnedConversation(Long id, String email) {
        return conversationRepository.findByIdAndUserEmail(id, email)
                .orElseThrow(() -> new ResourceNotFoundException("Conversation not found"));
    }

    public List<CopilotConversationSummaryDTO> listConversations(String email, String search) {
        User user = requireUser(email);
        List<CopilotConversation> items = (search != null && !search.isBlank())
                ? conversationRepository.findByUserIdAndTitleContainingIgnoreCaseOrderByUpdatedAtDescIdDesc(
                        user.getId(), search.trim())
                : conversationRepository.findByUserIdOrderByUpdatedAtDescIdDesc(user.getId());

        return items.stream().map(conv -> {
            long count = messageRepository.countByConversationId(conv.getId());
            var latest = messageRepository.findTopByConversationIdOrderByCreatedAtDescIdDesc(conv.getId());
            String preview = "";
            if (latest != null && latest.getContent() != null) {
                String clean = latest.getContent().replaceAll("\\s+", " ").trim();
                preview = clean.length() > 80 ? clean.substring(0, 80) + "..." : clean;
            }
            return new CopilotConversationSummaryDTO(
                    conv.getId(),
                    conv.getTitle(),
                    conv.getActiveBusinessId(),
                    conv.getCurrentPage(),
                    conv.getLastRoute(),
                    count,
                    preview,
                    conv.getCreatedAt(),
                    conv.getUpdatedAt()
            );
        }).toList();
    }

    @Transactional
    public CopilotConversationSummaryDTO createConversation(CopilotCreateConversationRequest request, String email) {
        User user = requireUser(email);
        CopilotContextDTO ctx = buildVerifiedContext(
                user,
                request != null ? request.businessId() : null,
                request != null ? request.currentPage() : null
        );

        String title = (request != null && request.title() != null && !request.title().isBlank())
                ? request.title().trim()
                : "New Conversation";

        LocalDateTime now = LocalDateTime.now();
        CopilotConversation conv = new CopilotConversation();
        conv.setTitle(title);
        conv.setUser(user);
        conv.setActiveBusinessId(ctx.businessId());
        conv.setCurrentPage(ctx.currentPage());
        conv.setLastRoute(CopilotRouteType.GENERAL_CHAT.name());
        conv.setCreatedAt(now);
        conv.setUpdatedAt(now);

        CopilotConversation saved = conversationRepository.save(conv);
        return new CopilotConversationSummaryDTO(
                saved.getId(),
                saved.getTitle(),
                saved.getActiveBusinessId(),
                saved.getCurrentPage(),
                saved.getLastRoute(),
                0L,
                "",
                saved.getCreatedAt(),
                saved.getUpdatedAt()
        );
    }

    @Transactional(readOnly = true)
    public CopilotConversationDetailDTO getConversation(Long id, String email) {
        CopilotConversation conv = requireOwnedConversation(id, email);
        List<CopilotMessageDTO> msgs = messageRepository
                .findByConversationIdOrderByCreatedAtAscIdAsc(conv.getId())
                .stream()
                .map(this::toMessageDTO)
                .toList();

        return new CopilotConversationDetailDTO(
                conv.getId(),
                conv.getTitle(),
                conv.getActiveBusinessId(),
                conv.getCurrentPage(),
                conv.getLastRoute(),
                conv.getCreatedAt(),
                conv.getUpdatedAt(),
                msgs
        );
    }

    @Transactional
    public CopilotConversationSummaryDTO renameConversation(Long id, String newTitle, String email) {
        if (newTitle == null || newTitle.isBlank()) {
            throw new InvalidRequestException("Conversation title is required");
        }
        String trimmed = newTitle.trim();
        if (trimmed.length() > 150) {
            throw new InvalidRequestException("Title cannot exceed 150 characters");
        }
        CopilotConversation conv = requireOwnedConversation(id, email);
        conv.setTitle(trimmed);
        conv.setUpdatedAt(LocalDateTime.now());
        CopilotConversation saved = conversationRepository.save(conv);
        long count = messageRepository.countByConversationId(saved.getId());
        return new CopilotConversationSummaryDTO(
                saved.getId(),
                saved.getTitle(),
                saved.getActiveBusinessId(),
                saved.getCurrentPage(),
                saved.getLastRoute(),
                count,
                "",
                saved.getCreatedAt(),
                saved.getUpdatedAt()
        );
    }

    @Transactional
    public void deleteConversation(Long id, String email) {
        CopilotConversation conv = requireOwnedConversation(id, email);
        conversationRepository.delete(conv);
    }

    public CopilotChatResponseDTO sendMessage(CopilotChatRequest request, String email) {
        if (request == null || request.message() == null || request.message().isBlank()) {
            throw new InvalidRequestException("Message cannot be empty");
        }
        String cleanPrompt = request.message().trim();
        if (cleanPrompt.length() > 8000) {
            throw new InvalidRequestException("Message exceeds the 8000 character limit");
        }

        User user = requireUser(email);
        CopilotConversation conv;
        Long resolvedBusinessId = request.businessId();

        if (request.conversationId() != null) {
            conv = requireOwnedConversation(request.conversationId(), email);
            if (conv.getActiveBusinessId() != null
                    && resolvedBusinessId != null
                    && !conv.getActiveBusinessId().equals(resolvedBusinessId)) {
                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "This conversation is scoped to another business workspace. Start a new chat to query the newly selected business."
                );
            }
            if (resolvedBusinessId == null && conv.getActiveBusinessId() != null) {
                resolvedBusinessId = conv.getActiveBusinessId();
            }
        } else {
            CopilotContextDTO initialCtx = buildVerifiedContext(user, resolvedBusinessId, request.currentPage());
            CopilotRouterService.CopilotRoutingDecision decision = routerService.route(cleanPrompt, initialCtx);

            LocalDateTime now = LocalDateTime.now();
            conv = new CopilotConversation();
            conv.setUser(user);
            conv.setTitle(deriveTitle(cleanPrompt));
            conv.setActiveBusinessId(initialCtx.businessId());
            conv.setCurrentPage(initialCtx.currentPage());
            conv.setLastRoute(decision.routeType().name());
            conv.setCreatedAt(now);
            conv.setUpdatedAt(now);
            conv = conversationRepository.save(conv);
        }

        CopilotContextDTO verifiedCtx = buildVerifiedContext(user, resolvedBusinessId, request.currentPage());
        CopilotRouterService.CopilotRoutingDecision decision = routerService.route(cleanPrompt, verifiedCtx);
        String routeHint = decision.routeType().name();

        List<CopilotMessage> priorMessages = messageRepository
                .findByConversationIdOrderByCreatedAtAscIdAsc(conv.getId());

        if ("New Conversation".equals(conv.getTitle()) && priorMessages.isEmpty()) {
            conv.setTitle(deriveTitle(cleanPrompt));
        }

        UpstreamCopilotReply upstream = invokeGeminiCopilot(
                cleanPrompt,
                priorMessages,
                routeHint,
                verifiedCtx,
                conv.getId()
        );

        String effectiveRoute = upstream.route() != null ? upstream.route() : routeHint;

        LocalDateTime now = LocalDateTime.now();
        CopilotMessage userMsg = new CopilotMessage();
        userMsg.setConversation(conv);
        userMsg.setRole("user");
        userMsg.setContent(cleanPrompt);
        userMsg.setIntentRoute(effectiveRoute);
        userMsg.setPageContext(verifiedCtx.currentPage());
        userMsg.setBusinessIdContext(verifiedCtx.businessId());
        userMsg.setCreatedAt(now);
        userMsg = messageRepository.save(userMsg);

        CopilotMessage assistantMsg = new CopilotMessage();
        assistantMsg.setConversation(conv);
        assistantMsg.setRole("assistant");
        assistantMsg.setContent(upstream.answer());
        assistantMsg.setIntentRoute(effectiveRoute);
        assistantMsg.setPageContext(verifiedCtx.currentPage());
        assistantMsg.setBusinessIdContext(verifiedCtx.businessId());
        assistantMsg.setSourcesJson(writeJsonQuietly(upstream.sources()));
        assistantMsg.setTraceJson(writeJsonQuietly(upstream.trace()));
        assistantMsg.setVisualsJson(writeJsonQuietly(upstream.visuals()));
        assistantMsg.setDataBadgesJson(writeJsonQuietly(upstream.dataBadges()));
        assistantMsg.setCreatedAt(LocalDateTime.now());
        assistantMsg = messageRepository.save(assistantMsg);

        conv.setLastRoute(effectiveRoute);
        if (conv.getActiveBusinessId() == null && verifiedCtx.businessId() != null) {
            conv.setActiveBusinessId(verifiedCtx.businessId());
        }
        if (verifiedCtx.currentPage() != null) {
            conv.setCurrentPage(verifiedCtx.currentPage());
        }
        conv.setUpdatedAt(LocalDateTime.now());
        conversationRepository.save(conv);

        return new CopilotChatResponseDTO(
                conv.getId(),
                conv.getTitle(),
                effectiveRoute,
                toMessageDTO(userMsg),
                toMessageDTO(assistantMsg),
                upstream.sources(),
                upstream.trace(),
                upstream.visuals(),
                upstream.dataBadges(),
                upstream.executionStatus()
        );
    }

    @Transactional
    public CopilotChatResponseDTO regenerateLastResponse(
            Long conversationId,
            Long businessId,
            String currentPage,
            String email) {
        User user = requireUser(email);
        CopilotConversation conv = requireOwnedConversation(conversationId, email);

        if (conv.getActiveBusinessId() != null
                && businessId != null
                && !conv.getActiveBusinessId().equals(businessId)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "This conversation belongs to another business workspace. Start a new chat for the active business."
            );
        }

        Long targetBizId = conv.getActiveBusinessId() != null ? conv.getActiveBusinessId() : businessId;
        CopilotContextDTO verifiedCtx = buildVerifiedContext(
                user,
                targetBizId,
                currentPage != null ? currentPage : conv.getCurrentPage()
        );

        List<CopilotMessage> allMessages = messageRepository
                .findByConversationIdOrderByCreatedAtAscIdAsc(conv.getId());
        if (allMessages.isEmpty()) {
            throw new InvalidRequestException("Cannot regenerate a response in an empty conversation");
        }

        int lastUserIdx = -1;
        for (int i = allMessages.size() - 1; i >= 0; i--) {
            if ("user".equalsIgnoreCase(allMessages.get(i).getRole())) {
                lastUserIdx = i;
                break;
            }
        }
        if (lastUserIdx == -1) {
            throw new InvalidRequestException("No user prompt found to regenerate from");
        }

        CopilotMessage targetUserMsg = allMessages.get(lastUserIdx);
        List<CopilotMessage> historyBeforeUser = allMessages.subList(0, lastUserIdx);
        CopilotRouterService.CopilotRoutingDecision decision = routerService.route(
                targetUserMsg.getContent(), verifiedCtx);
        String routeHint = decision.routeType().name();

        UpstreamCopilotReply upstream = invokeGeminiCopilot(
                targetUserMsg.getContent(),
                historyBeforeUser,
                routeHint,
                verifiedCtx,
                conv.getId()
        );

        String effectiveRoute = upstream.route() != null ? upstream.route() : routeHint;

        List<CopilotMessage> trailing = allMessages.subList(lastUserIdx + 1, allMessages.size());
        if (!trailing.isEmpty()) {
            messageRepository.deleteAll(trailing);
        }

        CopilotMessage assistantMsg = new CopilotMessage();
        assistantMsg.setConversation(conv);
        assistantMsg.setRole("assistant");
        assistantMsg.setContent(upstream.answer());
        assistantMsg.setIntentRoute(effectiveRoute);
        assistantMsg.setPageContext(verifiedCtx.currentPage());
        assistantMsg.setBusinessIdContext(verifiedCtx.businessId());
        assistantMsg.setSourcesJson(writeJsonQuietly(upstream.sources()));
        assistantMsg.setTraceJson(writeJsonQuietly(upstream.trace()));
        assistantMsg.setVisualsJson(writeJsonQuietly(upstream.visuals()));
        assistantMsg.setDataBadgesJson(writeJsonQuietly(upstream.dataBadges()));
        assistantMsg.setCreatedAt(LocalDateTime.now());
        assistantMsg = messageRepository.save(assistantMsg);

        conv.setUpdatedAt(LocalDateTime.now());
        conv.setLastRoute(effectiveRoute);
        conversationRepository.save(conv);

        return new CopilotChatResponseDTO(
                conv.getId(),
                conv.getTitle(),
                effectiveRoute,
                toMessageDTO(targetUserMsg),
                toMessageDTO(assistantMsg),
                upstream.sources(),
                upstream.trace(),
                upstream.visuals(),
                upstream.dataBadges(),
                upstream.executionStatus()
        );
    }

    private record UpstreamCopilotReply(
            String answer,
            String route,
            List<Map<String, Object>> sources,
            List<Map<String, Object>> trace,
            Map<String, Object> visuals,
            List<String> dataBadges,
            String executionStatus
    ) {}

    @SuppressWarnings("unchecked")
    private UpstreamCopilotReply invokeGeminiCopilot(
            String question,
            List<CopilotMessage> priorMessages,
            String routeHint,
            CopilotContextDTO ctx,
            Long conversationId) {

        if (ragServiceToken == null || ragServiceToken.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "AI service token is not configured");
        }

        int start = Math.max(0, priorMessages.size() - MAX_HISTORY_TURNS);
        List<Map<String, String>> boundedHistory = new ArrayList<>();
        for (int i = start; i < priorMessages.size(); i++) {
            CopilotMessage m = priorMessages.get(i);
            boundedHistory.add(Map.of("role", m.getRole(), "content", m.getContent()));
        }

        Map<String, Object> contextMap = new LinkedHashMap<>();
        contextMap.put("current_page", ctx.currentPage());
        contextMap.put("business_id", ctx.businessId() != null ? String.valueOf(ctx.businessId()) : null);
        contextMap.put("business_name", ctx.businessName());

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("user_id", String.valueOf(ctx.userId()));
        payload.put("business_id", ctx.businessId() != null ? String.valueOf(ctx.businessId()) : null);
        payload.put("conversation_id", conversationId != null ? String.valueOf(conversationId) : null);
        payload.put("question", question);
        payload.put("history", boundedHistory);
        payload.put("route", routeHint);
        payload.put("context", contextMap);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("X-Revenuelens-Service-Token", ragServiceToken);
        headers.set("X-Revenuelens-User-Id", String.valueOf(ctx.userId()));
        if (ctx.businessId() != null) {
            headers.set("X-Revenuelens-Business-Id", String.valueOf(ctx.businessId()));
        }

        try {
            Map<String, Object> response = restTemplate.postForEntity(
                    ragServiceUrl + "/copilot/chat",
                    new HttpEntity<>(payload, headers),
                    Map.class
            ).getBody();

            if (response == null || response.get("answer") == null) {
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Empty response from AI Copilot service");
            }

            String answer = String.valueOf(response.get("answer"));
            String actualRoute = response.get("route") != null
                    ? CopilotRouteType.fromStringOrDefault(String.valueOf(response.get("route")),
                            CopilotRouteType.fromStringOrDefault(routeHint, CopilotRouteType.GENERAL_CHAT)).name()
                    : routeHint;

            List<Map<String, Object>> sources = safeMapList(response.get("sources"));
            List<Map<String, Object>> trace = safeMapList(response.get("trace"));
            Map<String, Object> visuals = response.get("visuals") instanceof Map<?, ?> m
                    ? (Map<String, Object>) m : Map.of();
            List<String> dataBadges = safeStringList(response.get("dataBadges"));
            String execStatus = response.get("executionStatus") != null
                    ? String.valueOf(response.get("executionStatus")) : "COMPLETED";

            return new UpstreamCopilotReply(answer, actualRoute, sources, trace, visuals, dataBadges, execStatus);
        } catch (HttpStatusCodeException ex) {
            HttpStatus status = HttpStatus.resolve(ex.getStatusCode().value());
            if (status == null) status = HttpStatus.BAD_GATEWAY;
            String msg = extractErrorDetail(ex.getResponseBodyAsString());
            logger.warn("Copilot AI upstream HTTP {} for userId={}: {}", status.value(), ctx.userId(), msg);
            throw new ResponseStatusException(status, msg);
        } catch (RestClientException ex) {
            logger.warn("Copilot AI upstream unreachable for userId={}: {}", ctx.userId(), ex.getMessage());
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "RevenueLens Copilot AI service is temporarily unavailable");
        }
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> safeMapList(Object raw) {
        if (!(raw instanceof List<?> list)) return List.of();
        List<Map<String, Object>> out = new ArrayList<>();
        for (Object item : list) {
            if (item instanceof Map<?, ?> map) {
                out.add((Map<String, Object>) map);
            }
        }
        return out;
    }

    private List<String> safeStringList(Object raw) {
        if (!(raw instanceof List<?> list)) return List.of();
        List<String> out = new ArrayList<>();
        for (Object item : list) {
            if (item != null && !String.valueOf(item).isBlank()) {
                out.add(String.valueOf(item));
            }
        }
        return out;
    }

    private String writeJsonQuietly(Object obj) {
        if (obj == null) return null;
        if (obj instanceof Collection<?> c && c.isEmpty()) return null;
        if (obj instanceof Map<?, ?> m && m.isEmpty()) return null;
        try {
            return jsonMapper.writeValueAsString(obj);
        } catch (Exception ex) {
            return null;
        }
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> readListOfMaps(String json) {
        if (json == null || json.isBlank()) return List.of();
        try {
            return (List<Map<String, Object>>) jsonMapper.readValue(json, List.class);
        } catch (Exception ex) {
            return List.of();
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> readMap(String json) {
        if (json == null || json.isBlank()) return Map.of();
        try {
            return (Map<String, Object>) jsonMapper.readValue(json, Map.class);
        } catch (Exception ex) {
            return Map.of();
        }
    }

    @SuppressWarnings("unchecked")
    private List<String> readListOfStrings(String json) {
        if (json == null || json.isBlank()) return List.of();
        try {
            return (List<String>) jsonMapper.readValue(json, List.class);
        } catch (Exception ex) {
            return List.of();
        }
    }

    private String extractErrorDetail(String body) {
        if (body == null || body.isBlank()) {
            return "Unable to generate AI response.";
        }
        try {
            Map<String, Object> parsed = JsonParserFactory.getJsonParser().parseMap(body);
            if (parsed.get("detail") != null) return String.valueOf(parsed.get("detail"));
            if (parsed.get("message") != null) return String.valueOf(parsed.get("message"));
        } catch (Exception ignored) {
            // fallback below
        }
        return "AI service could not complete this request.";
    }

    private String deriveTitle(String prompt) {
        String singleLine = prompt.replaceAll("\\s+", " ").trim();
        if (singleLine.length() <= 56) {
            return singleLine;
        }
        return singleLine.substring(0, 53).trim() + "...";
    }

    private CopilotMessageDTO toMessageDTO(CopilotMessage m) {
        return new CopilotMessageDTO(
                m.getId(),
                m.getRole(),
                m.getContent(),
                m.getIntentRoute(),
                m.getPageContext(),
                m.getBusinessIdContext(),
                m.getCreatedAt(),
                readListOfMaps(m.getSourcesJson()),
                readListOfMaps(m.getTraceJson()),
                readMap(m.getVisualsJson()),
                readListOfStrings(m.getDataBadgesJson())
        );
    }
}
