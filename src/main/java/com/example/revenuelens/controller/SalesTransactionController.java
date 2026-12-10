package com.example.revenuelens.controller;

import com.example.revenuelens.entity.SalesTransaction;
import com.example.revenuelens.service.SalesTransactionService;

import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/transactions")
public class SalesTransactionController {

    private final SalesTransactionService transactionService;

    public SalesTransactionController(
            SalesTransactionService transactionService) {

        this.transactionService = transactionService;
    }

    // Add a transaction to an authenticated user's business
    @PostMapping
    public SalesTransaction addTransaction(
            @RequestBody SalesTransaction transaction,
            @RequestParam Long businessId,
            Authentication authentication) {

        String email = authentication.getName();

        return transactionService.addTransaction(
                transaction, businessId, email);
    }

    // Get transactions belonging to a business
    @GetMapping("/business/{businessId}")
    public List<SalesTransaction> getTransactionsByBusiness(
            @PathVariable Long businessId,
            Authentication authentication) {

        String email = authentication.getName();

        return transactionService.getTransactionsByBusiness(
                businessId, email);
    }

    // Get a transaction by ID after verifying ownership
    @GetMapping("/{id}")
    public SalesTransaction getTransactionById(
            @PathVariable Long id,
            Authentication authentication) {

        String email = authentication.getName();

        return transactionService.getTransactionById(id, email);
    }

    // Delete a transaction after verifying ownership
    @DeleteMapping("/{id}")
    public String deleteTransaction(
            @PathVariable Long id,
            Authentication authentication) {

        String email = authentication.getName();

        transactionService.deleteTransaction(id, email);

        return "Transaction deleted successfully";
    }

    // Update a transaction after verifying ownership
    @PutMapping("/{id}")
    public SalesTransaction updateTransaction(
            @PathVariable Long id,
            @RequestBody SalesTransaction transaction,
            Authentication authentication) {
        return transactionService.updateTransaction(id, transaction, authentication.getName());
    }
}
