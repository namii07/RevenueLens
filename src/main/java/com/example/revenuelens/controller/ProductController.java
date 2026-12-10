package com.example.revenuelens.controller;

import com.example.revenuelens.entity.Product;
import com.example.revenuelens.service.ProductService;

import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/products")
public class ProductController {

    private final ProductService productService;

    public ProductController(ProductService productService) {
        this.productService = productService;
    }

    // Add a product to an authenticated user's business
    @PostMapping
    public Product addProduct(
            @RequestBody Product product,
            @RequestParam Long businessId,
            Authentication authentication) {

        String email = authentication.getName();

        return productService.addProduct(product, businessId, email);
    }

    // Get all products belonging to a business
    @GetMapping("/business/{businessId}")
    public List<Product> getProductsByBusiness(
            @PathVariable Long businessId,
            Authentication authentication) {

        String email = authentication.getName();

        return productService.getProductsByBusiness(businessId, email);
    }

    // Get a product by ID after verifying ownership
    @GetMapping("/{id}")
    public Product getProductById(
            @PathVariable Long id,
            Authentication authentication) {

        String email = authentication.getName();

        return productService.getProductById(id, email);
    }

    // Delete a product after verifying ownership
    @DeleteMapping("/{id}")
    public String deleteProduct(
            @PathVariable Long id,
            Authentication authentication) {

        String email = authentication.getName();

        productService.deleteProduct(id, email);

        return "Product deleted successfully";
    }

    // Update a product after verifying ownership
    @PutMapping("/{id}")
    public Product updateProduct(
            @PathVariable Long id,
            @RequestBody Product product,
            Authentication authentication) {
        return productService.updateProduct(id, product, authentication.getName());
    }
}
