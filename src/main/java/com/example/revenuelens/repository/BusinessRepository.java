
package com.example.revenuelens.repository;

import com.example.revenuelens.entity.Business;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface BusinessRepository extends JpaRepository<Business, Long> {

    List<Business> findByOwnerId(Long ownerId);

    List<Business> findByOwnerEmail(String email);

    Optional<Business> findByIdAndOwnerEmail(Long id, String email);

    Optional<Business> findByIdAndOwnerId(Long id, Long ownerId);
}
