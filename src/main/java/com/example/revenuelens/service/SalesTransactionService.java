
package com.example.revenuelens.service;

import com.example.revenuelens.entity.Business;
import com.example.revenuelens.entity.SalesTransaction;

import com.example.revenuelens.repository.BusinessRepository;
import com.example.revenuelens.repository.SalesTransactionRepository;

import com.example.revenuelens.exception.ResourceNotFoundException;

import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class SalesTransactionService {

    private final SalesTransactionRepository transactionRepository;
    private final BusinessRepository businessRepository;

    public SalesTransactionService(
            SalesTransactionRepository transactionRepository,
            BusinessRepository businessRepository) {

        this.transactionRepository = transactionRepository;
        this.businessRepository = businessRepository;
    }

    // Add a transaction to an authenticated user's business
    public SalesTransaction addTransaction(
            SalesTransaction transaction,
            Long businessId,
            String email) {

        Business business = businessRepository
                .findByIdAndOwnerEmail(businessId, email)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Business not found"));

        transaction.setBusiness(business);

        return transactionRepository.save(transaction);
    }

    // Get all transactions belonging to an authorized business
    public List<SalesTransaction> getTransactionsByBusiness(
            Long businessId,
            String email) {

        businessRepository
                .findByIdAndOwnerEmail(businessId, email)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Business not found"));

        return transactionRepository.findByBusinessId(businessId);
    }

    // Get a transaction belonging to the authenticated user
    public SalesTransaction getTransactionById(
            Long id,
            String email) {

        return transactionRepository
                .findByIdAndBusinessOwnerEmail(id, email)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Transaction not found"));
    }

    // Delete a transaction belonging to the authenticated user
    public void deleteTransaction(
            Long id,
            String email) {

        SalesTransaction transaction = transactionRepository
                .findByIdAndBusinessOwnerEmail(id, email)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Transaction not found"));

        transactionRepository.delete(transaction);
    }
}
