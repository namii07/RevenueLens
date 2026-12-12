
package com.example.revenuelens.repository;

import com.example.revenuelens.entity.Product;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ProductRepository extends JpaRepository<Product, Long> {

    List<Product> findByBusinessId(Long businessId);

    List<Product> findByBusinessIdAndBusinessOwnerEmail(
            Long businessId, String email);

    Optional<Product> findByIdAndBusinessOwnerEmail(
            Long id, String email);

    Optional<Product> findByBusinessIdAndSku(
            Long businessId, String sku);

    Optional<Product> findByBusinessIdAndSkuIgnoreCase(
            Long businessId, String sku);

    List<Product> findByBusinessIdAndNameIgnoreCase(
            Long businessId, String name);

    long countByBusinessId(Long businessId);
}
