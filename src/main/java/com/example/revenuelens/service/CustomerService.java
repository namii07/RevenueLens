
package com.example.revenuelens.service;

import com.example.revenuelens.entity.Business;
import com.example.revenuelens.entity.Customer;

import com.example.revenuelens.repository.BusinessRepository;
import com.example.revenuelens.repository.CustomerRepository;

import com.example.revenuelens.exception.ResourceNotFoundException;

import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class CustomerService {

    private final CustomerRepository customerRepository;
    private final BusinessRepository businessRepository;

    public CustomerService(
            CustomerRepository customerRepository,
            BusinessRepository businessRepository) {

        this.customerRepository = customerRepository;
        this.businessRepository = businessRepository;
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
}
