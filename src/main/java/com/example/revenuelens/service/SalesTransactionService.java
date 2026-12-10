package com.example.revenuelens.service;

import com.example.revenuelens.entity.Business;
import com.example.revenuelens.entity.Customer;
import com.example.revenuelens.entity.Product;
import com.example.revenuelens.entity.SalesTransaction;

import com.example.revenuelens.repository.BusinessRepository;
import com.example.revenuelens.repository.CustomerRepository;
import com.example.revenuelens.repository.ProductRepository;
import com.example.revenuelens.repository.SalesTransactionRepository;

import com.example.revenuelens.exception.InvalidRequestException;
import com.example.revenuelens.exception.ResourceNotFoundException;

import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.List;

@Service
public class SalesTransactionService {

    private final SalesTransactionRepository transactionRepository;
    private final BusinessRepository businessRepository;
    private final ProductRepository productRepository;
    private final CustomerRepository customerRepository;

    public SalesTransactionService(
            SalesTransactionRepository transactionRepository,
            BusinessRepository businessRepository,
            ProductRepository productRepository,
            CustomerRepository customerRepository) {

        this.transactionRepository = transactionRepository;
        this.businessRepository = businessRepository;
        this.productRepository = productRepository;
        this.customerRepository = customerRepository;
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

        validateTransaction(transaction);
        transaction.setBusiness(business);
        resolveRelations(transaction, business.getId(), email);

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

        return transactionRepository.findByBusinessIdOrderByTransactionDateDescIdDesc(businessId);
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

    // Update a transaction belonging to the authenticated user
    public SalesTransaction updateTransaction(Long id, SalesTransaction changes, String email) {
        SalesTransaction transaction = getTransactionById(id, email);
        validateTransaction(changes);
        transaction.setExternalOrderId(changes.getExternalOrderId());
        transaction.setTransactionDate(changes.getTransactionDate());
        transaction.setQuantity(changes.getQuantity());
        transaction.setUnitPrice(changes.getUnitPrice());
        transaction.setUnitCost(changes.getUnitCost());
        transaction.setRegion(changes.getRegion());
        transaction.setStatus(changes.getStatus());
        transaction.setPaymentMethod(changes.getPaymentMethod());
        transaction.setCustomerName(changes.getCustomerName());
        transaction.setProductName(changes.getProductName());
        transaction.setProduct(changes.getProduct());
        transaction.setCustomer(changes.getCustomer());
        resolveRelations(transaction, transaction.getBusiness().getId(), email);
        return transactionRepository.save(transaction);
    }

    private void validateTransaction(SalesTransaction transaction) {
        if (transaction.getExternalOrderId() == null || transaction.getExternalOrderId().isBlank()) {
            throw new InvalidRequestException("Transaction order ID is required");
        }
        if (transaction.getTransactionDate() == null) {
            throw new InvalidRequestException("Transaction date is required");
        }
        if (transaction.getQuantity() == null || transaction.getQuantity() <= 0) {
            throw new InvalidRequestException("Quantity must be greater than zero");
        }
        if (transaction.getUnitPrice() == null || transaction.getUnitPrice().compareTo(BigDecimal.ZERO) < 0) {
            throw new InvalidRequestException("Unit price cannot be negative");
        }
        if (transaction.getUnitCost() == null) {
            transaction.setUnitCost(BigDecimal.ZERO);
        }
        if (transaction.getUnitCost().compareTo(BigDecimal.ZERO) < 0) {
            throw new InvalidRequestException("Unit cost cannot be negative");
        }
        if (transaction.getRegion() == null || transaction.getRegion().isBlank()) {
            transaction.setRegion("General");
        }
        if (transaction.getStatus() == null || transaction.getStatus().isBlank()) {
            transaction.setStatus("Completed");
        }
    }

    private void resolveRelations(SalesTransaction transaction, Long businessId, String email) {
        if (transaction.getProduct() != null && transaction.getProduct().getId() != null) {
            Product product = productRepository.findByIdAndBusinessOwnerEmail(transaction.getProduct().getId(), email)
                    .filter(p -> p.getBusiness().getId().equals(businessId))
                    .orElseThrow(() -> new ResourceNotFoundException("Product not found in this business"));
            transaction.setProduct(product);
            if (transaction.getProductName() == null || transaction.getProductName().isBlank()) {
                transaction.setProductName(product.getName());
            }
        } else if (transaction.getProductName() != null && !transaction.getProductName().isBlank()) {
            productRepository.findByBusinessIdAndNameIgnoreCase(businessId, transaction.getProductName().trim())
                    .stream()
                    .findFirst()
                    .ifPresent(transaction::setProduct);
        }

        if (transaction.getCustomer() != null && transaction.getCustomer().getId() != null) {
            Customer customer = customerRepository.findByIdAndBusinessOwnerEmail(transaction.getCustomer().getId(), email)
                    .filter(c -> c.getBusiness().getId().equals(businessId))
                    .orElseThrow(() -> new ResourceNotFoundException("Customer not found in this business"));
            transaction.setCustomer(customer);
            if (transaction.getCustomerName() == null || transaction.getCustomerName().isBlank()) {
                transaction.setCustomerName(customer.getName());
            }
        } else if (transaction.getCustomerName() != null && !transaction.getCustomerName().isBlank()) {
            customerRepository.findByBusinessIdAndNameIgnoreCase(businessId, transaction.getCustomerName().trim())
                    .stream()
                    .findFirst()
                    .ifPresent(transaction::setCustomer);
        }
    }
}
