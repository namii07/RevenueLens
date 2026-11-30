
package com.example.revenuelens.service;

import com.example.revenuelens.entity.Business;
import com.example.revenuelens.entity.Product;

import com.example.revenuelens.repository.BusinessRepository;
import com.example.revenuelens.repository.ProductRepository;

import com.example.revenuelens.exception.ResourceNotFoundException;

import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class ProductService {

    private final ProductRepository productRepository;
    private final BusinessRepository businessRepository;

    public ProductService(
            ProductRepository productRepository,
            BusinessRepository businessRepository) {

        this.productRepository = productRepository;
        this.businessRepository = businessRepository;
    }

    // Add a product to an authenticated user's business
    public Product addProduct(
            Product product,
            Long businessId,
            String email) {

        Business business = businessRepository
                .findByIdAndOwnerEmail(businessId, email)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Business not found"));

        product.setBusiness(business);

        return productRepository.save(product);
    }

    // Get all products belonging to an authorized business
    public List<Product> getProductsByBusiness(
            Long businessId,
            String email) {

        businessRepository
                .findByIdAndOwnerEmail(businessId, email)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Business not found"));

        return productRepository.findByBusinessId(businessId);
    }

    // Get a product belonging to the authenticated user
    public Product getProductById(
            Long id,
            String email) {

        return productRepository
                .findByIdAndBusinessOwnerEmail(id, email)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Product not found"));
    }

    // Delete a product belonging to the authenticated user
    public void deleteProduct(
            Long id,
            String email) {

        Product product = productRepository
                .findByIdAndBusinessOwnerEmail(id, email)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Product not found"));

        productRepository.delete(product);
    }
}
