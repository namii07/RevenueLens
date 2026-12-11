package com.example.revenuelens.service;

import com.example.revenuelens.entity.Business;
import com.example.revenuelens.entity.Customer;
import com.example.revenuelens.entity.SalesTransaction;
import com.example.revenuelens.exception.InvalidRequestException;
import com.example.revenuelens.exception.ResourceNotFoundException;
import com.example.revenuelens.repository.BusinessRepository;
import com.example.revenuelens.repository.CustomerRepository;
import com.example.revenuelens.repository.SalesTransactionRepository;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class CustomerService {

    private final CustomerRepository customerRepository;
    private final BusinessRepository businessRepository;
    private final SalesTransactionRepository transactionRepository;

    public CustomerService(
            CustomerRepository customerRepository,
            BusinessRepository businessRepository,
            SalesTransactionRepository transactionRepository) {

        this.customerRepository = customerRepository;
        this.businessRepository = businessRepository;
        this.transactionRepository = transactionRepository;
    }

    // Add a customer to an authenticated user's business
    public Customer addCustomer(
            Customer customer,
            Long businessId,
            String email) {

        Business business = businessRepository
                .findByIdAndOwnerEmail(businessId, email)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Business not found"));

        validateCustomer(customer);
        if (customer.getExternalCustomerId() != null && !customer.getExternalCustomerId().isBlank()) {
            String extId = customer.getExternalCustomerId().trim();
            customer.setExternalCustomerId(extId);
            customerRepository.findByBusinessIdAndExternalCustomerId(businessId, extId)
                    .ifPresent(existing -> {
                        throw new InvalidRequestException("Customer ID '" + extId + "' already exists in this business");
                    });
        }
        customer.setName(customer.getName().trim());
        if (customer.getType() == null || customer.getType().isBlank()) {
            customer.setType("Individual");
        }
        customer.setBusiness(business);

        return customerRepository.save(customer);
    }

    // Get all customers belonging to an authorized business
    public List<Customer> getCustomersByBusiness(
            Long businessId,
            String email) {

        businessRepository
                .findByIdAndOwnerEmail(businessId, email)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Business not found"));

        return customerRepository.findByBusinessId(businessId);
    }

    // Get a customer belonging to the authenticated user
    public Customer getCustomerById(
            Long id,
            String email) {

        return customerRepository
                .findByIdAndBusinessOwnerEmail(id, email)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Customer not found"));
    }

    // Get purchase history for a customer belonging to the authenticated user
    public List<SalesTransaction> getCustomerTransactions(Long customerId, String email) {
        Customer customer = getCustomerById(customerId, email);
        return transactionRepository.findByBusinessIdOrderByTransactionDateDescIdDesc(customer.getBusiness().getId())
                .stream()
                .filter(t -> (t.getCustomer() != null && customerId.equals(t.getCustomer().getId()))
                        || (t.getCustomerName() != null && t.getCustomerName().equalsIgnoreCase(customer.getName())))
                .toList();
    }

    // Delete a customer belonging to the authenticated user
    public void deleteCustomer(
            Long id,
            String email) {

        Customer customer = customerRepository
                .findByIdAndBusinessOwnerEmail(id, email)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Customer not found"));

        customerRepository.delete(customer);
    }

    // Update a customer's details
    public Customer updateCustomer(Long id, Customer changes, String email) {
        Customer customer = getCustomerById(id, email);
        validateCustomer(changes);

        if (changes.getExternalCustomerId() != null && !changes.getExternalCustomerId().isBlank()) {
            String extId = changes.getExternalCustomerId().trim();
            customerRepository.findByBusinessIdAndExternalCustomerId(customer.getBusiness().getId(), extId)
                    .filter(existing -> !existing.getId().equals(id))
                    .ifPresent(existing -> {
                        throw new InvalidRequestException("Customer ID '" + extId + "' already exists in this business");
                    });
            customer.setExternalCustomerId(extId);
        } else {
            customer.setExternalCustomerId(changes.getExternalCustomerId());
        }

        customer.setName(changes.getName().trim());
        customer.setEmail(changes.getEmail());
        customer.setPhone(changes.getPhone());
        customer.setLocation(changes.getLocation());
        if (changes.getType() != null && !changes.getType().isBlank()) {
            customer.setType(changes.getType());
        }
        return customerRepository.save(customer);
    }

    private void validateCustomer(Customer customer) {
        if (customer.getName() == null || customer.getName().isBlank()) {
            throw new InvalidRequestException("Customer name is required");
        }
    }
}
