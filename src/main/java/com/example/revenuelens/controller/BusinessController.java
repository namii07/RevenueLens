package com.example.revenuelens.controller;

import com.example.revenuelens.entity.Business;
import com.example.revenuelens.service.BusinessService;

import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/businesses")
public class BusinessController {

    private final BusinessService businessService;

    public BusinessController(BusinessService businessService) {
        this.businessService = businessService;
    }

    // Create a business for the authenticated user
    @PostMapping
    public Business createBusiness(
            @RequestBody Business business,
            Authentication authentication) {

        String email = authentication.getName();

        return businessService.createBusiness(business, email);
    }

    // Get all businesses belonging to the authenticated user
    @GetMapping("/my-businesses")
    public List<Business> getMyBusinesses(
            Authentication authentication) {

        String email = authentication.getName();

        return businessService.getBusinessesByUserEmail(email);
    }

    // Get a business only if it belongs to the authenticated user
    @GetMapping("/{id}")
    public Business getBusinessById(
            @PathVariable Long id,
            Authentication authentication) {

        String email = authentication.getName();

        return businessService.getBusinessById(id, email);
    }

    // Delete a business only if it belongs to the authenticated user
    @DeleteMapping("/{id}")
    public String deleteBusiness(
            @PathVariable Long id,
            Authentication authentication) {

        String email = authentication.getName();

        businessService.deleteBusiness(id, email);

        return "Business deleted successfully";
    }

    // Update a business only if it belongs to the authenticated user
    @PutMapping("/{id}")
    public Business updateBusiness(
            @PathVariable Long id,
            @RequestBody Business business,
            Authentication authentication) {
        return businessService.updateBusiness(id, business, authentication.getName());
    }
}
