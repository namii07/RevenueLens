
package com.example.revenuelens.service;

import com.example.revenuelens.entity.Business;
import com.example.revenuelens.entity.User;

import com.example.revenuelens.repository.BusinessRepository;
import com.example.revenuelens.repository.UserRepository;

import com.example.revenuelens.exception.ResourceNotFoundException;

import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class BusinessService {

    private final BusinessRepository businessRepository;
    private final UserRepository userRepository;

    public BusinessService(
            BusinessRepository businessRepository,
            UserRepository userRepository) {

        this.businessRepository = businessRepository;
        this.userRepository = userRepository;
    }

    // Create a business for the authenticated user
    public Business createBusiness(
            Business business,
            String email) {

        User owner = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "User not found"));

        business.setOwner(owner);

        return businessRepository.save(business);
    }

    // Get all businesses belonging to the authenticated user
    public List<Business> getBusinessesByUserEmail(String email) {

        return businessRepository.findByOwnerEmail(email);
    }

    // Get a business only if it belongs to the authenticated user
    public Business getBusinessById(
            Long id,
            String email) {

        return businessRepository
                .findByIdAndOwnerEmail(id, email)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Business not found"));
    }

    // Delete a business only if it belongs to the authenticated user
    public void deleteBusiness(
            Long id,
            String email) {

        Business business = businessRepository
                .findByIdAndOwnerEmail(id, email)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Business not found"));

        businessRepository.delete(business);
    }
}
