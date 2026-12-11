package com.example.revenuelens.service;

import com.example.revenuelens.entity.Business;
import com.example.revenuelens.entity.Product;
import com.example.revenuelens.exception.InvalidRequestException;
import com.example.revenuelens.exception.ResourceNotFoundException;
import com.example.revenuelens.repository.BusinessRepository;
import com.example.revenuelens.repository.ProductRepository;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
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

        validateProduct(product);
        if (product.getSku() != null && !product.getSku().isBlank()) {
            String trimmedSku = product.getSku().trim();
            product.setSku(trimmedSku);
            productRepository.findByBusinessIdAndSku(businessId, trimmedSku)
                    .ifPresent(existing -> {
                        throw new InvalidRequestException("A product with SKU '" + trimmedSku + "' already exists in this business");
                    });
        }
        product.setName(product.getName().trim());
        if (product.getStock() == null) {
            product.setStock(0);
        }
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

    // Update a product belonging to the authenticated user
    public Product updateProduct(Long id, Product changes, String email) {
        Product product = getProductById(id, email);
        validateProduct(changes);

        if (changes.getSku() != null && !changes.getSku().isBlank()) {
            String trimmedSku = changes.getSku().trim();
            productRepository.findByBusinessIdAndSku(product.getBusiness().getId(), trimmedSku)
                    .filter(existing -> !existing.getId().equals(id))
                    .ifPresent(existing -> {
                        throw new InvalidRequestException("A product with SKU '" + trimmedSku + "' already exists in this business");
                    });
            product.setSku(trimmedSku);
        } else {
            product.setSku(changes.getSku());
        }

        product.setName(changes.getName().trim());
        product.setCategory(changes.getCategory());
        product.setCostPrice(changes.getCostPrice());
        product.setDescription(changes.getDescription());
        if (changes.getStock() != null) {
            product.setStock(changes.getStock());
        }
        return productRepository.save(product);
    }

    private void validateProduct(Product product) {
        if (product.getName() == null || product.getName().isBlank()) {
            throw new InvalidRequestException("Product name is required");
        }
        if (product.getCostPrice() == null || product.getCostPrice().compareTo(BigDecimal.ZERO) < 0) {
            throw new InvalidRequestException("Product price cannot be negative");
        }
        if (product.getStock() != null && product.getStock() < 0) {
            throw new InvalidRequestException("Product stock cannot be negative");
        }
    }
}
