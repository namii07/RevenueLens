package com.example.revenuelens.service;

import com.example.revenuelens.entity.Business;
import com.example.revenuelens.entity.User;
import com.example.revenuelens.exception.InvalidRequestException;
import com.example.revenuelens.exception.ResourceNotFoundException;
import com.example.revenuelens.repository.BusinessRepository;
import com.example.revenuelens.repository.CustomerRepository;
import com.example.revenuelens.repository.DataImportRepository;
import com.example.revenuelens.repository.ProductRepository;
import com.example.revenuelens.repository.SalesTransactionRepository;
import com.example.revenuelens.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class BusinessService {

    private final BusinessRepository businessRepository;
    private final UserRepository userRepository;
    private final SalesTransactionRepository transactionRepository;
    private final DataImportRepository dataImportRepository;
    private final ProductRepository productRepository;
    private final CustomerRepository customerRepository;

    public BusinessService(
            BusinessRepository businessRepository,
            UserRepository userRepository,
            SalesTransactionRepository transactionRepository,
            DataImportRepository dataImportRepository,
            ProductRepository productRepository,
            CustomerRepository customerRepository) {

        this.businessRepository = businessRepository;
        this.userRepository = userRepository;
        this.transactionRepository = transactionRepository;
        this.dataImportRepository = dataImportRepository;
        this.productRepository = productRepository;
        this.customerRepository = customerRepository;
    }

    // Create a business for the authenticated user
    public Business createBusiness(
            Business business,
            String email) {

        validateAndNormalizeBusiness(business);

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

    // Safely delete a business and its dependent records in FK order
    @Transactional
    public void deleteBusiness(
            Long id,
            String email) {

        Business business = businessRepository
                .findByIdAndOwnerEmail(id, email)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Business not found"));

        transactionRepository.deleteAll(transactionRepository.findByBusinessId(id));
        dataImportRepository.deleteAll(dataImportRepository.findByBusinessId(id));
        productRepository.deleteAll(productRepository.findByBusinessId(id));
        customerRepository.deleteAll(customerRepository.findByBusinessId(id));
        businessRepository.delete(business);
    }

    // Update a business only if it belongs to the authenticated user
    public Business updateBusiness(Long id, Business changes, String email) {
        Business business = businessRepository.findByIdAndOwnerEmail(id, email)
                .orElseThrow(() -> new ResourceNotFoundException("Business not found"));

        validateAndNormalizeBusiness(changes);

        business.setName(changes.getName());
        business.setIndustry(changes.getIndustry());
        business.setLocation(changes.getLocation());
        business.setDescription(changes.getDescription());
        return businessRepository.save(business);
    }

    private void validateAndNormalizeBusiness(Business business) {
        if (business.getName() == null || business.getName().isBlank()) {
            throw new InvalidRequestException("Business name is required");
        }
        String name = business.getName().trim();
        if (name.length() > 255) {
            throw new InvalidRequestException("Business name must not exceed 255 characters");
        }
        business.setName(name);

        if (business.getIndustry() != null) {
            String industry = business.getIndustry().trim();
            if (industry.length() > 255) {
                throw new InvalidRequestException("Industry must not exceed 255 characters");
            }
            business.setIndustry(industry);
        }

        if (business.getLocation() != null) {
            String location = business.getLocation().trim();
            if (location.length() > 255) {
                throw new InvalidRequestException("Location must not exceed 255 characters");
            }
            business.setLocation(location);
        }

        if (business.getDescription() != null) {
            String description = business.getDescription().trim();
            if (description.length() > 1000) {
                throw new InvalidRequestException("Description must not exceed 1000 characters");
            }
            business.setDescription(description);
        }
    }
}
