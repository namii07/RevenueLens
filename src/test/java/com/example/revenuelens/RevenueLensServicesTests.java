package com.example.revenuelens;

import com.example.revenuelens.controller.AiProxyController;
import com.example.revenuelens.controller.InternalAnalyticsController;
import com.example.revenuelens.dto.*;
import com.example.revenuelens.entity.*;
import com.example.revenuelens.exception.GlobalExceptionHandler;
import com.example.revenuelens.exception.InvalidRequestException;
import com.example.revenuelens.exception.ResourceNotFoundException;
import com.example.revenuelens.repository.*;
import com.example.revenuelens.service.*;
import io.jsonwebtoken.JwtException;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class RevenueLensServicesTests {

    private static final String TEST_JWT_SECRET =
            "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWYwMTIzNDU2Nzg5YWJjZGVm";

    @Test
    void jwtServiceGeneratesAndValidatesTokens() {
        JwtService jwtService = new JwtService(TEST_JWT_SECRET);
        String token = jwtService.generateToken("owner@example.com");
        assertNotNull(token);
        assertEquals("owner@example.com", jwtService.extractEmail(token));
        assertThrows(JwtException.class, () -> jwtService.extractEmail(token + "tamper"));
    }

    @Test
    void aiAnalystRoutesDatabaseAndDocumentQuestionsCorrectly() {
        SalesAnalyticsService analyticsService = mock(SalesAnalyticsService.class);
        AiAnalystService analystService = new AiAnalystService(analyticsService);

        assertTrue(analystService.isDatabaseQuestion("What is my total revenue this month?"));
        assertTrue(analystService.isDatabaseQuestion("Which product generated the highest revenue?"));
        assertTrue(analystService.isDatabaseQuestion("Which region performed best?"));
        assertTrue(analystService.isDatabaseQuestion("Compare this quarter with the previous quarter."));
        assertTrue(analystService.isDatabaseQuestion("What is my average order value?"));

        assertFalse(analystService.isDatabaseQuestion("What was the total revenue in Q3 2026?"));
        assertFalse(analystService.isDatabaseQuestion("What was the total revenue in Q3?"));
        assertFalse(analystService.isDatabaseQuestion("What were the major expenses mentioned in the uploaded report?"));
        assertFalse(analystService.isDatabaseQuestion("What is the Q4 revenue target?"));
        assertFalse(analystService.isDatabaseQuestion("Summarize the uploaded business report."));

        when(analyticsService.getDashboardSummary(1L, "u@test.com"))
                .thenReturn(new DashboardSummaryDTO(
                        new BigDecimal("4500000.00"),
                        new BigDecimal("2500000.00"),
                        new BigDecimal("2000000.00"),
                        new BigDecimal("44.44"),
                        3L, 10L, 2L));
        when(analyticsService.getDashboardSummaryByDateRange(eq(1L), any(), any(), eq("u@test.com")))
                .thenReturn(new DashboardSummaryDTO(
                        new BigDecimal("12000.00"),
                        new BigDecimal("7000.00"),
                        new BigDecimal("5000.00"),
                        new BigDecimal("41.67"),
                        2L, 8L, 2L));

        Map<String, Object> answer = analystService.answerDatabaseQuestion(
                1L, "Acme Corp", "u@test.com", "What is my average order value?", null);
        assertEquals("DATABASE", answer.get("route"));
        assertTrue(String.valueOf(answer.get("answer")).contains("₹15,00,000.00"));
        assertTrue(String.valueOf(answer.get("answer")).contains("₹45,00,000.00"));
        assertFalse(((List<?>) answer.get("sources")).isEmpty());

        Map<String, Object> monthAnswer = analystService.answerDatabaseQuestion(
                1L, "Acme Corp", "u@test.com", "What is my total revenue this month?", null);
        assertEquals("DATABASE", monthAnswer.get("route"));
        assertTrue(String.valueOf(monthAnswer.get("answer")).contains("12,000.00"));

        Map<String, Object> qtrAnswer = analystService.answerDatabaseQuestion(
                1L, "Acme Corp", "u@test.com", "Compare this quarter with the previous quarter.", null);
        assertEquals("DATABASE", qtrAnswer.get("route"));
        assertTrue(String.valueOf(qtrAnswer.get("answer")).contains("Quarter-over-Quarter Comparison"));
    }

    @Test
    void reportServiceGeneratesValidCsvExcelAndPdfAndEnforcesOwnership() throws Exception {
        BusinessRepository businessRepo = mock(BusinessRepository.class);
        SalesAnalyticsService analyticsService = mock(SalesAnalyticsService.class);
        SalesTransactionRepository txnRepo = mock(SalesTransactionRepository.class);
        ReportService reportService = new ReportService(businessRepo, analyticsService, txnRepo);

        Business biz = new Business();
        biz.setId(10L);
        biz.setName("Acme Retail");

        when(businessRepo.findByIdAndOwnerEmail(10L, "owner@test.com")).thenReturn(Optional.of(biz));
        when(businessRepo.findByIdAndOwnerEmail(10L, "other@test.com")).thenReturn(Optional.empty());

        when(analyticsService.getDashboardSummary(10L, "owner@test.com"))
                .thenReturn(new DashboardSummaryDTO(
                        new BigDecimal("25000"), new BigDecimal("15000"),
                        new BigDecimal("10000"), new BigDecimal("40.00"),
                        5L, 12L, 3L));
        when(analyticsService.getProductPerformance(10L, "owner@test.com"))
                .thenReturn(List.of(new ProductPerformanceDTO(
                        1L, "Headphones", "Electronics", 10L,
                        new BigDecimal("20000"), new BigDecimal("12000"), new BigDecimal("8000"))));
        when(analyticsService.getRegionPerformance(10L, "owner@test.com"))
                .thenReturn(List.of(new RegionPerformanceDTO(
                        "Chennai", 5L, 12L,
                        new BigDecimal("25000"), new BigDecimal("15000"), new BigDecimal("10000"))));
        when(analyticsService.getCustomerPerformance(10L, "owner@test.com"))
                .thenReturn(List.of(new CustomerPerformanceDTO(
                        1L, "Arun", "arun@test.com", 2L, 5L, new BigDecimal("10000"))));
        when(txnRepo.findByBusinessIdOrderByTransactionDateDescIdDesc(10L)).thenReturn(List.of());

        assertThrows(ResourceNotFoundException.class, () ->
                reportService.generateReport(10L, "revenue-summary", "csv", null, null, "other@test.com"));

        ReportService.GeneratedReport csv = reportService.generateReport(
                10L, "revenue-summary", "csv", null, null, "owner@test.com");
        String csvText = new String(csv.bytes(), StandardCharsets.UTF_8);
        assertTrue(csvText.contains("Acme Retail"));
        assertTrue(csvText.contains("Headphones"));
        assertTrue(csvText.contains("Chennai"));

        ReportService.GeneratedReport xlsx = reportService.generateReport(
                10L, "revenue-summary", "excel", null, null, "owner@test.com");
        try (Workbook wb = WorkbookFactory.create(new ByteArrayInputStream(xlsx.bytes()))) {
            assertEquals(5, wb.getNumberOfSheets());
            assertEquals("Summary", wb.getSheetName(0));
            assertEquals("Headphones", wb.getSheet("Products").getRow(1).getCell(0).getStringCellValue());
        }

        ReportService.GeneratedReport pdf = reportService.generateReport(
                10L, "revenue-summary", "pdf", null, null, "owner@test.com");
        String pdfText = new String(pdf.bytes(), StandardCharsets.ISO_8859_1);
        assertTrue(pdfText.startsWith("%PDF-1.4"));
        assertTrue(pdfText.contains("%%EOF"));
        assertTrue(pdfText.contains("Acme Retail"));
    }

    @Test
    void salesImportServiceValidatesAndPreventsDuplicates() {
        SalesFileParserService parser = new SalesFileParserService();
        BusinessRepository businessRepo = mock(BusinessRepository.class);
        DataImportRepository importRepo = mock(DataImportRepository.class);
        SalesTransactionRepository txnRepo = mock(SalesTransactionRepository.class);
        ProductRepository productRepo = mock(ProductRepository.class);
        CustomerRepository customerRepo = mock(CustomerRepository.class);

        SalesImportService importService = new SalesImportService(
                parser, businessRepo, importRepo, txnRepo, productRepo, customerRepo);

        Business biz = new Business();
        biz.setId(5L);
        biz.setName("Test Biz");
        when(businessRepo.findByIdAndOwnerEmail(5L, "owner@test.com")).thenReturn(Optional.of(biz));
        when(importRepo.save(any(DataImport.class))).thenAnswer(inv -> {
            DataImport di = inv.getArgument(0);
            if (di.getId() == null) di.setId(1L);
            return di;
        });
        when(txnRepo.existsByBusinessIdAndExternalOrderId(5L, "ORD-EXISTING")).thenReturn(true);
        when(txnRepo.existsByBusinessIdAndExternalOrderId(5L, "ORD-NEW")).thenReturn(false);

        String csv = "orderid,transactiondate,quantity,unitprice,unitcost,region,productname,customername\n"
                + "ORD-NEW,2026-11-20,2,500,300,Chennai,Watch,Arun\n"
                + "ORD-NEW,2026-11-20,1,500,300,Chennai,Watch,Arun\n"
                + "ORD-EXISTING,2026-11-21,1,400,200,Madurai,Watch,Arun\n"
                + "ORD-BAD,-invalid-date-,1,400,200,Madurai,Watch,Arun\n";

        MockMultipartFile file = new MockMultipartFile(
                "file", "sales.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8));

        ImportResultDTO result = importService.importFile(file, 5L, "Sales", "owner@test.com");
        assertEquals("PARTIAL", result.getStatus());
        assertEquals(4, result.getTotalRows());
        assertEquals(1, result.getSuccessfulRows());
        assertEquals(3, result.getFailedRows());
        assertNotNull(result.getErrorDetails());
        assertTrue(result.getErrorDetails().contains("Duplicate order ID"));
    }

    @Test
    void salesTransactionServiceResolvesEntitiesAndBlocksCrossBusinessIdor() {
        SalesTransactionRepository txnRepo = mock(SalesTransactionRepository.class);
        BusinessRepository businessRepo = mock(BusinessRepository.class);
        ProductRepository productRepo = mock(ProductRepository.class);
        CustomerRepository customerRepo = mock(CustomerRepository.class);

        SalesTransactionService service = new SalesTransactionService(
                txnRepo, businessRepo, productRepo, customerRepo);

        Business biz1 = new Business();
        biz1.setId(1L);
        Business biz2 = new Business();
        biz2.setId(2L);

        Product p1 = new Product();
        p1.setId(10L);
        p1.setName("Smart Watch");
        p1.setBusiness(biz1);

        Product p2 = new Product();
        p2.setId(20L);
        p2.setName("Other Biz Product");
        p2.setBusiness(biz2);

        Customer c1 = new Customer();
        c1.setId(30L);
        c1.setName("Priya");
        c1.setBusiness(biz1);

        when(businessRepo.findByIdAndOwnerEmail(1L, "u@test.com")).thenReturn(Optional.of(biz1));
        when(productRepo.findByBusinessIdAndNameIgnoreCase(1L, "Smart Watch")).thenReturn(List.of(p1));
        when(customerRepo.findByBusinessIdAndNameIgnoreCase(1L, "Priya")).thenReturn(List.of(c1));
        when(productRepo.findByIdAndBusinessOwnerEmail(20L, "u@test.com")).thenReturn(Optional.of(p2));
        when(txnRepo.save(any(SalesTransaction.class))).thenAnswer(inv -> inv.getArgument(0));

        SalesTransaction valid = new SalesTransaction();
        valid.setExternalOrderId("TXN-1");
        valid.setTransactionDate(LocalDate.now());
        valid.setQuantity(2);
        valid.setUnitPrice(new BigDecimal("1000"));
        valid.setUnitCost(new BigDecimal("600"));
        valid.setProductName("Smart Watch");
        valid.setCustomerName("Priya");

        SalesTransaction saved = service.addTransaction(valid, 1L, "u@test.com");
        assertEquals(p1, saved.getProduct());
        assertEquals(c1, saved.getCustomer());

        SalesTransaction crossBiz = new SalesTransaction();
        crossBiz.setExternalOrderId("TXN-2");
        crossBiz.setTransactionDate(LocalDate.now());
        crossBiz.setQuantity(1);
        crossBiz.setUnitPrice(new BigDecimal("100"));
        crossBiz.setProduct(p2);

        assertThrows(ResourceNotFoundException.class, () ->
                service.addTransaction(crossBiz, 1L, "u@test.com"));

        SalesTransaction invalidQty = new SalesTransaction();
        invalidQty.setExternalOrderId("TXN-3");
        invalidQty.setTransactionDate(LocalDate.now());
        invalidQty.setQuantity(0);
        invalidQty.setUnitPrice(new BigDecimal("100"));
        assertThrows(InvalidRequestException.class, () ->
                service.addTransaction(invalidQty, 1L, "u@test.com"));
    }

    @Test
    void businessServiceValidatesLengthsAndGlobalHandlerDistinguishesTruncationVsConflict() {
        BusinessRepository businessRepo = mock(BusinessRepository.class);
        UserRepository userRepo = mock(UserRepository.class);
        SalesTransactionRepository txnRepo = mock(SalesTransactionRepository.class);
        ProductRepository productRepo = mock(ProductRepository.class);
        CustomerRepository customerRepo = mock(CustomerRepository.class);
        DataImportRepository importRepo = mock(DataImportRepository.class);

        BusinessService service = new BusinessService(
                businessRepo, userRepo, txnRepo, importRepo, productRepo, customerRepo);

        User owner = new User();
        owner.setId(7L);
        owner.setEmail("owner@test.com");
        when(userRepo.findByEmail("owner@test.com")).thenReturn(Optional.of(owner));
        when(businessRepo.save(any(Business.class))).thenAnswer(inv -> inv.getArgument(0));

        Business oversizedDesc = new Business();
        oversizedDesc.setName("Valid Biz");
        oversizedDesc.setDescription("x".repeat(1001));
        assertThrows(InvalidRequestException.class, () ->
                service.createBusiness(oversizedDesc, "owner@test.com"));

        Business validBiz = new Business();
        validBiz.setName("  Apex Second Branch  ");
        validBiz.setIndustry("  Retail  ");
        validBiz.setLocation("  Chennai  ");
        validBiz.setDescription("  600 chars allowed: " + "a".repeat(580));
        Business saved = service.createBusiness(validBiz, "owner@test.com");
        assertEquals("Apex Second Branch", saved.getName());
        assertEquals(599, saved.getDescription().length());

        GlobalExceptionHandler handler = new GlobalExceptionHandler();
        MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/businesses");

        ResponseEntity<ApiErrorDTO> truncResp = handler.handleDataIntegrityViolation(
                new DataIntegrityViolationException("Data truncation: Data too long for column 'description'"), req);
        assertEquals(HttpStatus.BAD_REQUEST, truncResp.getStatusCode());

        ResponseEntity<ApiErrorDTO> dupResp = handler.handleDataIntegrityViolation(
                new DataIntegrityViolationException("Duplicate entry 'SKU-1' for key 'products.UK'"), req);
        assertEquals(HttpStatus.CONFLICT, dupResp.getStatusCode());
    }

    @Test
    void reportServiceAppliesCategoryProductAndRegionFilters() {
        BusinessRepository businessRepo = mock(BusinessRepository.class);
        SalesAnalyticsService analyticsService = mock(SalesAnalyticsService.class);
        SalesTransactionRepository txnRepo = mock(SalesTransactionRepository.class);
        ReportService reportService = new ReportService(businessRepo, analyticsService, txnRepo);

        Business biz = new Business();
        biz.setId(10L);
        biz.setName("Acme Retail");
        when(businessRepo.findByIdAndOwnerEmail(10L, "owner@test.com")).thenReturn(Optional.of(biz));

        Product electronics = new Product();
        electronics.setId(1L);
        electronics.setName("Laptop Pro");
        electronics.setCategory("Electronics");

        Product furniture = new Product();
        furniture.setId(2L);
        furniture.setName("Office Desk");
        furniture.setCategory("Furniture");

        SalesTransaction t1 = new SalesTransaction();
        t1.setExternalOrderId("ORD-1");
        t1.setTransactionDate(LocalDate.of(2026, 12, 1));
        t1.setQuantity(2);
        t1.setUnitPrice(new BigDecimal("1000.00"));
        t1.setUnitCost(new BigDecimal("600.00"));
        t1.setProduct(electronics);
        t1.setProductName("Laptop Pro");
        t1.setCustomerName("Arun");
        t1.setRegion("South");
        t1.setStatus("Completed");

        SalesTransaction t2 = new SalesTransaction();
        t2.setExternalOrderId("ORD-2");
        t2.setTransactionDate(LocalDate.of(2026, 12, 2));
        t2.setQuantity(1);
        t2.setUnitPrice(new BigDecimal("500.00"));
        t2.setUnitCost(new BigDecimal("300.00"));
        t2.setProduct(furniture);
        t2.setProductName("Office Desk");
        t2.setCustomerName("Priya");
        t2.setRegion("North");
        t2.setStatus("Completed");

        when(txnRepo.findByBusinessIdOrderByTransactionDateDescIdDesc(10L)).thenReturn(List.of(t1, t2));

        ReportService.GeneratedReport filteredCsv = reportService.generateReport(
                10L, "revenue-summary", "csv", null, null, "Electronics", null, "South", "owner@test.com");
        String csvText = new String(filteredCsv.bytes(), StandardCharsets.UTF_8);
        assertTrue(csvText.contains("Category: Electronics"));
        assertTrue(csvText.contains("Region: South"));
        assertTrue(csvText.contains("Laptop Pro"));
        assertFalse(csvText.contains("Office Desk"));
        assertTrue(csvText.contains("2000.00"));
    }

    @Test
    void internalAnalyticsControllerEnforcesServiceTokenOwnershipAndComputesDomainData() {
        BusinessRepository businessRepo = mock(BusinessRepository.class);
        SalesAnalyticsService analyticsService = mock(SalesAnalyticsService.class);
        ProductRepository productRepo = mock(ProductRepository.class);
        CustomerRepository customerRepo = mock(CustomerRepository.class);
        SalesTransactionRepository txnRepo = mock(SalesTransactionRepository.class);

        InternalAnalyticsController controller = new InternalAnalyticsController(
                businessRepo, analyticsService, productRepo, customerRepo, txnRepo, "secret-token");

        User owner = new User();
        owner.setId(6L);
        owner.setEmail("owner@novatech.com");
        Business biz = new Business();
        biz.setId(19L);
        biz.setName("NovaTech");
        biz.setOwner(owner);

        when(businessRepo.findByIdAndOwnerId(19L, 6L)).thenReturn(Optional.of(biz));
        when(businessRepo.findByIdAndOwnerId(19L, 99L)).thenReturn(Optional.empty());

        assertThrows(ResponseStatusException.class, () ->
                controller.getMonthlyTrends("wrong-token", "6", "19", null, null));
        assertThrows(ResourceNotFoundException.class, () ->
                controller.getMonthlyTrends("secret-token", "99", "19", null, null));

        SalesTransaction completed = new SalesTransaction();
        completed.setExternalOrderId("ORD-1");
        completed.setTransactionDate(LocalDate.of(2026, 10, 10));
        completed.setQuantity(2);
        completed.setUnitPrice(new BigDecimal("1000"));
        completed.setUnitCost(new BigDecimal("600"));
        completed.setStatus("Completed");
        completed.setRegion("South");
        completed.setProductName("NovaPhone");

        SalesTransaction cancelled = new SalesTransaction();
        cancelled.setExternalOrderId("ORD-2");
        cancelled.setTransactionDate(LocalDate.of(2026, 10, 12));
        cancelled.setQuantity(1);
        cancelled.setUnitPrice(new BigDecimal("500"));
        cancelled.setUnitCost(new BigDecimal("300"));
        cancelled.setStatus("Cancelled");
        cancelled.setRegion("South");

        when(txnRepo.findByBusinessIdOrderByTransactionDateDescIdDesc(19L))
                .thenReturn(List.of(completed, cancelled));

        Map<String, Object> trends = controller.getMonthlyTrends("secret-token", "6", "19", null, null);
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> months = (List<Map<String, Object>>) trends.get("months");
        assertEquals(1, months.size());
        assertEquals(new BigDecimal("2000"), months.get(0).get("revenue"));

        Map<String, Object> statusSummary = controller.getTransactionStatusSummary("secret-token", "6", "19", null, null);
        assertEquals(2, statusSummary.get("totalTransactions"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void aiProxyControllerEnforcesOwnershipFeatureFlagOverridesAndDatabaseFallback() {
        BusinessRepository businessRepo = mock(BusinessRepository.class);
        UserRepository userRepo = mock(UserRepository.class);
        AiAnalystService analystService = mock(AiAnalystService.class);
        RestTemplate restTemplate = mock(RestTemplate.class);

        User userA = new User();
        userA.setId(6L);
        userA.setEmail("a@test.com");
        Business bizA = new Business();
        bizA.setId(19L);
        bizA.setName("NovaTech");
        bizA.setOwner(userA);

        when(userRepo.findByEmail("a@test.com")).thenReturn(Optional.of(userA));
        when(businessRepo.findByIdAndOwnerEmail(19L, "a@test.com")).thenReturn(Optional.of(bizA));
        when(businessRepo.findByIdAndOwnerEmail(20L, "a@test.com")).thenReturn(Optional.empty());

        var authA = new UsernamePasswordAuthenticationToken("a@test.com", null, List.of());

        // 1. Flag disabled: client CANNOT force use_orchestrator=true or user_id="999"
        AiProxyController disabledProxy = new AiProxyController(
                restTemplate, businessRepo, userRepo, analystService,
                "http://localhost:8001", "svc-tok", false);

        // User A cannot access Business 20
        assertThrows(ResourceNotFoundException.class, () ->
                disabledProxy.chat(Map.of("businessId", 20L, "question", "Revenue?"), authA));

        when(analystService.isDatabaseQuestion("What is my total revenue?")).thenReturn(true);
        when(analystService.answerDatabaseQuestion(19L, "NovaTech", "a@test.com", "What is my total revenue?", null))
                .thenReturn(Map.of("conversationId", "c1", "answer", "₹100", "route", "DATABASE", "sources", List.of()));

        ResponseEntity<?> dbResp = disabledProxy.chat(
                Map.of("businessId", 19L, "question", "What is my total revenue?",
                        "use_orchestrator", true, "user_id", "999"),
                authA);
        assertEquals(HttpStatus.OK, dbResp.getStatusCode());
        assertEquals("DATABASE", ((Map<String, Object>) dbResp.getBody()).get("route"));
        verifyNoInteractions(restTemplate);

        when(analystService.isDatabaseQuestion("Summarize Q3 report")).thenReturn(false);
        when(restTemplate.postForEntity(eq("http://localhost:8001/chat"), any(), eq(Object.class)))
                .thenAnswer(inv -> {
                    org.springframework.http.HttpEntity<Map<String, Object>> entity = inv.getArgument(1);
                    Map<String, Object> body = entity.getBody();
                    assertEquals("6", body.get("user_id"));
                    assertEquals("19", body.get("business_id"));
                    assertEquals(Boolean.FALSE, body.get("use_orchestrator"));
                    return ResponseEntity.ok(Map.of(
                            "conversationId", "c2",
                            "answer", "Doc summary",
                            "sources", List.of(),
                            "route", "RAG"));
                });

        ResponseEntity<?> ragResp = disabledProxy.chat(
                Map.of("businessId", 19L, "question", "Summarize Q3 report",
                        "use_orchestrator", true, "user_id", "999"),
                authA);
        assertEquals("RAG", ((Map<String, Object>) ragResp.getBody()).get("route"));

        // 2. Flag enabled: sends use_orchestrator=true and falls back to DATABASE when upstream fails on DB query
        AiProxyController enabledProxy = new AiProxyController(
                restTemplate, businessRepo, userRepo, analystService,
                "http://localhost:8001", "svc-tok", true);
        when(restTemplate.postForEntity(eq("http://localhost:8001/chat"), any(), eq(Object.class)))
                .thenThrow(new RestClientException("Connection refused"));

        ResponseEntity<?> fallbackResp = enabledProxy.chat(
                Map.of("businessId", 19L, "question", "What is my total revenue?"),
                authA);
        assertEquals(HttpStatus.OK, fallbackResp.getStatusCode());
        assertEquals("DATABASE", ((Map<String, Object>) fallbackResp.getBody()).get("route"));

        // Non-DB question throws clean 502 instead of raw stack trace when FastAPI unreachable
        assertThrows(ResponseStatusException.class, () ->
                enabledProxy.chat(Map.of("businessId", 19L, "question", "Summarize Q3 report"), authA));
    }
}
