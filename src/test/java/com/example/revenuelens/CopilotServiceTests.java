package com.example.revenuelens;

import com.example.revenuelens.copilot.CopilotRouteType;
import com.example.revenuelens.copilot.CopilotRouterService;
import com.example.revenuelens.dto.CopilotDTOs.*;
import com.example.revenuelens.dto.ProductPerformanceDTO;
import com.example.revenuelens.dto.RegionPerformanceDTO;
import com.example.revenuelens.entity.*;
import com.example.revenuelens.exception.InvalidRequestException;
import com.example.revenuelens.exception.ResourceNotFoundException;
import com.example.revenuelens.repository.*;
import com.example.revenuelens.service.BusinessPulseService;
import com.example.revenuelens.service.CopilotService;
import com.example.revenuelens.service.SalesAnalyticsService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class CopilotServiceTests {

    private CopilotConversationRepository conversationRepository;
    private CopilotMessageRepository messageRepository;
    private UserRepository userRepository;
    private BusinessRepository businessRepository;
    private CopilotRouterService routerService;
    private RestTemplate restTemplate;
    private CopilotService copilotService;

    private User owner;
    private Business ownedBusiness;
    private Business secondBusiness;

    @BeforeEach
    void setUp() {
        conversationRepository = mock(CopilotConversationRepository.class);
        messageRepository = mock(CopilotMessageRepository.class);
        userRepository = mock(UserRepository.class);
        businessRepository = mock(BusinessRepository.class);
        routerService = new CopilotRouterService();
        restTemplate = mock(RestTemplate.class);
        copilotService = new CopilotService(
                conversationRepository,
                messageRepository,
                userRepository,
                businessRepository,
                routerService,
                restTemplate,
                "http://localhost:8001",
                "test-internal-token"
        );

        owner = new User();
        owner.setId(7L);
        owner.setEmail("owner@revenuelens.io");
        owner.setName("Owner");

        ownedBusiness = new Business();
        ownedBusiness.setId(19L);
        ownedBusiness.setName("NovaTech Electronics Pvt. Ltd.");
        ownedBusiness.setOwner(owner);

        secondBusiness = new Business();
        secondBusiness.setId(1L);
        secondBusiness.setName("Apex Retail Solutions");
        secondBusiness.setOwner(owner);

        when(userRepository.findByEmail("owner@revenuelens.io")).thenReturn(Optional.of(owner));
        when(businessRepository.findByIdAndOwnerId(19L, 7L)).thenReturn(Optional.of(ownedBusiness));
        when(businessRepository.findByIdAndOwnerId(1L, 7L)).thenReturn(Optional.of(secondBusiness));
    }

    @Test
    void phase2RouterClassifiesAllSevenIntentsAndRespectsPageContext() {
        CopilotContextDTO productsCtx = new CopilotContextDTO(7L, "owner@revenuelens.io", 19L, "NovaTech", "/products");
        CopilotContextDTO txnCtx = new CopilotContextDTO(7L, "owner@revenuelens.io", 19L, "NovaTech", "/transactions");

        assertEquals(CopilotRouteType.GENERAL_CHAT, routerService.route("Explain neural networks.", productsCtx).routeType());
        assertEquals(CopilotRouteType.BUSINESS_ANALYTICS, routerService.route("What was my revenue last month?", productsCtx).routeType());
        assertEquals(CopilotRouteType.BUSINESS_ANALYTICS, routerService.route("Which product should I focus on?", productsCtx).routeType());
        assertEquals(CopilotRouteType.ANOMALY_DETECTION, routerService.route("Find unusual transactions.", txnCtx).routeType());
        assertEquals(CopilotRouteType.FORECASTING, routerService.route("Forecast revenue next quarter.", productsCtx).routeType());
        assertEquals(CopilotRouteType.DOCUMENT_QUERY, routerService.route("What does the uploaded Q3 policy document say?", productsCtx).routeType());
        assertEquals(CopilotRouteType.ACTION_REQUEST, routerService.route("Create a report of my top-selling products.", productsCtx).routeType());
        assertEquals(CopilotRouteType.MIXED_QUERY, routerService.route("Compare my uploaded Q3 report with actual database revenue.", productsCtx).routeType());
        assertEquals(CopilotRouteType.MIXED_QUERY, routerService.route("Explain what a profit margin is and calculate mine.", productsCtx).routeType());
    }

    @Test
    void preventsCrossBusinessMixingWithinLockedConversation() {
        CopilotConversation conv = new CopilotConversation();
        conv.setId(500L);
        conv.setTitle("NovaTech Revenue");
        conv.setUser(owner);
        conv.setActiveBusinessId(19L);
        conv.setCreatedAt(LocalDateTime.now());
        conv.setUpdatedAt(LocalDateTime.now());

        when(conversationRepository.findByIdAndUserEmail(500L, "owner@revenuelens.io")).thenReturn(Optional.of(conv));

        ResponseStatusException conflict = assertThrows(ResponseStatusException.class, () -> copilotService.sendMessage(
                new CopilotChatRequest(500L, "Now analyze Apex revenue", 1L, "/dashboard"),
                "owner@revenuelens.io"
        ));
        assertEquals(HttpStatus.CONFLICT, conflict.getStatusCode());
    }

    @Test
    void persistsAndHydratesRichVisualsSourcesAndTrace() {
        when(conversationRepository.save(any(CopilotConversation.class))).thenAnswer(inv -> {
            CopilotConversation c = inv.getArgument(0);
            if (c.getId() == null) c.setId(205L);
            return c;
        });

        List<CopilotMessage> store = new ArrayList<>();
        long[] seq = {1L};
        when(messageRepository.save(any(CopilotMessage.class))).thenAnswer(inv -> {
            CopilotMessage m = inv.getArgument(0);
            if (m.getId() == null) m.setId(seq[0]++);
            store.add(m);
            return m;
        });
        when(messageRepository.findByConversationIdOrderByCreatedAtAscIdAsc(205L)).thenAnswer(inv -> store);

        Map<String, Object> upstreamPayload = Map.of(
                "answer", "Completed revenue is ₹13,15,500.",
                "route", "BUSINESS_ANALYTICS",
                "sources", List.of(Map.of("documentName", "Database Analytics (NovaTech)", "pageNumber", "Revenue Analyst Agent")),
                "trace", List.of(Map.of("event", "AGENT_COMPLETED", "agentKey", "revenue_analyst", "status", "COMPLETED", "detail", "Done")),
                "visuals", Map.of("kpis", List.of(Map.of("label", "Total Revenue", "value", "₹13,15,500", "tone", "primary"))),
                "dataBadges", List.of("LIVE_DATABASE"),
                "executionStatus", "COMPLETED"
        );
        when(restTemplate.postForEntity(eq("http://localhost:8001/copilot/chat"), any(HttpEntity.class), eq(Map.class)))
                .thenReturn(ResponseEntity.ok(upstreamPayload));

        CopilotChatResponseDTO res = copilotService.sendMessage(
                new CopilotChatRequest(null, "What is my total revenue?", 19L, "/dashboard"),
                "owner@revenuelens.io"
        );

        assertEquals("BUSINESS_ANALYTICS", res.route());
        assertEquals(List.of("LIVE_DATABASE"), res.dataBadges());
        assertFalse(res.sources().isEmpty());
        assertTrue(res.visuals().containsKey("kpis"));

        CopilotConversation conv = new CopilotConversation();
        conv.setId(205L);
        conv.setTitle("What is my total revenue?");
        conv.setUser(owner);
        conv.setActiveBusinessId(19L);
        conv.setCreatedAt(LocalDateTime.now());
        conv.setUpdatedAt(LocalDateTime.now());
        when(conversationRepository.findByIdAndUserEmail(205L, "owner@revenuelens.io")).thenReturn(Optional.of(conv));

        CopilotConversationDetailDTO detail = copilotService.getConversation(205L, "owner@revenuelens.io");
        assertEquals(2, detail.messages().size());
        assertEquals(List.of("LIVE_DATABASE"), detail.messages().get(1).dataBadges());
        assertTrue(detail.messages().get(1).visuals().containsKey("kpis"));
    }

    @Test
    void businessPulseComputesRealInsightsAndHandlesInsufficientDataGracefully() {
        SalesAnalyticsService analyticsService = mock(SalesAnalyticsService.class);
        SalesTransactionRepository txnRepo = mock(SalesTransactionRepository.class);
        ProductRepository productRepo = mock(ProductRepository.class);

        BusinessPulseService pulseService = new BusinessPulseService(
                businessRepository, analyticsService, txnRepo, productRepo
        );

        when(businessRepository.findByIdAndOwnerEmail(19L, "owner@revenuelens.io")).thenReturn(Optional.of(ownedBusiness));
        when(txnRepo.findByBusinessIdOrderByTransactionDateDescIdDesc(19L)).thenReturn(List.of());
        BusinessPulseResponseDTO emptyPulse = pulseService.getPulse(19L, "/dashboard", "owner@revenuelens.io");
        assertFalse(emptyPulse.sufficientData());
        assertTrue(emptyPulse.insights().isEmpty());

        // Seed real statistical transactions across months + inactive customer + low stock
        SalesTransaction t1 = makeTxn(1L, "ORD-1", LocalDate.of(2026, 6, 10), 2, "10000", "Completed", "Arjun", "Laptop", "South");
        SalesTransaction t2 = makeTxn(2L, "ORD-2", LocalDate.of(2026, 9, 10), 2, "10000", "Completed", "Priya", "Laptop", "South");
        SalesTransaction t3 = makeTxn(3L, "ORD-3", LocalDate.of(2026, 9, 15), 2, "12000", "Completed", "Priya", "Phone", "South");
        SalesTransaction t4 = makeTxn(4L, "ORD-4", LocalDate.of(2026, 10, 5), 10, "50000", "Completed", "Enterprise Co", "Laptop", "West");
        SalesTransaction t5 = makeTxn(5L, "ORD-5", LocalDate.of(2026, 10, 12), 1, "5000", "Pending", "Priya", "Phone", "South");

        when(txnRepo.findByBusinessIdOrderByTransactionDateDescIdDesc(19L)).thenReturn(List.of(t5, t4, t3, t2, t1));
        Product lowStockProd = new Product();
        lowStockProd.setId(44L);
        lowStockProd.setName("NovaPower 65W");
        lowStockProd.setStock(5);
        when(productRepo.findByBusinessId(19L)).thenReturn(List.of(lowStockProd));
        when(analyticsService.getProductPerformance(19L, "owner@revenuelens.io"))
                .thenReturn(List.of(mock(ProductPerformanceDTO.class)));
        RegionPerformanceDTO reg = mock(RegionPerformanceDTO.class);
        when(reg.getRegion()).thenReturn("South");
        when(reg.getTotalRevenue()).thenReturn(new BigDecimal("49000"));
        when(reg.getTotalOrders()).thenReturn(4L);
        when(analyticsService.getRegionPerformance(19L, "owner@revenuelens.io")).thenReturn(List.of(reg));

        BusinessPulseResponseDTO pulse = pulseService.getPulse(19L, "/products", "owner@revenuelens.io");
        assertTrue(pulse.sufficientData());
        assertFalse(pulse.insights().isEmpty());
        assertEquals("PRODUCT_PERFORMANCE", pulse.insights().get(0).category());
    }

    @Test
    void rejectsUnauthorizedBusinessAndPropagatesUpstreamErrors() {
        when(businessRepository.findByIdAndOwnerId(999L, 7L)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> copilotService.sendMessage(
                new CopilotChatRequest(null, "Revenue summary", 999L, "/dashboard"),
                "owner@revenuelens.io"
        ));

        when(conversationRepository.findByIdAndUserEmail(300L, "owner@revenuelens.io")).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> copilotService.getConversation(300L, "owner@revenuelens.io"));
        assertThrows(InvalidRequestException.class, () -> copilotService.sendMessage(
                new CopilotChatRequest(null, "  ", 19L, "/dashboard"),
                "owner@revenuelens.io"
        ));

        when(conversationRepository.save(any(CopilotConversation.class))).thenAnswer(inv -> {
            CopilotConversation c = inv.getArgument(0);
            c.setId(301L);
            return c;
        });
        when(restTemplate.postForEntity(eq("http://localhost:8001/copilot/chat"), any(HttpEntity.class), eq(Map.class)))
                .thenThrow(HttpClientErrorException.create(
                        HttpStatus.TOO_MANY_REQUESTS,
                        "Too Many Requests",
                        HttpHeaders.EMPTY,
                        "{\"detail\":\"Gemini quota exceeded\"}".getBytes(StandardCharsets.UTF_8),
                        StandardCharsets.UTF_8
                ));

        ResponseStatusException err = assertThrows(ResponseStatusException.class, () -> copilotService.sendMessage(
                new CopilotChatRequest(null, "Hello", 19L, "/dashboard"),
                "owner@revenuelens.io"
        ));
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, err.getStatusCode());
    }

    private SalesTransaction makeTxn(
            Long id, String orderId, LocalDate date, int qty, String price, String status, String customer, String product, String region) {
        SalesTransaction t = new SalesTransaction();
        t.setId(id);
        t.setExternalOrderId(orderId);
        t.setTransactionDate(date);
        t.setQuantity(qty);
        t.setUnitPrice(new BigDecimal(price));
        t.setUnitCost(new BigDecimal("1000"));
        t.setStatus(status);
        t.setCustomerName(customer);
        t.setProductName(product);
        t.setRegion(region);
        return t;
    }
}
