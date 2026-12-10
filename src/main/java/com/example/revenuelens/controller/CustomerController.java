package com.example.revenuelens.controller;

import com.example.revenuelens.entity.Customer;
import com.example.revenuelens.entity.SalesTransaction;
import com.example.revenuelens.service.CustomerService;

import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/customers")
public class CustomerController {

    private final CustomerService customerService;

    public CustomerController(CustomerService customerService) {
        this.customerService = customerService;
    }

    // Add a customer to an authenticated user's business
    @PostMapping
    public Customer addCustomer(
            @RequestBody Customer customer,
            @RequestParam Long businessId,
            Authentication authentication) {

        String email = authentication.getName();

        return customerService.addCustomer(customer, businessId, email);
    }

    // Get customers belonging to a business
    @GetMapping("/business/{businessId}")
    public List<Customer> getCustomersByBusiness(
            @PathVariable Long businessId,
            Authentication authentication) {

        String email = authentication.getName();

        return customerService.getCustomersByBusiness(businessId, email);
    }

    // Get a customer by ID after verifying ownership
    @GetMapping("/{id}")
    public Customer getCustomerById(
            @PathVariable Long id,
            Authentication authentication) {

        String email = authentication.getName();

        return customerService.getCustomerById(id, email);
    }

    // Delete a customer after verifying ownership
    @DeleteMapping("/{id}")
    public String deleteCustomer(
            @PathVariable Long id,
            Authentication authentication) {

        String email = authentication.getName();

        customerService.deleteCustomer(id, email);

        return "Customer deleted successfully";
    }

    // Get purchase history for a customer after verifying ownership
    @GetMapping("/{id}/transactions")
    public List<SalesTransaction> getCustomerTransactions(
            @PathVariable Long id,
            Authentication authentication) {
        return customerService.getCustomerTransactions(id, authentication.getName());
    }

    // Update a customer after verifying ownership
    @PutMapping("/{id}")
    public Customer updateCustomer(
            @PathVariable Long id,
            @RequestBody Customer customer,
            Authentication authentication) {
        return customerService.updateCustomer(id, customer, authentication.getName());
    }
}
