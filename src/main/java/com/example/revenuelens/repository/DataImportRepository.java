
package com.example.revenuelens.repository;

import com.example.revenuelens.entity.DataImport;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface DataImportRepository
        extends JpaRepository<DataImport, Long> {

    // Get import records belonging to a business
    List<DataImport> findByBusinessId(Long businessId);

    List<DataImport> findByBusinessIdOrderByImportedAtDesc(Long businessId);

    // Get imports belonging to a business owned by a user
    List<DataImport> findByBusinessIdAndBusinessOwnerEmail(
            Long businessId,
            String email
    );

    // Find an import only if its business belongs to the user
    Optional<DataImport> findByIdAndBusinessOwnerEmail(
            Long id,
            String email
    );
}
