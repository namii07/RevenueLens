
package com.example.revenuelens.repository;

import com.example.revenuelens.entity.SalesTransaction;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface SalesTransactionRepository
        extends JpaRepository<SalesTransaction, Long> {

    // Get all transactions belonging to a business
    List<SalesTransaction> findByBusinessId(Long businessId);

    // Get transactions belonging to a business owned by a user
    List<SalesTransaction> findByBusinessIdAndBusinessOwnerEmail(
            Long businessId,
            String email
    );

    // Find a transaction only if its business belongs to the user
    Optional<SalesTransaction> findByIdAndBusinessOwnerEmail(
            Long id,
            String email
    );
}
